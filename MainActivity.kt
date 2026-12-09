
package org.oneworldhumanity.lifeguardai

import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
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

                        webViewClient = WebViewClient()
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
