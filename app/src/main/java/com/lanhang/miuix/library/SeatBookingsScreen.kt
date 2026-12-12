package com.lanhang.miuix.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lanhang.miuix.ui.miuix.CardActionBar
import com.lanhang.miuix.ui.miuix.CardActionChip
import com.lanhang.miuix.R
import com.lanhang.miuix.core.isCancellation
import com.lanhang.miuix.core.userDetail
import com.lanhang.miuix.ui.miuix.showMiuixConfirm
import com.lanhang.miuix.ui.miuix.showMiuixInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 我的座位预约（2026-10-27）。
 *
 * 每条预约按服务端的订单状态机给出可用动作（签到 / 暂离 / 续座 / 签退 / 取消），
 * 签到窗口一律按**服务端下发的时间**算（[SeatBooking.serverNow]），手机时钟偏几分钟就会出错。
 */
@Composable
fun SeatBookingsScreen(
    onOpenSignCode: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 外部刷新信号：从签到码页回来时宿主把它 +1，列表立刻重拉一次。
     *
     * 第一百零四轮：扫码签到是**服务端**改的订单状态，留在组合里的旧列表不会自己知道；
     * 用户反馈「扫完码预约状态不刷新，只有手动刷新才有效」就是因为它。
     */
    refreshKey: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bookings by remember { mutableStateOf<List<SeatBooking>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var hint by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var syncing by remember { mutableStateOf(false) }

    LaunchedEffect(reload, refreshKey) {
        loading = true
        try {
            bookings = withContext(Dispatchers.IO) { LibrarySeatApi.myBookings() }
            hint = ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            hint = context.getString(R.string.library_seat_load_failed, e.userDetail(context))
        } finally {
            loading = false
        }
    }

    /*
     * 第六十五轮：有「待签到」的订单时，每 15 秒静默重拉一次。
     *
     * 签到这一步往往不是在 App 里点的 —— 用户走到馆内的签到机前扫码，或者用别的设备完成，
     * 本机不主动重拉就会一直停在「待签到」，于是出现「已经扫码签到却提示尚未签到」。
     * 只在存在待签到订单时才轮询：全部变成使用中/已结束就自然停下，不会白白耗流量。
     *
     * 失败一律静默：屏幕上是一份仍然可用的旧数据，弹出错误条只会打断用户。
     */
    val pendingCount = bookings.count { it.isPendingSign }
    LaunchedEffect(pendingCount) {
        if (pendingCount == 0) return@LaunchedEffect
        while (true) {
            delay(15_000)
            syncing = true
            try {
                bookings = withContext(Dispatchers.IO) { LibrarySeatApi.myBookings() }
                hint = ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 静默
            } finally {
                syncing = false
            }
        }
    }

    fun run(action: SeatAction, booking: SeatBooking) {
        if (busyId != null) return
        busyId = booking.id
        scope.launch {
            try {
                val message = withContext(Dispatchers.IO) { LibrarySeatApi.perform(action, booking) }
                val okText = when (action) {
                    SeatAction.CHECK_IN -> R.string.seat_action_check_in_ok
                    SeatAction.CHECK_OUT -> R.string.seat_action_check_out_ok
                    SeatAction.STEP_OUT -> R.string.seat_action_step_out_ok
                    SeatAction.COME_BACK -> R.string.seat_action_come_back_ok
                    SeatAction.CANCEL -> R.string.seat_action_cancel_ok
                }
                showMiuixInfo(
                    context,
                    context.getString(okText),
                    message?.takeIf { it.isNotBlank() },
                    context.getString(R.string.common_close),
                )
                reload++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                showMiuixInfo(
                    context,
                    context.getString(R.string.seat_action_failed, e.userDetail(context)),
                    null,
                    context.getString(R.string.common_close),
                )
            } finally {
                busyId = null
            }
        }
    }

    fun confirmThen(titleRes: Int, message: String, action: SeatAction, booking: SeatBooking) {
        showMiuixConfirm(
            context = context,
            title = context.getString(titleRes),
            message = message,
            confirmText = context.getString(titleRes),
            dismissText = context.getString(R.string.common_cancel),
            onConfirm = { run(action, booking) },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        when {
            loading && bookings.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { InfiniteProgressIndicator(modifier = Modifier.size(22.dp)) }

            bookings.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = hint.ifBlank { stringResource(R.string.library_seat_bookings_empty) },
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp),
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                if (pendingCount > 0) {
                    item("sync") {
                        Text(
                            text = stringResource(
                                if (syncing) R.string.seat_sync_now else R.string.seat_sync_auto,
                            ),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                        )
                    }
                }
                if (hint.isNotEmpty()) {
                    item("hint") {
                        Text(
                            text = hint,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                        )
                    }
                }
                items(bookings, key = { it.id }) { booking ->
                    BookingCard(
                        booking = booking,
                        busy = busyId == booking.id,
                        onAction = { action -> run(action, booking) },
                        onCancel = {
                            confirmThen(
                                R.string.seat_cancel_confirm_title,
                                context.getString(R.string.seat_cancel_confirm),
                                SeatAction.CANCEL,
                                booking,
                            )
                        },
                        onStepOut = {
                            confirmThen(
                                R.string.seat_step_out_confirm_title,
                                context.getString(
                                    R.string.seat_step_out_confirm,
                                    booking.limitLeftBack / 60,
                                ),
                                SeatAction.STEP_OUT,
                                booking,
                            )
                        },
                        onCheckOut = {
                            confirmThen(
                                R.string.seat_check_out_confirm_title,
                                context.getString(R.string.seat_check_out_confirm),
                                SeatAction.CHECK_OUT,
                                booking,
                            )
                        },
                        onSignCode = onOpenSignCode,
                    )
                }
            }
        }
    }
}

