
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
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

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
                    "Voice output is unavailable. Check Android Text-to-speech settings.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun speakNative(text: String, language: String) {
        if (text.isBlank()) return

        if (!ttsReady) {
            pendingSpeech = text to language
            return
        }

        val locale = Locale.forLanguageTag(
            language.ifBlank { "en-IN" }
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

        // Opens SMS application with a prepared draft.
        // SMS is never sent automatically.
        @JavascriptInterface
        fun openSms(number: String, body: String) {
            runOnUiThread {
                openSmsDraft(number, body)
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
                    "Location permission denied. You can still prepare an SMS without location.",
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
                    "Microphone permission was denied.",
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
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding(),

                factory = { context ->
                    WebView(context).apply {

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.setGeolocationEnabled(true)
                        settings.mediaPlaybackRequiresUserGesture = false

                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)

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

                                // Keep embedded map and iframe content inside WebView.
                                if (!request.isForMainFrame) {
                                    return false
                                }

                                // Handle Google Maps intent links inside WebView.
                                if (
                                    openGoogleMapsIntentInsideWebView(
                                        view,
                                        uri.toString()
                                    )
                                ) {
                                    return true
                                }

                                // Keep normal Google Maps HTTPS pages inside WebView.
                                if (isGoogleMapsUrl(uri)) {
                                    return false
                                }

                                return handleExternalUrl(uri)
                            }

                            @Suppress("DEPRECATION")
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                url: String?
                            ): Boolean {

                                if (url.isNullOrBlank()) return false

                                val uri = Uri.parse(url)

                                // Compatibility for older Android versions.
                                if (
                                    openGoogleMapsIntentInsideWebView(
                                        view,
                                        url
                                    )
                                ) {
                                    return true
                                }

                                if (isGoogleMapsUrl(uri)) {
                                    return false
                                }

                                return handleExternalUrl(uri)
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

    // Convert Google Maps intent:// URLs into HTTPS URLs.
    // This keeps supported Maps pages inside the app's WebView.
    private fun openGoogleMapsIntentInsideWebView(
        view: WebView?,
        rawUrl: String
    ): Boolean {

        if (!rawUrl.startsWith("intent:", ignoreCase = true)) {
            return false
        }

        if (
            !rawUrl.contains("google.com/maps", ignoreCase = true) &&
            !rawUrl.contains("maps.google.com", ignoreCase = true)
        ) {
            return false
        }

        val fallback = try {
            Intent.parseUri(
                rawUrl,
                Intent.URI_INTENT_SCHEME
            ).getStringExtra("browser_fallback_url")
        } catch (e: Exception) {
            null
        }

        val direct = rawUrl
            .substringBefore("#Intent;")
            .replaceFirst(
                Regex("^intent://", RegexOption.IGNORE_CASE),
                "https://"
            )

        val target = listOfNotNull(fallback, direct)
            .firstOrNull { candidate ->
                val uri = Uri.parse(candidate)
                uri.scheme == "https" && isGoogleMapsUrl(uri)
            } ?: "https://www.google.com/maps/"

        view?.loadUrl(target)
        return true
    }

    private fun isGoogleMapsUrl(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path?.lowercase() ?: ""

        return (
            host == "maps.google.com" ||
            host == "maps.app.goo.gl" ||
            (
                (host == "google.com" || host == "www.google.com") &&
                path.startsWith("/maps")
            )
        )
    }

    private fun handleExternalUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false

        return try {
            when (scheme) {
                "intent" -> {
                    openIntentUrl(uri.toString())
                    true
                }

                "https", "http" -> {
                    openExternal(uri)
                    true
                }

                "geo" -> {
                    openExternal(uri)
                    true
                }

                "tel" -> {
                    startActivity(
                        Intent(Intent.ACTION_DIAL, uri)
                    )
                    true
                }

                "sms", "smsto" -> {
                    handleSms(uri)
                    true
                }

                "mailto" -> {
                    startActivity(
                        Intent(Intent.ACTION_SENDTO, uri)
                    )
                    true
                }

                else -> false
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to open this action.",
                Toast.LENGTH_LONG
            ).show()
            true
        }
    }

    private fun handleSms(uri: Uri) {
        val rawPart = uri.schemeSpecificPart ?: ""

        val number = rawPart
            .substringBefore("?")
            .substringBefore("#")
            .removePrefix("//")
            .trim()

        val body = uri.getQueryParameter("body") ?: ""

        openSmsDraft(number, body)
    }

    private fun openSmsDraft(number: String, body: String) {
        val cleanNumber = number.trim()

        if (cleanNumber.isBlank()) {
            Toast.makeText(
                this,
                "Contact number is missing.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val smsText = body

        val smsUri = Uri.fromParts(
            "smsto",
            cleanNumber,
            null
        )

        val smsIntent = Intent(
            Intent.ACTION_SENDTO,
            smsUri
        ).apply {
            putExtra("sms_body", smsText)
            putExtra(Intent.EXTRA_TEXT, smsText)
        }

        try {
            startActivity(smsIntent)
            return
        } catch (e: ActivityNotFoundException) {
            // Try the share sheet below.
        } catch (e: Exception) {
            // Try the share sheet below.
        }

        val shareText = "To: $cleanNumber\n\n$smsText"

        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }

            startActivity(
                Intent.createChooser(
                    shareIntent,
                    "Prepare emergency message"
                )
            )
            return
        } catch (e: Exception) {
            // Copy message as a final fallback.
        }

        try {
            val clipboard = getSystemService(
                Context.CLIPBOARD_SERVICE
            ) as ClipboardManager

            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    "Emergency message",
                    shareText
                )
            )

            Toast.makeText(
                this,
                "Messaging app unavailable. Message copied to clipboard.",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to prepare SMS on this device.",
                Toast.LENGTH_LONG
            ).show()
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
