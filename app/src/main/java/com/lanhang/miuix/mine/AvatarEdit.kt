package com.lanhang.miuix.mine

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lanhang.miuix.R
import com.lanhang.miuix.session.Session
import com.lanhang.miuix.settings.AvatarChanger
import com.lanhang.miuix.settings.MyAvatarGuard
import com.lanhang.miuix.ui.miuix.MiuixDialogCard
import com.lanhang.miuix.ui.miuix.findHostActivity
import com.lanhang.miuix.ui.miuix.showMiuixConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 头像编辑的可用动作与状态（由 [AvatarEditHost] 注入，调用方只读） */
class AvatarEditActions(
    val busy: Boolean,
    val pinned: Boolean,
    val pick: () -> Unit,
    val restoreOriginal: () -> Unit,
)

/**
 * 头像编辑宿主（2026-12-28）：把原来写在个人主页（UserProfilePage.kt）里的
 * 「选图 → 裁方预览 → 确认上传 / 恢复原版」整条流程抽出来，
 * 供「我的」页头像右下角的铅笔角标和个人主页的文字按钮共用。
 *
 * [onChanged] 在上传成功或恢复原版后触发，由宿主刷新头像显示。
 */
@Composable
fun AvatarEditHost(
    onChanged: () -> Unit,
    content: @Composable (AvatarEditActions) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnChanged by rememberUpdatedState(onChanged)
    var busy by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(MyAvatarGuard.hasPinnedAvatar()) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPreview by remember { mutableStateOf<Bitmap?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val preview = withContext(Dispatchers.IO) {
                runCatching { AvatarChanger.preview(ctx, uri, 512) }.getOrNull()
            }
            if (preview == null) {
                Toast.makeText(
                    ctx,
                    ctx.getString(R.string.avatar_read_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                pendingPreview = preview
                pendingUri = uri
            }
        }
    }

    content(
        AvatarEditActions(
            busy = busy,
            pinned = pinned,
            pick = {
                if (!busy) {
                    picker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            },
            restoreOriginal = {
                if (!busy) {
                    showMiuixConfirm(
                        context = ctx,
                        title = ctx.getString(R.string.avatar_restore),
                        message = ctx.getString(R.string.avatar_restore_confirm),
                        confirmText = ctx.getString(R.string.common_ok),
                        dismissText = ctx.getString(R.string.common_cancel),
                        onConfirm = {
                            busy = true
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) {
                                    runCatching { MyAvatarGuard.restoreSchoolOriginal(ctx) }
                                        .getOrNull()
                                }
                                busy = false
                                pinned = MyAvatarGuard.hasPinnedAvatar()
                                latestOnChanged()
                                val msg = if (outcome?.serverOk == true) {
                                    ctx.getString(R.string.avatar_restore_ok)
                                } else {
                                    ctx.getString(R.string.avatar_restore_partial)
                                }
                                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            },
        )
    )

    val uri = pendingUri
    val preview = pendingPreview
    if (uri != null && preview != null) {
        Dialog(onDismissRequest = { pendingUri = null }) {
            // 第 179 轮：Dialog 里拿不到宿主 Activity（LocalView 是本对话框的 DecorView），
            // 这里从 LocalContext 反查宿主的 decorView，交给卡片做三档材质的画面快照
            MiuixDialogCard(
                host = androidx.compose.ui.platform.LocalContext.current.findHostActivity(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.avatar_confirm_title),
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(14.dp))
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Text(
                            text = stringResource(R.string.common_cancel),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.clickable { pendingUri = null },
                        )
                        Text(
                            text = stringResource(R.string.avatar_confirm_use),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                pendingUri = null
                                busy = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { AvatarChanger.change(ctx, uri) }
                                    }
                                    busy = false
                                    result.onSuccess {
                                        pinned = true
                                        Session.avatarUrl = it.displayUrl
                                        latestOnChanged()
                                        Toast.makeText(
                                            ctx,
                                            ctx.getString(R.string.avatar_upload_ok),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }.onFailure {
                                        Toast.makeText(
                                            ctx,
                                            ctx.getString(
                                                R.string.avatar_upload_failed,
                                                it.message.orEmpty(),
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
