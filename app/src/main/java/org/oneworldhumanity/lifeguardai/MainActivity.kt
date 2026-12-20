
package org.oneworldhumanity.lifeguardai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private var webView: WebView? = null

    private val website = "https://garjevitthal.github.io/Humanity-Everything-/"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var canGoBack by remember { mutableStateOf(false) }

            val permissionLauncher =
                rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { }

            LaunchedEffect(Unit) {
                val required = arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.RECORD_AUDIO
                )

                val missing = required.filter {
                    ContextCompat.checkSelfPermission(
                        this@MainActivity, it
                    ) != PackageManager.PERMISSION_GRANTED
                }

                if (missing.isNotEmpty()) {
                    permissionLauncher.launch(missing.toTypedArray())
                }
            }

            BackHandler(enabled = canGoBack) {
                webView?.goBack()
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        webView = this

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.setGeolocationEnabled(true)
                        settings.mediaPlaybackRequiresUserGesture = true

                        webViewClient = object : WebViewClient() {

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: android.webkit.WebResourceRequest
                            ): Boolean {
                                val uri = request.url
                                val url = uri.toString()

                                if (
                                    uri.scheme == "tel" ||
                                    uri.scheme == "sms" ||
                                    uri.scheme == "mailto" ||
                                    uri.scheme == "geo"
                                ) {
                                    startActivity(
                                        Intent(Intent.ACTION_VIEW, uri)
                                    )
                                    return true
                                }

                                return false
                            }

                            override fun onPageFinished(
                                view: WebView,
                                url: String
                            ) {
                                canGoBack = view.canGoBack()
                            }
                        }

                        webChromeClient = object : WebChromeClient() {

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String,
                                callback: GeolocationPermissions.Callback
                            ) {
                                val hasLocation =
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED ||
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    ) == PackageManager.PERMISSION_GRANTED

                                val uri = Uri.parse(origin)
                                val trusted =
                                    uri.scheme == "https" &&
                                    uri.host == "garjevitthal.github.io"

                                callback.invoke(
                                    origin,
                                    trusted && hasLocation,
                                    false
                                )
                            }

                            override fun onPermissionRequest(
                                request: PermissionRequest
                            ) {
                                runOnUiThread {
                                    val uri = Uri.parse(
                                        request.origin.toString()
                                    )

                                    val trusted =
                                        uri.scheme == "https" &&
                                        uri.host == "garjevitthal.github.io"

                                    val hasAudio =
                                        ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED

                                    val audioOnly =
                                        request.resources.all {
                                            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                        }

                                    if (trusted && hasAudio && audioOnly) {
                                        request.grant(request.resources)
                                    } else {
                                        request.deny()
                                    }
                                }
                            }
                        }

                        loadUrl(website)
                    }
                }
            )
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
