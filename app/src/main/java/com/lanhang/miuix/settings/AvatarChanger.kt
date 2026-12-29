package com.lanhang.miuix.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.gson.JsonParser
import com.lanhang.miuix.R
import com.lanhang.miuix.net.ApiClient
import com.lanhang.miuix.net.ApiException
import com.lanhang.miuix.net.RceApi
import com.lanhang.miuix.session.Session
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

/**
 * 修改蓝航账号头像（第一百一十三轮，参考 lanhang-lite `209c73b`）。
 *
 * 官方 App 没有入口，但服务端接口对本人开放，顺序：
 * 1. `GET /staffs/{uid}` 记录原 `portrait_url` / `portrait_big_url`（回滚依据）
 * 2. `GET /user/get_image_token` 每档单独取一次临时上传令牌（一次性，复用会失败）
 * 3. `POST <媒体服务上传地址>` multipart：`token` + `key` + `file`
 * 4. `PUT /staffs/{uid}/portrait` 同时写 `portrait_url` 与 `portrait_big_url`
 * 5. 回读 `GET /staffs/{uid}` 确认；PUT 报错也先回读，避免「其实写成功却报失败」
 *
 * 学校组织架构同步可能把头像改回原值，上传确认后交给 [MyAvatarGuard] 本地锁定 + 自动写回。
 */
object AvatarChanger {

    private val uploadHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    data class Result(val thumbUrl: String, val bigUrl: String) {
        val displayUrl: String get() = bigUrl.ifBlank { thumbUrl }
    }

    private class Outcome(
        val result: Result,
        val thumbJpg: ByteArray,
        val bigJpg: ByteArray,
        val prevThumb: String,
        val prevBig: String,
    )

    /** 预览：已按 EXIF 转正并居中裁成正方形导出 PNG，[size] 为预览边长 */
    fun preview(context: Context, uri: Uri, size: Int = 512): Bitmap =
        decodeOrientedSquare(context, uri, size)

    /**
     * 完整上传链路（必须在 IO 线程调用）。
     *
     * 成功后把两档字节交给 [MyAvatarGuard] 落盘并开启保护，返回服务端最终地址。
     */
    fun change(context: Context, uri: Uri): Result {
        val outcome = changeInternal(context, uri)
        runCatching {
            MyAvatarGuard.onAvatarUploaded(
                context = context,
                thumbUrl = outcome.result.thumbUrl,
                bigUrl = outcome.result.bigUrl,
                thumbJpg = outcome.thumbJpg,
                bigJpg = outcome.bigJpg,
                prevThumbUrl = outcome.prevThumb,
                prevBigUrl = outcome.prevBig,
            )
        }
        return outcome.result
    }

    /** 用已上传好的两档 URL 重新写一次头像字段（组织架构同步把头像改回时调用） */
    fun reapplyPortrait(thumbUrl: String, bigUrl: String): Boolean {
        val uid = Session.userId.takeIf { it.isNotBlank() } ?: return false
        val t = thumbUrl.ifBlank { bigUrl }
        val b = bigUrl.ifBlank { thumbUrl }
        if (t.isBlank() || b.isBlank()) return false
        runCatching { RceApi.putPortrait(uid, t, b) }
        // PUT 可能超时但实际已写入，统一以回读为准
        val after = runCatching { RceApi.getStaff(uid) }.getOrNull() ?: return false
        return after.portraitUrl == t && after.portraitBigUrl == b
    }

    /** 服务端当前保存的两档头像 URL；读不到返回 null */
    fun currentServerPortrait(): Pair<String, String>? {
        val uid = Session.userId.takeIf { it.isNotBlank() } ?: return null
        val staff = runCatching { RceApi.getStaff(uid) }.getOrNull() ?: return null
        return staff.portraitUrl.orEmpty() to staff.portraitBigUrl.orEmpty()
    }

