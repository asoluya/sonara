package com.sonara.app.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudAccount
import com.sonara.app.data.CloudApiException
import com.sonara.app.data.KugouCellphoneResult
import com.sonara.app.data.KugouLoginAccount
import com.sonara.app.data.KugouQqCheck
import com.sonara.app.data.KugouWxCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class KugouLoginMode { QR, CAPTCHA, QQ, WX }

private sealed interface KugouQrState {
    data object Loading : KugouQrState
    data class Showing(val image: String) : KugouQrState
    data class Failed(val message: String) : KugouQrState
}

/** One poll outcome shared by the three QR scan panes (Kugou app / QQ / WeChat). */
private sealed interface ScanPoll {
    data object Waiting : ScanPoll
    data object Scanned : ScanPoll
    data class Success(val account: CloudAccount) : ScanPoll
}

/** Internal error codes are pure ASCII snake case; anything else is a server message. */
private val ERROR_CODE_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

/** Error text for login actions: server messages pass through, internal codes become a generic line. */
private fun loginErrorText(e: Exception, generic: String): String = when {
    e is CloudApiException && e.message == "KUGOU_SERVER_UNAVAILABLE" ->
        tr("kugou_server_unavailable", "酷狗服务不可用（本地服务未启动）")
    e is CloudApiException && !e.message.isNullOrBlank() && !ERROR_CODE_PATTERN.matches(e.message!!) ->
        e.message!!
    else -> generic
}

/**
 * Kugou login with four modes: Kugou app QR scan, SMS code, QQ QR scan and
 * WeChat QR scan. On success the session is already persisted by
 * [com.sonara.app.data.KugouApi]; the ViewModel is only notified so it can
 * refresh state and run the check-in.
 */
@Composable
internal fun KugouLoginDialog(model: AuraViewModel, onDismiss: () -> Unit) {
    val onSuccess: (CloudAccount) -> Unit = { account ->
        model.onKugouLoginSuccess(account)
        onDismiss()
    }
    WindowDialog(show = true, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            KugouLoginContent(model, onSuccess)
            Spacer(Modifier.height(16.dp))
            GlassDialogButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(tr("cancel", "取消"))
            }
        }
    }
}

/**
 * The tabbed login body (title, mode tabs, panes) without any dialog chrome,
 * so hosts that cannot show a [WindowDialog] (the OOBE flow lives outside the
 * main shell's popup host) can embed it as a regular page instead.
 */
@Composable
internal fun KugouLoginContent(model: AuraViewModel, onSuccess: (CloudAccount) -> Unit) {
    var mode by remember { mutableStateOf(KugouLoginMode.QR) }
    Text(
        text = tr("kugou_login_title", "酷狗音乐登录"),
        style = MiuixTheme.textStyles.title4,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KugouModeTab(tr("kugou_mode_qr", "扫码"), mode == KugouLoginMode.QR, Modifier.weight(1f)) {
            mode = KugouLoginMode.QR
        }
        KugouModeTab(tr("kugou_mode_captcha", "短信"), mode == KugouLoginMode.CAPTCHA, Modifier.weight(1f)) {
            mode = KugouLoginMode.CAPTCHA
        }
        KugouModeTab(tr("kugou_mode_qq", "QQ"), mode == KugouLoginMode.QQ, Modifier.weight(1f)) {
            mode = KugouLoginMode.QQ
        }
        KugouModeTab(tr("kugou_mode_wx", "微信"), mode == KugouLoginMode.WX, Modifier.weight(1f)) {
            mode = KugouLoginMode.WX
        }
    }
    Spacer(Modifier.height(16.dp))
    when (mode) {
        KugouLoginMode.QR -> KugouAppQrPane(model, onSuccess)
        KugouLoginMode.CAPTCHA -> KugouCaptchaPane(model, onSuccess)
        KugouLoginMode.QQ -> KugouQqQrPane(model, onSuccess)
        KugouLoginMode.WX -> KugouWxQrPane(model, onSuccess)
    }
}

@Composable
private fun KugouModeTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    GlassDialogButton(
        onClick = onClick,
        modifier = modifier,
        colors = if (selected) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
    ) { Text(label) }
}

