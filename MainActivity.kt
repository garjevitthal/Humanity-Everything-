
package org.oneworldhumanity.lifeguardai

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import java.util.Locale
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {

    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingAudioRequest: PermissionRequest? = null

    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: Pair<String, String>? = null

    private fun initializeSpeech() {
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                pendingSpeech?.let { (text, language) ->
                    speakNative(text, language)
                }
                pendingSpeech = null
            } else {
                Toast.makeText(
                    this,
                    "Voice output unavailable. Check Android Text-to-speech settings.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun speakNative(text: String, language: String) {
        if (!ttsReady) {
            pendingSpeech = text to language
            return
        }

        val locale = Locale.forLanguageTag(
            language.ifBlank { "hi-IN" }
        )

        val result = textToSpeech?.setLanguage(locale)

        if (
            result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            textToSpeech?.language = Locale.ENGLISH
        }

        textToSpeech?.setSpeechRate(0.95f)
        textToSpeech?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "lifeguard-ai-reply"
        )
    }

    private inner class LifeGuardBridge {
        @JavascriptInterface
        fun speak(text: String, language: String) {
            runOnUiThread {
                speakNative(text, language)
            }
        }
    }

    private val locationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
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
                    "Location permission denied.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val microphonePermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            val request = pendingAudioRequest
            pendingAudioRequest = null

            if (granted) {
                request?.grant(
                    arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                )
            } else {
                request?.deny()

                Toast.makeText(
                    this,
                    "Microphone permission is needed.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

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

        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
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
            microphonePermissionLauncher.launch(
                Manifest.permission.RECORD_AUDIO
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initializeSpeech()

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
                        settings.javaScriptCanOpenWindowsAutomatically = true

                        addJavascriptInterface(
                            LifeGuardBridge(),
                            "LifeGuardNative"
                        )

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
                                return handleExternalUrl(Uri.parse(url))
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

                "intent" -> {
                    openIntentUrl(uri.toString())
                    return true
                }

                "https", "http" -> {
                    val host = uri.host?.lowercase() ?: ""

                    if (
                        host.contains("google.com") &&
                        uri.path?.contains("maps") == true
                    ) {
                        openExternal(uri)
                        return true
                    }

                    return false
                }

                "geo" -> {
                    openExternal(uri)
                    return true
                }

                "tel" -> {
                    startActivity(
                        Intent(Intent.ACTION_DIAL, uri)
                    )
                    return true
                }

                "sms", "smsto" -> {
                    handleSms(uri)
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
                "Unable to open this action.",
                Toast.LENGTH_LONG
            ).show()

            return true
        }

        return false
    }

    private fun handleSms(uri: Uri) {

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

        val smsIntent = Intent(
            Intent.ACTION_SENDTO,
            smsUri
        ).apply {
            putExtra("sms_body", body)
        }

        try {
            startActivity(smsIntent)

        } catch (smsError: Exception) {

            val shareText = if (body.isBlank()) {
                "To: $number"
            } else {
                "To: $number\n\n$body"
            }

            val shareIntent = Intent(
                Intent.ACTION_SEND
            ).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }

            try {
                startActivity(
                    Intent.createChooser(
                        shareIntent,
                        "Share SOS message"
                    )
                )

            } catch (shareError: Exception) {

                val clipboard =
                    getSystemService(CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager

                clipboard.setPrimaryClip(
                    android.content.ClipData.newPlainText(
                        "SOS message",
                        shareText
                    )
                )

                Toast.makeText(
                    this,
                    "SOS message copied. Open messaging app and paste it.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun openIntentUrl(rawUrl: String) {
        try {
            val intent = Intent.parseUri(
                rawUrl,
                Intent.URI_INTENT_SCHEME
            )

            val fallbackUrl = intent.getStringExtra(
                "browser_fallback_url"
            )

            try {
                startActivity(intent)

            } catch (e: ActivityNotFoundException) {
                if (!fallbackUrl.isNullOrBlank()) {
                    openExternal(Uri.parse(fallbackUrl))
                } else {
                    openExternal(
                        Uri.parse("https://www.google.com/maps/")
                    )
                }
            }

        } catch (e: Exception) {
            openExternal(
                Uri.parse("https://www.google.com/maps/")
            )
        }
    }

    private fun openExternal(uri: Uri) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, uri)
            )

        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "No suitable app is available.",
                Toast.LENGTH_LONG
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to open this link.",
                Toast.LENGTH_LONG
            ).show()
        }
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

        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        ttsReady = false

        super.onDestroy()
    }
}
