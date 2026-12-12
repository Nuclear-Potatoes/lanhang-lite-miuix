package com.lanhang.miuix.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 第一百零三轮：把「赣青二课」的定位签到接到系统定位上。
 *
 * 站点在青新闻 App 里靠原生注入的 `window.callOpenLocation` 取当前位置（打卡签到用），
 * 我们的 WebView 里这个函数不存在，点到「定位签到」时脚本要么抛 TypeError、要么永远等。
 * 第七十五轮已经打开了 `settings.setGeolocationEnabled`，但那只管 H5 标准的
 * `navigator.geolocation`：站点如果走注入的桥，一样拿不到位置；而且系统定位权限
 * 从未在运行时申请过，`onGeolocationPermissionsShowPrompt` 就算回 granted，
 * 底层也拿不到坐标，网页停在「正在获取位置」。
 *
 * 这里补两件事：
 * 1. [LocationBridge] 暴露 `LhLoc.locate(type)` 给注入的 JS，JS 那边把
 *    `callOpenLocation` / `CP2.getLocation` / `uni.getLocation` 三条路径都接到这里；
 * 2. [WebLocation] 负责真正的取点：优先用上次已知点，没有就请求单次更新，
 *    超时用旧点兜底，并按站点约定输出 GCJ-02（国内坐标系，直接给 WGS84 会偏几百米）。
 *
 * 只对二课域名注入，与扫码桥保持同一收口范围。
 */
class LocationBridge(private val host: OaWebViewActivity) {

    /** 网页侧入口：参数是坐标系（`gcj02` / `wgs84`），结果经 `__lhLocDeliver` 回传。 */
    @JavascriptInterface
    fun locate(type: String?) {
        host.startLocateForWeb(type)
    }

    /** 网页侧日志出口，方便在 logcat 里确认注入与回调是否到达。 */
    @JavascriptInterface
    fun log(message: String?) {
        android.util.Log.i("OaWebView", "LocationBridge: " + (message ?: ""))
    }
}

/** 网页定位专用的权限请求码（相机 4004 之后顺延）。 */
internal const val REQUEST_WEB_LOCATION = 4005

/**
 * 系统定位取点。全部回调都保证在主线程，调用方不用再切线程。
 */
object WebLocation {

    /** 一次定位结果。经纬度已按调用方要求转换到目标坐标系。 */
    data class Fix(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float,
        val speed: Float,
        val altitude: Double,
        val address: String,
        val time: Long,
    )

    /** 地址反查放独立线程，等不到就返回空串，绝不阻塞取点回调。 */
    private val geocodePool = Executors.newSingleThreadExecutor { r ->
        Thread(r, "web-geocode").apply { isDaemon = true }
    }

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 取一次位置。
     *
     * - 有缓存点（GPS / 网络 / 被动）先留着兜底；
     * - 同时向 GPS 与网络要一次更新，哪个先到用哪个；
     * - [timeoutMs] 内一帧都没来，就拿缓存点；缓存也没有才回 null（不编造坐标）。
     */
    fun fetch(context: Context, type: String, timeoutMs: Long, onResult: (Fix?) -> Unit) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            onResult(null)
            return
        }
        val main = Handler(Looper.getMainLooper())
        val delivered = AtomicBoolean(false)
        val listeners = mutableListOf<Pair<String, LocationListener>>()

        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

        val lastKnown = providers.mapNotNull { p ->
            runCatching { manager.getLastKnownLocation(p) }.getOrNull()
        }.maxByOrNull { it.time }

        fun cleanup() {
            listeners.forEach { (_, l) -> runCatching { manager.removeUpdates(l) } }
            listeners.clear()
        }

        fun emit(raw: Location?) {
            if (!delivered.compareAndSet(false, true)) return
            cleanup()
            if (raw == null) {
                main.post { onResult(null) }
                return
            }
            val base = convert(raw, type)
            // 反查地名最多等 1.2 秒；拿不到就空串，坐标本身已经够签到用
            Thread {
                val address = reverseGeocode(app, base.latitude, base.longitude)
                main.post { onResult(base.copy(address = address)) }
            }.apply { isDaemon = true }.start()
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = emit(location)
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("兼容 API 26-28")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        if (providers.isEmpty()) {
            emit(lastKnown)
            return
        }
        providers.forEach { p ->
            runCatching {
                manager.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper())
                listeners.add(p to listener)
            }.onFailure {
                android.util.Log.w("OaWebView", "location: 请求 $p 失败", it)
            }
        }
        if (listeners.isEmpty()) {
            emit(lastKnown)
            return
        }
        main.postDelayed({
            android.util.Log.i("OaWebView", "location: 超时，使用缓存点=" + (lastKnown != null))
            emit(lastKnown)
        }, timeoutMs)
    }

    /** WGS84 → GCJ-02（国内偏移算法），境外或要求 wgs84 时原样返回。 */
    private fun convert(loc: Location, type: String): Fix {
        var lat = loc.latitude
        var lon = loc.longitude
        if (type != "wgs84" && !outOfChina(lat, lon)) {
            val d = delta(lat, lon)
            lat += d.first
            lon += d.second
        }
        return Fix(lat, lon, loc.accuracy, loc.speed, loc.altitude, "", loc.time)
    }

    private fun reverseGeocode(app: Context, lat: Double, lon: Double): String {
        return runCatching {
            if (!Geocoder.isPresent()) return ""
            val future = geocodePool.submit<String> {
                runCatching {
                    @Suppress("DEPRECATION")
                    Geocoder(app, Locale.CHINA).getFromLocation(lat, lon, 1)
                        ?.firstOrNull()
                        ?.let {
                            listOfNotNull(it.locality, it.subLocality, it.thoroughfare, it.featureName)
                                .distinct().joinToString("")
                        }
                        .orEmpty()
                }.getOrDefault("")
            }
            future.get(1200, TimeUnit.MILLISECONDS)
        }.getOrDefault("")
    }

    private const val PI = Math.PI
    private const val A = 6378245.0
    private const val EE = 0.00669342162296594323

    private fun outOfChina(lat: Double, lon: Double): Boolean =
        lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271

    private fun delta(lat: Double, lon: Double): Pair<Double, Double> {
        val dLat = transformLat(lon - 105.0, lat - 35.0)
        val dLon = transformLon(lon - 105.0, lat - 35.0)
        val radLat = lat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        val outLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI)
        val outLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * PI)
        return outLat to outLon
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLon(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