/** Kugou app QR scan: the original login flow, unchanged. */
@Composable
private fun KugouAppQrPane(model: AuraViewModel, onSuccess: (CloudAccount) -> Unit) {
    KugouScanPane(
        hint = tr("kugou_login_hint", "使用酷狗音乐 App 扫码登录"),
        scannedHint = tr("kugou_scanned_hint", "已扫码，请在手机上确认"),
        createSession = {
            model.app.kugou.registerDevice()
            val key = model.app.kugou.loginQrKey()
            key to model.app.kugou.loginQrImage(key)
        },
        sessionImage = { it.second },
        poll = { session ->
            when (val account = model.app.kugou.loginQrCheck(session.first)) {
                null -> ScanPoll.Waiting
                else -> ScanPoll.Success(account)
            }
        },
        codeMessages = mapOf("QR_EXPIRED" to tr("kugou_qr_expired", "二维码已过期，请刷新")),
        onSuccess = onSuccess,
    )
}

/** QQ QR scan (the Kugou account's QQ login, served by the local Kugou server). */
@Composable
private fun KugouQqQrPane(model: AuraViewModel, onSuccess: (CloudAccount) -> Unit) {
    KugouScanPane(
        hint = tr("kugou_qq_hint", "使用手机 QQ 扫码登录"),
        scannedHint = tr("kugou_qq_scanned_hint", "已扫码，请在 QQ 中确认"),
        createSession = { model.app.kugou.qqQrCreate() },
        sessionImage = { it.image },
        poll = { session ->
            when (val result = model.app.kugou.qqQrCheck(session)) {
                KugouQqCheck.Waiting -> ScanPoll.Waiting
                KugouQqCheck.Scanned -> ScanPoll.Scanned
                is KugouQqCheck.Success -> ScanPoll.Success(result.account)
            }
        },
        codeMessages = mapOf("QQ_QR_EXPIRED" to tr("kugou_qr_expired", "二维码已过期，请刷新")),
        onSuccess = onSuccess,
    )
}

/** WeChat QR scan (the Kugou account's WeChat login, via /login/openplat). */
@Composable
private fun KugouWxQrPane(model: AuraViewModel, onSuccess: (CloudAccount) -> Unit) {
    KugouScanPane(
        hint = tr("kugou_wx_hint", "使用微信扫码登录"),
        scannedHint = tr("kugou_wx_scanned_hint", "已扫码，请在微信中确认"),
        createSession = { model.app.kugou.wxQrCreate() },
        sessionImage = { it.image },
        poll = { session ->
            when (val result = model.app.kugou.wxQrCheck(session.uuid)) {
                KugouWxCheck.Waiting -> ScanPoll.Waiting
                KugouWxCheck.Scanned -> ScanPoll.Scanned
                is KugouWxCheck.Success -> ScanPoll.Success(result.account)
            }
        },
        codeMessages = mapOf(
            "WX_QR_EXPIRED" to tr("kugou_qr_expired", "二维码已过期，请刷新"),
            "WX_QR_REJECTED" to tr("kugou_wx_rejected", "已拒绝登录，请刷新重试"),
        ),
        onSuccess = onSuccess,
    )
}

/**
 * Shared QR scan pane: creates a session, shows its QR image and polls until
 * the user confirms, the code expires or the flow is cancelled by switching
 * tabs / dismissing the dialog. [codeMessages] translates the internal error
 * codes thrown by the poll into user-facing text; server messages pass
 * through unchanged.
 */
