package org.oneworldhumanity.lifeguardai

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var browser by remember {
                mutableStateOf<WebView?>(null)
            }

            BackHandler(
                enabled = browser?.canGoBack() == true
            ) {
                browser?.goBack()
            }

            AndroidView(
                factory = { context ->
                    WebView(context).apply {

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true

                        webViewClient = object : WebViewClient() {

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {

                                val uri = request?.url ?: return false

                                if (uri.scheme.equals("tel", ignoreCase = true)) {
                                    try {
                                        val dialIntent = Intent(
                                            Intent.ACTION_DIAL,
                                            uri
                                        )
                                        startActivity(dialIntent)
                                    } catch (e: Exception) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Phone dialer is not available",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }

                                    return true
                                }

                                return false
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                url: String?
                            ): Boolean {

                                if (url.isNullOrBlank()) return false

                                val uri = Uri.parse(url)

                                if (uri.scheme.equals("tel", ignoreCase = true)) {
                                    try {
                                        val dialIntent = Intent(
                                            Intent.ACTION_DIAL,
                                            uri
                                        )
                                        startActivity(dialIntent)
                                    } catch (e: Exception) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Phone dialer is not available",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }

                                    return true
                                }

                                return false
                            }
                        }

                        webChromeClient = WebChromeClient()

                        loadUrl(
                            "file:///android_asset/index.html"
                        )

                        browser = this
                    }
                },

                update = {
                    browser = it
                }
            )
        }
    }
}