@Composable
private fun BookingCard(
    booking: SeatBooking,
    busy: Boolean,
    onAction: (SeatAction) -> Unit,
    onCancel: () -> Unit,
    onStepOut: () -> Unit,
    onCheckOut: () -> Unit,
    onSignCode: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.library_seat_map_title, booking.roomName, booking.seatNum),
                    style = MiuixTheme.textStyles.title4,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(statusTextRes(booking.status)),
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (booking.isInUse) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.library_seat_time_row,
                    epochLabel(booking.beginAt),
                    clockLabel(booking.endAt),
                ),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(4.dp))
            // 第六十九轮：动作按钮统一为 32dp 胶囊（原来用 Miuix TextButton，两个并排会顶满一行）
            CardActionBar {
                if (busy) {
                    InfiniteProgressIndicator(modifier = Modifier.size(18.dp))
                }
                // 第七十六轮：`POST /Seat/Index/checkIn` 是给「蓝牙签到」场景用的
                // （原设计是 iBeacon 靠近检测）。馆方只配扫码签到时它必然失败，
                // 用户点了只会看到「签到失败」，而旁边「签到码」那条路才是对的。
                // 所以这里只在「不是扫码签到」的情况下才给「签到」按钮，
                // 扫码签到的入口统一由下方待签到分支的「签到码」提供。
                if (booking.canCheckIn() && !booking.signByQrCode) {
                    CardActionChip(
                        text = stringResource(R.string.seat_action_check_in),
                        onClick = { onAction(SeatAction.CHECK_IN) },
                        primary = true,
                        enabled = !busy,
                    )
                }
                if (booking.isInUse) {
                    CardActionChip(
                        text = stringResource(R.string.seat_action_step_out),
                        onClick = onStepOut,
                        primary = true,
                        enabled = !busy,
                    )
                    CardActionChip(
                        text = stringResource(R.string.seat_action_check_out),
                        onClick = onCheckOut,
                        enabled = !busy,
                    )
                }
                if (booking.isAway) {
                    CardActionChip(
                        text = stringResource(R.string.seat_action_come_back),
                        onClick = { onAction(SeatAction.COME_BACK) },
                        primary = true,
                        enabled = !busy,
                    )
                    CardActionChip(
                        text = stringResource(R.string.seat_action_check_out),
                        onClick = onCheckOut,
                        enabled = !busy,
                    )
                }
                if (booking.isPendingSign) {
                    CardActionChip(
                        text = stringResource(R.string.seat_sign_code_action),
                        onClick = onSignCode,
                        primary = true,
                        enabled = !busy,
                    )
                    CardActionChip(
                        text = stringResource(R.string.seat_action_cancel),
                        onClick = onCancel,
                        enabled = !busy,
                    )
                }
            }
        }
    }
}

