package com.sonara.app.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sonara.app.AuraViewModel
import com.sonara.app.data.CloudApiException
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private sealed interface KugouQrState {
    data object Loading : KugouQrState
    data class Showing(val image: String) : KugouQrState
    data class Failed(val message: String) : KugouQrState
}

/**
 * Kugou QR login: asks the local Kugou server for a QR code, shows it, and
 * polls /login/qr/check until the user confirms in the Kugou app. On success
 * the session is already persisted by [com.sonara.app.data.KugouApi]; the
 * ViewModel is only notified so it can refresh state and run the check-in.
 */
@Composable
internal fun KugouLoginDialog(model: AuraViewModel, onDismiss: () -> Unit) {
    var state by remember { mutableStateOf<KugouQrState>(KugouQrState.Loading) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        state = KugouQrState.Loading
        try {
            model.app.kugou.registerDevice()
            val key = model.app.kugou.loginQrKey()
            val image = model.app.kugou.loginQrImage(key)
            state = KugouQrState.Showing(image)
            // Poll for the scan result until the dialog is dismissed.
            while (true) {
                delay(2500)
                val account = try {
                    model.app.kugou.loginQrCheck(key)
                } catch (e: CloudApiException) {
                    if (e.message == "QR_EXPIRED") {
                        state = KugouQrState.Failed(tr("kugou_qr_expired", "二维码已过期，请刷新"))
                        return@LaunchedEffect
                    }
                    null
                }
                if (account != null) {
                    model.onKugouLoginSuccess(account)
                    onDismiss()
                    return@LaunchedEffect
                }
            }
        } catch (e: Exception) {
            state = KugouQrState.Failed(
                if (e is CloudApiException && e.message == "KUGOU_SERVER_UNAVAILABLE") {
                    tr("kugou_server_unavailable", "酷狗服务不可用（本地服务未启动）")
                } else {
                    tr("kugou_login_failed", "酷狗登录失败，请检查网络后重试")
                },
            )
        }
    }

    WindowDialog(show = true, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = tr("kugou_login_title", "酷狗音乐登录"),
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("kugou_login_hint", "使用酷狗音乐 App 扫码登录"),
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
                is KugouQrState.Showing -> QrImage(current.image)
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
            Spacer(Modifier.height(16.dp))
            GlassDialogButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(tr("cancel", "取消"))
            }
        }
    }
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