@Composable
private fun <T> KugouScanPane(
    hint: String,
    scannedHint: String,
    createSession: suspend () -> T,
    sessionImage: (T) -> String,
    poll: suspend (T) -> ScanPoll,
    codeMessages: Map<String, String>,
    onSuccess: (CloudAccount) -> Unit,
) {
    var state by remember { mutableStateOf<KugouQrState>(KugouQrState.Loading) }
    var scanned by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        state = KugouQrState.Loading
        scanned = false
        try {
            val session = createSession()
            state = KugouQrState.Showing(sessionImage(session))
            // Poll for the scan result until the dialog is dismissed.
            while (true) {
                delay(2500)
                val result = try {
                    poll(session)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: CloudApiException) {
                    val message = codeMessages[e.message] ?: loginErrorText(
                        e, tr("kugou_login_failed", "酷狗登录失败，请检查网络后重试"))
                    state = KugouQrState.Failed(message)
                    return@LaunchedEffect
                }
                when (result) {
                    ScanPoll.Waiting -> Unit
                    ScanPoll.Scanned -> scanned = true
                    is ScanPoll.Success -> {
                        onSuccess(result.account)
                        return@LaunchedEffect
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            state = KugouQrState.Failed(
                loginErrorText(e, tr("kugou_login_failed", "酷狗登录失败，请检查网络后重试")))
        }
    }

    Text(
        text = hint,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))
    when (val current = state) {
        KugouQrState.Loading -> Text(
            text = tr("kugou_qr_loading", "正在生成二维码…"),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        is KugouQrState.Showing -> {
            QrImage(current.image)
            if (scanned) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = scannedHint,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        is KugouQrState.Failed -> {
            Text(
                text = current.message,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            GlassDialogButton(
                onClick = { attempt++ },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) { Text(tr("retry", "重试")) }
        }
    }
}

/** SMS code login: phone number + captcha, with the multi-account chooser md3Music has. */
@Composable
private fun KugouCaptchaPane(model: AuraViewModel, onSuccess: (CloudAccount) -> Unit) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var loggingIn by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<KugouLoginAccount>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000)
            countdown--
        }
    }

    fun submit(userId: String? = null) {
        if (loggingIn) return
        if (phone.length != 11) {
            status = tr("kugou_phone_invalid", "请输入11位手机号")
            return
        }
        if (code.isBlank()) {
            status = tr("kugou_code_empty", "请输入验证码")
            return
        }
        loggingIn = true
        status = tr("kugou_logging_in", "登录中…")
        scope.launch {
            try {
                when (val result = model.app.kugou.loginByCellphone(phone, code, userId)) {
                    is KugouCellphoneResult.Success -> onSuccess(result.account)
                    is KugouCellphoneResult.ChooseAccount -> {
                        candidates = result.accounts
                        status = tr("kugou_choose_account", "该手机号绑定多个账号，请选择要登录的账号")
                        loggingIn = false
                    }
                }
            } catch (e: Exception) {
                status = loginErrorText(e, tr("kugou_login_failed_retry", "登录失败，请重试"))
                loggingIn = false
            }
        }
    }

    // A full 6-digit code submits itself, like md3Music.
    LaunchedEffect(code) {
        if (code.length == 6) submit()
    }

    fun sendCode() {
        if (sending || countdown > 0) return
        if (phone.length != 11) {
            status = tr("kugou_phone_invalid", "请输入11位手机号")
            return
        }
        sending = true
        scope.launch {
            try {
                model.app.kugou.sendCaptcha(phone)
                status = tr("kugou_captcha_sent", "验证码已发送")
                countdown = 60
            } catch (e: Exception) {
                status = loginErrorText(e, tr("kugou_captcha_send_failed", "发送验证码失败"))
            }
            sending = false
        }
    }

    AuraTextField(
        value = phone,
        onValueChange = { phone = it.filter { c -> c.isDigit() }.take(11) },
        label = tr("kugou_phone_label", "手机号"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AuraTextField(
            value = code,
            onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
            label = tr("kugou_code_label", "验证码"),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(10.dp))
        GlassDialogButton(
            onClick = { sendCode() },
            enabled = !sending && countdown == 0,
        ) {
            Text(
                if (countdown > 0) "${countdown}s"
                else tr("kugou_send_code", "发送验证码"),
            )
        }
    }
    if (candidates.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth()) {
            candidates.forEach { account ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !loggingIn) { submit(account.userId) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (account.avatar.isNotBlank()) {
                        Artwork(account.avatar, Modifier.size(40.dp), cornerRadius = 20.dp)
                        Spacer(Modifier.size(12.dp))
                    }
                    Column {
                        Text(
                            text = account.nickname.ifBlank { "账号 ${account.userId}" },
                            style = MiuixTheme.textStyles.body1,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = account.userId,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
    status?.let { message ->
        Spacer(Modifier.height(12.dp))
        Text(
            text = message,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassDialogButton(
        onClick = { submit() },
        enabled = !loggingIn,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColorsPrimary(),
    ) { Text(tr("login", "登录")) }
}

@Composable
private fun QrImage(image: String) {
    val bitmap = remember(image) {
        val base64 = when {
            image.startsWith("data:") -> image.substringAfter("base64,", "")
            image.startsWith("http") -> null
            else -> image
        }
        base64?.takeIf { it.isNotBlank() }?.let { encoded ->
            runCatching {
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(220.dp))
    } else if (image.startsWith("http")) {
        Artwork(image, Modifier.size(220.dp), cornerRadius = 12.dp)
    } else {
        Text(
            text = tr("kugou_qr_unavailable", "二维码生成失败"),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
