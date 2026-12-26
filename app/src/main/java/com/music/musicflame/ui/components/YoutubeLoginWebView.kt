package com.music.musicflame.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.music.musicflame.ui.icons.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.music.musicflame.R
import com.music.musicflame.api.YoutubeAccountFeed

/**
 * Pantalla de inicio de sesión de la cuenta de Google/YouTube dentro de la app. La app NO ve ni guarda la
 * contraseña: el login ocurre en el WebView y solo se conservan las cookies de sesión (CookieManager).
 * Cuando aparece la cookie de sesión de youtube.com, llama a [onLoggedIn].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubeLoginWebView(
    onLoggedIn: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)
    val onLoggedInState = rememberUpdatedState(onLoggedIn)

    val loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&continue=" +
        Uri.encode("https://www.youtube.com/signin?action_handle_signin=true&app=desktop&next=%2F")

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.main_close))
                }
                Text(
                    stringResource(R.string.yt_login_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        // Google rechaza el login si detecta un WebView embebido ("; wv" y "Version/x.y").
                        settings.userAgentString = settings.userAgentString
                            .replace("; wv", "")
                            .replace(Regex("Version/\\d+\\.\\d+\\s"), "")
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        cookies.setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                cookies.flush()
                                val host = url?.let { Uri.parse(it).host }.orEmpty()
                                if (host.endsWith("youtube.com") && YoutubeAccountFeed.isLoggedIn()) {
                                    onLoggedInState.value.invoke()
                                }
                            }
                        }
                        loadUrl(loginUrl)
                    }
                },
                onRelease = { it.destroy() }
            )
        }
    }
}
