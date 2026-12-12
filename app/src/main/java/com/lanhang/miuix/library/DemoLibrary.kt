package com.lanhang.miuix.library

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream

/**
 * 演示版（demo）的图书馆座位预约假数据。
 *
 * 只在 `BuildConfig.DEMO` 为 true 时被 [LibrarySeatApi] 调用：演示版不登录、不连云端，
 * 但要让「选空间 → 选时段 → 选座 → 下单 → 我的预约 → 签到码」整条链路都能走通。
 *
 * 数据全在内存里：
 * - 两个演示空间，座位图按 6×5 网格生成，少量座位预置成「已占 / 使用中」；
 * - 首次打开「我的预约」自带一条待签到、一条使用中的订单，方便展示各状态按钮；
 * - 下单 / 取消 / 签到 / 暂离 / 返回 / 签退都直接改内存状态；
 * - 签到码用 zxing 本地画成 PNG（与 [com.lanhang.miuix.mine.IdCardScreen] 同一套），不请求服务端。
 */
object DemoLibrary {

    private val rooms = listOf(
        SeatRoom("图书馆二楼 · 201 阅览室", "demo-201", "演示数据"),
        SeatRoom("图书馆三楼 · 301 自习区", "demo-301", "演示数据"),
    )

    private val bookings = mutableListOf<SeatBooking>()
    private var lastRoom: SeatRoom? = null
    private var lastSeats: Map<String, SeatPoi> = emptyMap()
    private var created = 0
    private var pollStartedAt = 0L

    init {
        val now = System.currentTimeMillis() / 1000
        bookings += SeatBooking(
            id = "demo-1001",
            roomName = "图书馆二楼 · 201 阅览室",
            seatNum = "12",
            beginAt = now + 3600,
            durationSec = 2 * 3600,
            status = 0,
            limitSignAgo = 1800,
            limitSignBack = 1800,
            limitLeftBack = 3600,
            serverNow = now,
            signInQrcode = true,
            signInBluetooth = false,
        )
        bookings += SeatBooking(
            id = "demo-1002",
            roomName = "图书馆三楼 · 301 自习区",
            seatNum = "07",
            beginAt = now - 1800,
            durationSec = 2 * 3600,
            status = 1,
            limitSignAgo = 1800,
            limitSignBack = 1800,
            limitLeftBack = 3600,
            serverNow = now,
            signInQrcode = true,
            signInBluetooth = false,
        )
    }

    fun rooms(): List<SeatRoom> = rooms

    fun form(): SeatForm {
        val hour = (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)).coerceIn(7, 21)
        return SeatForm(
            rules = SeatRules(
                minBeginHour = 7,
                maxEndHour = 23,
                minDurationHours = 1,
                maxDurationHours = 4,
            ),
            defaultBeginHour = hour,
            defaultDurationHours = 2,
        )
    }

    fun search(room: SeatRoom): SeatSearchResult {
        lastRoom = room
        val columns = 6
        val rows = 5
        val seats = (0 until columns * rows).map { index ->
            val col = index % columns
            val row = index / columns
            val title = (index + 1).toString().padStart(2, '0')
            val occupied = bookings.any {
                it.roomName == room.name && it.seatNum == title && it.status <= 1
            }
            SeatPoi(
                id = "${room.contentId}-$index",
                title = title,
                x = 2 + col * 4,
                y = 2 + row * 4,
                w = 3,
                h = 3,
                // 0=空闲，1=已占，3=使用中；演示图里撒几个不可选，看起来更真实
                state = when {
                    occupied -> 3
                    index % 7 == 0 -> 1
                    index % 11 == 0 -> 3
                    else -> 0
                },
                hasSocket = index % 3 == 0,
            )
        }
        lastSeats = seats.associateBy { it.id }
        return SeatSearchResult(
            areas = listOf(
                SeatMapData(
                    roomName = room.name,
                    planUrl = null,
                    width = 2 + columns * 4,
                    height = 2 + rows * 4,
                    seats = seats,
                ),
            ),
        )
    }

    fun book(seatId: String, beginEpoch: Long, durationSec: Int): SeatBookResult {
        val room = lastRoom ?: rooms.first()
        val seat = lastSeats[seatId]
        created += 1
        val now = System.currentTimeMillis() / 1000
        val booking = SeatBooking(
            id = "demo-2${created.toString().padStart(3, '0')}",
            roomName = room.name,
            seatNum = seat?.title ?: seatId,
            beginAt = beginEpoch,
            durationSec = durationSec,
            status = 0,
            limitSignAgo = 1800,
            limitSignBack = 1800,
            limitLeftBack = 3600,
            serverNow = now,
            signInQrcode = true,
            signInBluetooth = false,
        )
        bookings += booking
        return SeatBookResult(booking.id, "预约成功（演示）")
    }

    fun myBookings(): List<SeatBooking> = bookings.sortedByDescending { it.beginAt }

    fun perform(action: SeatAction, booking: SeatBooking): String? {
        val index = bookings.indexOfFirst { it.id == booking.id }
        if (index < 0) return "订单不存在"
        val item = bookings[index]
        return when (action) {
            SeatAction.CANCEL -> {
                bookings.removeAt(index)
                "已取消预约（演示）"
            }

            SeatAction.CHECK_IN -> {
                bookings[index] = item.copy(status = 1)
                "签到成功（演示）"
            }

            SeatAction.STEP_OUT -> {
                bookings[index] = item.copy(status = 2)
                "已暂离（演示）"
            }

            SeatAction.COME_BACK -> {
                bookings[index] = item.copy(status = 1)
                "已返回座位（演示）"
            }

            SeatAction.CHECK_OUT -> {
                bookings[index] = item.copy(status = 3)
                "已签退（演示）"
            }
        }
    }

    fun signCode(): String = "DEMO-SEAT-SIGN-20230001"

    /** 本地画一张二维码 PNG，代替服务端 `/Content/Index/createQRCodeToShow` */
    fun signCodeImage(code: String): ByteArray {
        val size = 512
        val hints = mapOf<EncodeHintType, Any>(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] = if (matrix[x, y]) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    /** 演示：出码后约 4 秒把「待签到」的订单置为使用中，模拟签到器扫到码 */
    fun pollCheckSign(): Boolean {
        if (pollStartedAt == 0L) pollStartedAt = System.currentTimeMillis()
        val done = System.currentTimeMillis() - pollStartedAt >= 4_000
        if (done) {
            val index = bookings.indexOfFirst { it.status == 0 }
            if (index >= 0) bookings[index] = bookings[index].copy(status = 1)
        }
        return done
    }
}