    private fun changeInternal(context: Context, uri: Uri): Outcome {
        val uid = Session.userId.takeIf { it.isNotBlank() }
            ?: throw ApiException(-3, context.getString(R.string.avatar_no_user))

        // 先解码一次，产出两档字节，避免重复读相册 URI
        val square = decodeOrientedSquare(context, uri, targetHint = 1024)
        val thumbJpg = try {
            squareToJpeg(square, 512)
        } catch (t: Throwable) {
            square.recycle()
            throw t
        }
        val bigJpg = try {
            squareToJpeg(square, 1024)
        } finally {
            square.recycle()
        }

        val before = runCatching { RceApi.getStaff(uid) }.getOrNull()
        val oldThumb = before?.portraitUrl.orEmpty()
        val oldBig = before?.portraitBigUrl.orEmpty()

        // 每个尺寸单独取令牌，避免一次性令牌被第二次上传拒绝
        val thumbUrl = uploadOne(context, thumbJpg, 512)
        val bigUrl = uploadOne(context, bigJpg, 1024)

        try {
            RceApi.putPortrait(uid, thumbUrl, bigUrl)
        } catch (e: Exception) {
            // PUT 超时/断连不代表没写进去：先回读确认，确未生效再尝试回滚
            val after = runCatching { RceApi.getStaff(uid) }.getOrNull()
            val t = after?.portraitUrl.orEmpty()
            val b = after?.portraitBigUrl.orEmpty()
            if (t == thumbUrl && b == bigUrl) {
                return Outcome(Result(t, b), thumbJpg, bigJpg, oldThumb, oldBig)
            }
            if ((t.isNotBlank() && t != oldThumb) || (b.isNotBlank() && b != oldBig)) {
                if (oldThumb.isNotBlank() && oldBig.isNotBlank()) {
                    runCatching { RceApi.putPortrait(uid, oldThumb, oldBig) }
                }
            }
            throw e
        }

        // 回读确认（学校同步偶尔有几百毫秒延迟，重试 4 次）
        repeat(4) { attempt ->
            if (attempt > 0) Thread.sleep(600)
            val after = runCatching { RceApi.getStaff(uid) }.getOrNull()
            val t = after?.portraitUrl.orEmpty()
            val b = after?.portraitBigUrl.orEmpty()
            val matches = (t == thumbUrl && b == bigUrl) ||
                (t.isNotBlank() && b.isNotBlank() && t != oldThumb && b != oldBig)
            if (matches) {
                return Outcome(
                    Result(t.ifBlank { thumbUrl }, b.ifBlank { bigUrl }),
                    thumbJpg, bigJpg, oldThumb, oldBig,
                )
            }
        }
        // 回读仍不一致：按新上传地址展示，交给后续刷新对齐
        return Outcome(Result(thumbUrl, bigUrl), thumbJpg, bigJpg, oldThumb, oldBig)
    }

    private fun uploadOne(context: Context, bytes: ByteArray, size: Int): String {
        val config = RceApi.configurationAll().features?.mediaServer
        val token = RceApi.getImageUploadToken()
        val tokenValue = token.token?.takeIf { it.isNotBlank() }
            ?: throw ApiException(-3, context.getString(R.string.error_image_token_empty))
        val uploadUrl = config?.uploadUrls?.firstOrNull { it.isNotBlank() }
            ?: token.server?.let { "http://$it" }
            ?: throw ApiException(-3, context.getString(R.string.error_image_upload_url))
        val downloadBase = config?.downloadUrls?.firstOrNull { it.isNotBlank() }
            ?: token.domain?.let { "http://$it" }
            ?: throw ApiException(-3, context.getString(R.string.error_image_access_url))

        val fileName = "portrait_${size}_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg"
        val temp = File(context.cacheDir, fileName)
        try {
            temp.writeBytes(bytes)
            val form = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("token", tokenValue)
                .addFormDataPart("key", fileName)
                .addFormDataPart("file", fileName, temp.asRequestBody("image/jpeg".toMediaType()))
                .build()
            val request = Request.Builder().url(uploadUrl).post(form).build()
            uploadHttp.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException(
                        -3,
                        context.getString(
                            R.string.error_image_upload_failed,
                            response.code,
                            body.take(120),
                        ),
                    )
                }
                val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
                    ?: throw ApiException(-3, context.getString(R.string.error_image_invalid))
                val node = root.getAsJsonObject("rc_url")
                    ?: root.getAsJsonObject("re_url")
                    ?: root
                val path = node.get("path")?.takeIf { it.isJsonPrimitive }?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: root.get("url")?.takeIf { it.isJsonPrimitive }?.asString
                        ?.takeIf { it.isNotBlank() }
                    ?: throw ApiException(-3, context.getString(R.string.error_image_access_url))
                return when {
                    path.startsWith("http://", true) || path.startsWith("https://", true) -> path
                    node.get("type")?.let { runCatching { it.asInt }.getOrNull() } == 1 -> path
                    else -> "${downloadBase.trimEnd('/')}/${path.trimStart('/')}"
                }
            }
        } finally {
            temp.delete()
        }
    }

    /** 解码（按目标尺寸采样防 OOM）→ 按 EXIF 转正 → 居中裁正方形 */
    private fun decodeOrientedSquare(context: Context, uri: Uri, targetHint: Int): Bitmap {
        val temp = File(context.cacheDir, "avatar_src_${System.currentTimeMillis()}.img")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw ApiException(-3, context.getString(R.string.error_image_read))

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw ApiException(-3, context.getString(R.string.error_image_invalid))
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetHint) {
                sample *= 2
            }
            val raw = BitmapFactory.decodeFile(
                temp.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: throw ApiException(-3, context.getString(R.string.error_image_decode))

            val orientation = ExifInterface(temp.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            val rotation = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val oriented = if (rotation == 0f) raw else {
                val m = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { raw.recycle() }
            }
            val side = minOf(oriented.width, oriented.height)
            if (side <= 0) {
                oriented.recycle()
                throw ApiException(-3, context.getString(R.string.error_image_invalid))
            }
            val x = (oriented.width - side) / 2
            val y = (oriented.height - side) / 2
            val out = Bitmap.createBitmap(oriented, x, y, side, side)
            if (out !== oriented) oriented.recycle()
            return out
        } finally {
            temp.delete()
        }
    }

    private fun squareToJpeg(square: Bitmap, size: Int, quality: Int = 90): ByteArray {
        val scaled = Bitmap.createScaledBitmap(square, size, size, true)
        try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            return out.toByteArray()
        } finally {
            scaled.recycle()
        }
    }
}
