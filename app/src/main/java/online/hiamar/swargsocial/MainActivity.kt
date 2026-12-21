package online.hiamar.swargsocial

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch
import org.json.JSONObject
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var splashOverlay: LinearLayout
    private lateinit var offlineOverlay: LinearLayout

    @Volatile private var pullRefreshAllowed: Boolean = true
    private var lastBackPressMs: Long = 0L
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileUploadCallback
        fileUploadCallback = null
        if (cb == null) return@registerForActivityResult

        val data = result.data
        val uris: Array<Uri>? = when {
            result.resultCode != RESULT_OK || data == null -> null
            data.clipData != null -> {
                val count = data.clipData!!.itemCount
                Array(count) { i -> data.clipData!!.getItemAt(i).uri }
            }
            data.data != null -> arrayOf(data.data!!)
            else -> null
        }
        cb.onReceiveValue(uris)
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        pendingWebPermissionRequest?.let { req ->
            req.grant(req.resources)
            pendingWebPermissionRequest = null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val rootContainer = findViewById<FrameLayout>(R.id.rootContainer)
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        splashOverlay = findViewById(R.id.splashOverlay)
        offlineOverlay = findViewById(R.id.offlineOverlay)

        findViewById<Button>(R.id.btnRetry).setOnClickListener {
            offlineOverlay.visibility = View.GONE
            webView.reload()
        }

        swipeRefresh.setColorSchemeResources(R.color.swarg_primary)
        swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.swarg_surface)
        swipeRefresh.setOnRefreshListener {
            webView.evaluateJavascript(
                "(function(){ if (typeof window.swargSoftRefresh === 'function') { window.swargSoftRefresh(); return 'soft'; } return 'hard'; })()"
            ) { res ->
                if (res != null && res.contains("soft")) {
                    webView.postDelayed({ swipeRefresh.isRefreshing = false }, 700)
                } else {
                    webView.reload()
                }
            }
        }
        swipeRefresh.setOnChildScrollUpCallback { _, _ ->
            !pullRefreshAllowed || webView.scrollY > 0
        }

        setupWebView()
        requestEssentialPermissions()
        initFirebaseTokenIfConfigured()
        setupBackNavigation()

        webView.loadUrl(BuildConfig.APP_URL)
        AppUpdater.checkForUpdates(this, manual = false)
        handleCallIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCallIntent(intent)
    }

    private fun handleCallIntent(intent: Intent?) {
        if (intent?.getStringExtra("action") == "answer_call") {
            CallRingtoneService.stopRinging(this)
            val callId = intent.getStringExtra(CallRingtoneService.EXTRA_CALL_ID) ?: ""
            webView.postDelayed({
                webView.evaluateJavascript(
                    "if (typeof window.onNativeCallAnswer === 'function') window.onNativeCallAnswer('$callId');",
                    null
                )
            }, 600)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            allowContentAccess = true
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            val cleanUa = userAgentString.replace("; wv)", ")").replace("Version/4.0 ", "")
            userAgentString = "$cleanUa SwargSocialAndroid/${BuildConfig.VERSION_NAME}"
        }

        webView.addJavascriptInterface(SwargNativeBridge(), "SwargNative")

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val req = DownloadManager.Request(Uri.parse(url))
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                req.setMimeType(mimeType)
                req.addRequestHeader("User-Agent", userAgent)
                req.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url))
                req.setTitle(fileName)
                req.setDescription("Downloading from Swarg Social")
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(req)
                Toast.makeText(this, "Downloading $fileName...", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val host = (uri.host ?: "").lowercase()
                if (host == "hiamar.online" || host.endsWith(".hiamar.online") ||
                    host == "swarg.space" || host.endsWith(".swarg.space") ||
                    host.endsWith(".cloudinary.com") ||
                    host.endsWith(".firebaseapp.com") ||
                    host == "accounts.google.com" ||
                    host.endsWith(".googleapis.com") ||
                    host == "google.com" || host.endsWith(".google.com")
                ) {
                    return false
                }
                startActivity(Intent(Intent.ACTION_VIEW, uri))
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                swipeRefresh.isRefreshing = false
                splashOverlay.visibility = View.GONE
                pushFcmTokenToWeb()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    splashOverlay.visibility = View.GONE
                    offlineOverlay.visibility = View.VISIBLE
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val needed = mutableListOf<String>()
                    if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE) &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                    ) {
                        needed.add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE) &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                    ) {
                        needed.add(Manifest.permission.CAMERA)
                    }

                    if (needed.isEmpty()) {
                        request.grant(request.resources)
                    } else {
                        pendingWebPermissionRequest = request
                        runtimePermissionsLauncher.launch(needed.toTypedArray())
                    }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                fileUploadCallback?.onReceiveValue(null)
                fileUploadCallback = filePathCallback
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    val acceptTypes = fileChooserParams?.acceptTypes?.filter { it.isNotBlank() }
                    if (!acceptTypes.isNullOrEmpty()) {
                        putExtra(Intent.EXTRA_MIME_TYPES, acceptTypes.toTypedArray())
                    }
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                }
                return try {
                    fileChooserLauncher.launch(Intent.createChooser(intent, "Select file"))
                    true
                } catch (_: Exception) {
                    fileUploadCallback = null
                    false
                }
            }
        }
    }

    private fun requestEssentialPermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            runtimePermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    private fun initFirebaseTokenIfConfigured() {
        try {
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        getSharedPreferences("swarg_prefs", Context.MODE_PRIVATE)
                            .edit()
                            .putString("fcm_token", token)
                            .apply()
                        pushFcmTokenToWeb()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun pushFcmTokenToWeb() {
        val token = getSharedPreferences("swarg_prefs", Context.MODE_PRIVATE)
            .getString("fcm_token", "") ?: ""
        if (token.isNotBlank()) {
            webView.evaluateJavascript(
                "if (typeof window.onSwargFcmToken === 'function') window.onSwargFcmToken('$token');",
                null
            )
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(function(){ return (typeof window.swargHandleBack === 'function') ? window.swargHandleBack() : 'home'; })()"
                ) { res ->
                    val cleaned = res?.trim()?.trim('"') ?: "home"
                    if (cleaned == "handled") {
                        return@evaluateJavascript
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressMs < 2000L) {
                        finish()
                    } else {
                        lastBackPressMs = now
                        Toast.makeText(this@MainActivity, "Press back again to exit", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    inner class SwargNativeBridge {
        @JavascriptInterface
        fun getAppVersion(): String = BuildConfig.VERSION_NAME

        @JavascriptInterface
        fun getFcmToken(): String =
            getSharedPreferences("swarg_prefs", Context.MODE_PRIVATE).getString("fcm_token", "") ?: ""

        @JavascriptInterface
        fun startNativeRing(callerName: String, callType: String) {
            CallRingtoneService.startRinging(applicationContext, callerName, callType, "")
        }

        @JavascriptInterface
        fun stopNativeRing() {
            CallRingtoneService.stopRinging(applicationContext)
        }

        @JavascriptInterface
        fun checkForUpdates() {
            runOnUiThread { AppUpdater.checkForUpdates(this@MainActivity, manual = true) }
        }

        @JavascriptInterface
        fun setPullRefreshEnabled(enabled: Boolean) {
            pullRefreshAllowed = enabled
            runOnUiThread { swipeRefresh.isEnabled = enabled }
        }

        @JavascriptInterface
        fun signInWithGoogle() {
            runOnUiThread { launchNativeGoogleSignIn() }
        }
    }

    private fun launchNativeGoogleSignIn() {
        val webClientId = "435874105859-jv5hk1phl0s0d6qgoi78v4aviq1u58e6.apps.googleusercontent.com"
        val credentialManager = CredentialManager.create(this)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        lifecycleScope.launch {
            try {
                val result = credentialManager.getCredential(
                    request = request,
                    context = this@MainActivity
                )
                val cred = result.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    val token = googleCred.idToken
                    webView.evaluateJavascript(
                        "window.onNativeGoogleToken && window.onNativeGoogleToken(${JSONObject.quote(token)});",
                        null
                    )
                } else {
                    webView.evaluateJavascript(
                        "window.onNativeGoogleError && window.onNativeGoogleError('Unexpected Google credential type');",
                        null
                    )
                }
            } catch (e: GetCredentialCancellationException) {
                webView.evaluateJavascript(
                    "window.onNativeGoogleError && window.onNativeGoogleError('cancelled');",
                    null
                )
            } catch (e: GetCredentialException) {
                val msg = e.message ?: "Google Sign-In failed"
                webView.evaluateJavascript(
                    "window.onNativeGoogleError && window.onNativeGoogleError(${JSONObject.quote(msg)});",
                    null
                )
            } catch (e: Exception) {
                val msg = e.message ?: "Google Sign-In error"
                webView.evaluateJavascript(
                    "window.onNativeGoogleError && window.onNativeGoogleError(${JSONObject.quote(msg)});",
                    null
                )
            }
        }
    }
}