/**
 * 座位签到码（二维码由服务端画好，这里负责显示、刷新，以及**轮询签到结果**）。
 *
 * 签到窗口：开始前 30 分钟 ~ 开始后 30 分钟（服务端下发，见 [SeatBooking.canCheckIn]）。
 *
 * 第七十六轮补上轮询。用户报「扫描二维码后无法成功签到，只有微信端扫才正常」，
 * 查官方前端 `ht.Seat.CodeSignPage` 才发现关键一步被我们漏了：
 * 出码之后它每隔 2 秒 `POST /Seat/Index/checkSignQRCode`（body `{"data":{"str":"<码>"}}`），
 * 直到返回 `CODE == "ok"` 才算签到完成；而「还没被扫」时服务端回的正是 `CODE != ok`，
 * 官方把这个当正常中间态继续重试。我们原来只出码、不轮询，
 * 于是签到器吃完码之后本机毫无感知，用户自然以为没签上。
 */
@Composable
fun SeatSignCodeScreen(
    modifier: Modifier = Modifier,
    /** 签到成功（签到器吃掉码、服务端已置为已签到）后回调，宿主负责退回「我的预约」并刷新 */
    onSignedIn: () -> Unit = {},
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    // 当前这张码。轮询必须拿它去问服务端，换码（reload）时要跟着换。
    var code by remember { mutableStateOf("") }
    var signed by remember { mutableStateOf(false) }
    // 轮询过程中偶尔断一下网不该吓用户，只在连续失败时给一句「仍在重试」。
    var retrying by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        loading = true
        failed = false
        signed = false
        retrying = false
        code = ""
        try {
            val pair = withContext(Dispatchers.IO) {
                val c = LibrarySeatApi.signCode()
                c to LibrarySeatApi.signCodeImage(c)
            }
            bitmap = BitmapFactory.decodeByteArray(pair.second, 0, pair.second.size)
            if (bitmap == null) {
                failed = true
            } else {
                // 码拿到之后再交给下面的轮询；顺序反了会拿着空码去问。
                code = pair.first
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            failed = true
            bitmap = null
        } finally {
            loading = false
        }
    }

    // 每 2 秒问一次「签到器有没有把我的码吃掉」。官方前端就是这个节奏。
    LaunchedEffect(code) {
        if (code.isBlank()) return@LaunchedEffect
        var misses = 0
        while (true) {
            delay(2_000)
            val ok = try {
                withContext(Dispatchers.IO) { LibrarySeatApi.pollCheckSign(code) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                misses++
                retrying = misses >= 3
                false
            }
            if (ok) {
                signed = true
                retrying = false
                // 第一百零四轮：先让「已签到成功」露一下脸，再自动退回「我的预约」；
                // 回去时宿主会把刷新信号 +1，列表立刻重拉（用户反馈「扫完码不会自动返回」）
                delay(1_200)
                onSignedIn()
                return@LaunchedEffect
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(20.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val image = bitmap
                if (loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) { InfiniteProgressIndicator(modifier = Modifier.size(22.dp)) }
                } else if (image != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(androidx.compose.ui.graphics.Color.White)
                            .padding(10.dp),
                    ) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = stringResource(R.string.seat_sign_code_title),
                            modifier = Modifier.size(220.dp),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.seat_sign_code_failed),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (signed) {
                    Text(
                        text = stringResource(R.string.seat_sign_code_ok),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                } else if (!loading && image != null) {
                    Text(
                        text = stringResource(R.string.seat_sign_code_polling),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                CardActionChip(
                    text = stringResource(R.string.seat_sign_code_refresh),
                    onClick = { if (!loading) reload++ },
                    primary = true,
                    enabled = !loading,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.seat_sign_code_hint),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        if (retrying) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.seat_sign_code_retrying),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 订单状态码 → 文案（口径见调研报告 §9：0 待签到 / 1 使用中 / 2 暂离 / ≥3 已结束） */
private fun statusTextRes(status: Int): Int = when (status) {
    0 -> R.string.seat_status_pending
    1 -> R.string.seat_status_in_use
    2 -> R.string.seat_status_away
    3 -> R.string.seat_status_checked_out
    4 -> R.string.seat_status_canceled
    5 -> R.string.seat_status_violated
    6 -> R.string.seat_status_no_return
    7 -> R.string.seat_status_system
    8 -> R.string.seat_status_refused
    else -> R.string.seat_status_unknown
}
