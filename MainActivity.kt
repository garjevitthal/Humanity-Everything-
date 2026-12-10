
package org.oneworldhumanity.lifeguardai

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var webView: WebView? = null
    private var textToSpeech: TextToSpeech? = null
    private var pendingWebPermission: PermissionRequest? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null

    private val locationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            pendingGeoCallback?.invoke(
                pendingGeoOrigin,
                granted,
                false
            )

            pendingGeoCallback = null
            pendingGeoOrigin = null

            Toast.makeText(
                this,
                if (granted) "Location permission granted"
                else "Location permission not granted",
                Toast.LENGTH_SHORT
            ).show()
        }

    private val microphonePermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            val request = pendingWebPermission
            pendingWebPermission = null

            if (granted && request != null) {
                request.grant(
                    arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                )
            } else {
                request?.deny()

                Toast.makeText(
                    this,
                    "Microphone permission not granted",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        textToSpeech = TextToSpeech(this, this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {

                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding(),

                        factory = { context ->

                            WebView(context).apply {

                                webView = this

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    setGeolocationEnabled(true)
                                    javaScriptCanOpenWindowsAutomatically = true
                                    loadsImagesAutomatically = true
                                    mixedContentMode =
                                        WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                }

                                addJavascriptInterface(
                                    LifeGuardNative(),
                                    "LifeGuardNative"
                                )

                                webChromeClient = object : WebChromeClient() {

                                    override fun onGeolocationPermissionsShowPrompt(
                                        origin: String?,
                                        callback: GeolocationPermissions.Callback?
                                    ) {

                                        val fineGranted =
                                            ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            ) == PackageManager.PERMISSION_GRANTED

                                        val coarseGranted =
                                            ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            ) == PackageManager.PERMISSION_GRANTED

                                        if (fineGranted || coarseGranted) {
                                            callback?.invoke(origin, true, false)
                                        } else {
                                            pendingGeoCallback = callback
                                            pendingGeoOrigin = origin

                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        }
                                    }

                                    override fun onPermissionRequest(
                                        request: PermissionRequest?
                                    ) {
                                        request ?: return

                                        val wantsAudio =
                                            request.resources.contains(
                                                PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                            )

                                        if (!wantsAudio) {
                                            request.deny()
                                            return
                                        }

                                        val granted =
                                            ContextCompat.checkSelfPermission(
                                                this@MainActivity,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED

                                        if (granted) {
                                            request.grant(
                                                arrayOf(
                                                    PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                                )
                                            )
                                        } else {
                                            pendingWebPermission = request

                                            microphonePermissionLauncher.launch(
                                                Manifest.permission.RECORD_AUDIO
                                            )
                                        }
                                    }
                                }

                                webViewClient = object : WebViewClient() {

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {

                                        val url = request?.url?.toString()
                                            ?: return false

                                        return handleUrl(view, url)
                                    }

                                    @Deprecated("Deprecated in Java")
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        url: String?
                                    ): Boolean {
                                        return handleUrl(view, url ?: "")
                                    }
                                }

                                loadUrl(
                                    "file:///android_asset/index.html"
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    private fun handleUrl(
        view: WebView?,
        rawUrl: String
    ): Boolean {

        if (rawUrl.isBlank()) return false

        if (rawUrl.startsWith("intent://")) {

            val converted = convertIntentUrl(rawUrl)

            if (converted != null) {
                view?.loadUrl(converted)
            } else {
                Toast.makeText(
                    this,
                    "Map link could not be opened",
                    Toast.LENGTH_SHORT
                ).show()
            }

            return true
        }

        return when {

            rawUrl.startsWith("tel:") -> {
                openExternalIntent(
                    Intent(Intent.ACTION_DIAL, Uri.parse(rawUrl))
                )
                true
            }

            rawUrl.startsWith("sms:") -> {
                openExternalIntent(
                    Intent(Intent.ACTION_SENDTO, Uri.parse(rawUrl))
                )
                true
            }

            rawUrl.startsWith("mailto:") -> {
                openExternalIntent(
                    Intent(Intent.ACTION_SENDTO, Uri.parse(rawUrl))
                )
                true
            }

            rawUrl.startsWith("geo:") -> {

                val geoUri = Uri.parse(rawUrl)

                val mapUrl =
                    "https://www.google.com/maps/search/?api=1&query=" +
                    Uri.encode(geoUri.schemeSpecificPart)

                view?.loadUrl(mapUrl)
                true
            }

            rawUrl.startsWith("https://") ||
            rawUrl.startsWith("http://") -> {
                false
            }

            else -> true
        }
    }

    private fun convertIntentUrl(rawUrl: String): String? {

        return try {

            val data = rawUrl.substringBefore("#Intent;")
            val intentPart = rawUrl.substringAfter("#Intent;", "")

            val scheme = Regex("scheme=([^;]+)")
                .find(intentPart)
                ?.groupValues
                ?.get(1) ?: "https"

            val path = data.removePrefix("intent://")

            "$scheme://$path"

        } catch (e: Exception) {
            null
        }
    }

    private fun openExternalIntent(intent: Intent) {

        try {
            startActivity(intent)

        } catch (e: ActivityNotFoundException) {

            Toast.makeText(
                this,
                "No compatible app found",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    inner class LifeGuardNative {

        @JavascriptInterface
        fun openSms(number: String, message: String) {

            runOnUiThread {

                try {

                    val uri = Uri.parse(
                        "smsto:${Uri.encode(number)}"
                    )

                    val intent = Intent(
                        Intent.ACTION_SENDTO,
                        uri
                    )

                    intent.putExtra("sms_body", message)

                    startActivity(intent)

                } catch (e: Exception) {

                    copyMessage(message)

                    Toast.makeText(
                        this@MainActivity,
                        "SMS app unavailable. Message copied.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun speak(message: String) {

            runOnUiThread {

                textToSpeech?.speak(
                    message,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "lifeguard_speech"
                )
            }
        }

        @JavascriptInterface
        fun stopSpeaking() {

            runOnUiThread {
                textToSpeech?.stop()
            }
        }

        @JavascriptInterface
        fun copyMessage(message: String) {

            runOnUiThread {

                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE)
                        as ClipboardManager

                clipboard.setPrimaryClip(
                    ClipData.newPlainText(
                        "LifeGuard AI",
                        message
                    )
                )
            }
        }
    }

    override fun onInit(status: Int) {

        if (status == TextToSpeech.SUCCESS) {
            textToSpeech?.language = Locale.ENGLISH
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {

        if (webView?.canGoBack() == true) {
            webView?.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {

        webView?.apply {
            stopLoading()
            removeJavascriptInterface("LifeGuardNative")
            destroy()
        }

        webView = null

        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null

        super.onDestroy()
    }
}
