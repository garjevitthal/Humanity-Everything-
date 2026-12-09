package org.oneworldhumanity.lifeguardai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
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

    private val LOCATION_REQUEST = 101
    private val MICROPHONE_REQUEST = 102

    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingAudioRequest: PermissionRequest? = null

    private fun hasLocationPermission(): Boolean {
        val fine = checkSelfPermission(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarse = checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return fine || coarse
    }

    private fun requestGeoPermission(
        origin: String,
        callback: GeolocationPermissions.Callback
    ) {
        if (hasLocationPermission()) {
            callback.invoke(origin, true, false)
            return
        }

        pendingGeoOrigin = origin
        pendingGeoCallback = callback

        requestPermissions(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            LOCATION_REQUEST
        )
    }

    private fun handleWebPermission(request: PermissionRequest) {
        val wantsAudio = request.resources.contains(
            PermissionRequest.RESOURCE_AUDIO_CAPTURE
        )

        if (!wantsAudio) {
            request.deny()
            return
        }

        val granted = checkSelfPermission(
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            request.grant(
                arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            )
        } else {
            pendingAudioRequest = request

            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                MICROPHONE_REQUEST
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        when (requestCode) {

            LOCATION_REQUEST -> {
                val granted = hasLocationPermission()

                pendingGeoCallback?.invoke(
                    pendingGeoOrigin ?: "",
                    granted,
                    false
                )

                pendingGeoCallback = null
                pendingGeoOrigin = null

                if (!granted) {
                    Toast.makeText(
                        this,
                        "Location permission denied. Please allow location to use Nearby and SOS location.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            MICROPHONE_REQUEST -> {
                val request = pendingAudioRequest
                pendingAudioRequest = null

                if (
                    checkSelfPermission(
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    request?.grant(
                        arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    )
                } else {
                    request?.deny()

                    Toast.makeText(
                        this,
                        "Microphone permission is needed for voice input.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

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
                        settings.setGeolocationEnabled(true)
                        settings.mediaPlaybackRequiresUserGesture = false

                        webViewClient = object : WebViewClient() {

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                return handleExternalUrl(uri)
                            }

                            @Suppress("DEPRECATION")
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                url: String?
                            ): Boolean {
                                if (url.isNullOrBlank()) return false

                                return handleExternalUrl(
                                    Uri.parse(url)
                                )
                            }
                        }

                        webChromeClient = object : WebChromeClient() {

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?
                            ) {
                                if (origin == null || callback == null) {
                                    callback?.invoke(
                                        origin ?: "",
                                        false,
                                        false
                                    )
                                    return
                                }

                                requestGeoPermission(origin, callback)
                            }

                            override fun onPermissionRequest(
                                request: PermissionRequest?
                            ) {
                                if (request == null) return

                                runOnUiThread {
                                    handleWebPermission(request)
                                }
                            }

                            override fun onPermissionRequestCanceled(
                                request: PermissionRequest?
                            ) {
                                if (pendingAudioRequest == request) {
                                    pendingAudioRequest = null
                                }
                            }
                        }

                        loadUrl("file:///android_asset/index.html")

                        browser = this
                    }
                },

                update = {
                    browser = it
                }
            )
        }
    }

    private fun handleExternalUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false

        try {
            when (scheme) {

                "tel" -> {
                    startActivity(
                        Intent(Intent.ACTION_DIAL, uri)
                    )
                    return true
                }

                "sms", "smsto" -> {
                    val number = uri.schemeSpecificPart
                        .substringBefore("?")
                        .substringBefore("#")
                        .removePrefix("//")
                        .trim()

                    val body = uri.getQueryParameter("body") ?: ""

                    val smsUri = Uri.fromParts(
                        "smsto",
                        number,
                        null
                    )

                    val intent = Intent(
                        Intent.ACTION_SENDTO,
                        smsUri
                    ).apply {
                        putExtra("sms_body", body)
                    }

                    startActivity(intent)
                    return true
                }

                "mailto" -> {
                    startActivity(
                        Intent(Intent.ACTION_SENDTO, uri)
                    )
                    return true
                }
            }

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "This action is not available on this device.",
                Toast.LENGTH_LONG
            ).show()

            return true
        }

        return false
    }

    override fun onDestroy() {
        pendingAudioRequest?.deny()
        pendingAudioRequest = null

        pendingGeoCallback?.invoke(
            pendingGeoOrigin ?: "",
            false,
            false
        )

        pendingGeoCallback = null
        pendingGeoOrigin = null

        super.onDestroy()
    }
}
