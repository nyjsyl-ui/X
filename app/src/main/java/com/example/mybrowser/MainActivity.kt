package com.example.mybrowser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webContainer: FrameLayout
    private lateinit var urlEditText: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tabCountBtn: TextView
    private lateinit var downloadBtn: ImageButton
    private lateinit var menuBtn: ImageButton
    private lateinit var topBar: LinearLayout
    private lateinit var pillBox: LinearLayout
    private lateinit var rootLayout: LinearLayout

    private val defaultHome = "https://" + "www.google.com"
    private val searchPrefix = "https://" + "www.google.com/search?q="

    private data class BrowserTab(
        val webView: WebView,
        var title: String = "New Tab",
        var isIncognito: Boolean = false,
        val detectedMedia: MutableSet<String> = mutableSetOf()
    )

    private val tabs = mutableListOf<BrowserTab>()
    private var currentTabIndex = -1

    private var isAdBlockEnabled = true
    private var isDesktopMode = false
    private var isDarkMode = true
    private var isEngineReady = false

    private val bookmarks = mutableListOf(
        "Google" to ("https://" + "www.google.com"),
        "YouTube" to ("https://" + "m.youtube.com"),
        "NAVER" to ("https://" + "m.naver.com")
    )

    private val adHosts = setOf(
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
        "ads.yahoo.com", "taboola.com", "outbrain.com", "criteo.com",
        "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
        "adroll.com", "scorecardresearch.com", "zedo.com", "popads.net",
        "propellerads.com", "exoclick.com", "juicyads.com", "trafficjunky.net",
        "ad.doubleclick.net", "stats.g.doubleclick.net", "analytics.google.com"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildChromeLayout())

        Thread {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                isEngineReady = true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()

        setupBackHandler()
        createNewTab(defaultHome, incognito = false)
        applyTheme()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildChromeLayout(): View {
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(6), dp(8))
        }

        val homeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_compass)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener { currentWebView()?.loadUrl(defaultHome) }
        }

        pillBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(2), dp(8), dp(2))
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(6)
            }
        }

        urlEditText = EditText(this).apply {
            hint = "Search or type web address"
            textSize = 14f
            setSingleLine(true)
            background = null
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnFocusChangeListener { _, hasFocus -> if (hasFocus) selectAll() }
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    loadInput(text.toString())
                    clearFocus()
                    hideKeyboard()
                    true
                } else false
            }
        }

        val clearBtn = TextView(this).apply {
            text = "X"
            textSize = 13f
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setTextColor(Color.GRAY)
            setOnClickListener {
                urlEditText.setText("")
                urlEditText.requestFocus()
            }
        }

        pillBox.addView(urlEditText)
        pillBox.addView(clearBtn)

        downloadBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.stat_sys_download)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { openSealStyleDownloader() }
        }

        tabCountBtn = TextView(this).apply {
            text = "1"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
            setOnClickListener { showTabSwitcherDialog() }
        }

        menuBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_more)
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener { showChromeMenu() }
        }

        topBar.addView(homeBtn)
        topBar.addView(pillBox)
        topBar.addView(downloadBtn)
        topBar.addView(tabCountBtn)
        topBar.addView(menuBtn)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3))
            max = 100
            progressTintList = ColorStateList.valueOf(Color.parseColor("#4285F4"))
        }

        webContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        rootLayout.addView(topBar)
        rootLayout.addView(progressBar)
        rootLayout.addView(webContainer)

        return rootLayout
    }

    private fun applyTheme() {
        val bgColor = if (isDarkMode) Color.parseColor("#202124") else Color.parseColor("#FFFFFF")
        val pillColor = if (isDarkMode) Color.parseColor("#303134") else Color.parseColor("#F1F3F4")
        val textColor = if (isDarkMode) Color.parseColor("#E8EAED") else Color.parseColor("#202124")
        val hintColor = if (isDarkMode) Color.parseColor("#9AA0A6") else Color.parseColor("#5F6368")

        topBar.setBackgroundColor(bgColor)
        urlEditText.setTextColor(textColor)
        urlEditText.setHintTextColor(hintColor)
        downloadBtn.setColorFilter(Color.parseColor("#34A853"))
        menuBtn.setColorFilter(textColor)

        val pillShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(pillColor)
        }
        pillBox.background = pillShape

        val tabBorder = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(6).toFloat()
            setStroke(dp(2), textColor)
            setColor(Color.TRANSPARENT)
        }
        tabCountBtn.background = tabBorder
        tabCountBtn.setTextColor(textColor)

        tabs.forEach { applyWebViewDarkMode(it.webView) }
    }

    private fun applyWebViewDarkMode(wv: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, isDarkMode)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createNewTab(url: String, incognito: Boolean) {
        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !incognito
            databaseEnabled = !incognito
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            if (incognito) cacheMode = WebSettings.LOAD_NO_CACHE
            if (isDesktopMode) {
                userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            }
        }

        applyWebViewDarkMode(wv)

        val tab = BrowserTab(webView = wv, isIncognito = incognito)

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (currentWebView() == view) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress == 100) View.GONE else View.VISIBLE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                if (currentWebView() == view && pageUrl != null && !urlEditText.hasFocus()) {
                    urlEditText.setText(pageUrl)
                }
                tab.detectedMedia.clear()
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)
                val host = request.url?.host?.lowercase() ?: ""

                if (isAdBlockEnabled && adHosts.any { host == it || host.endsWith(".$it") }) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }

                val lower = reqUrl.lowercase()
                if (lower.contains(".mp4") || lower.contains(".m3u8")) {
                    tab.detectedMedia.add(reqUrl)
                }

                return super.shouldInterceptRequest(view, request)
            }
        }

        wv.setDownloadListener { downloadUrl, userAgent, contentDisposition, mimeType, _ ->
            startAndroidDownload(downloadUrl, URLUtil.guessFileName(downloadUrl, contentDisposition, mimeType), userAgent)
        }

        tabs.add(tab)
        switchToTab(tabs.size - 1)
        wv.loadUrl(url)
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        currentTabIndex = index
        webContainer.removeAllViews()
        val activeTab = tabs[index]
        webContainer.addView(activeTab.webView)
        urlEditText.setText(activeTab.webView.url ?: "")
        tabCountBtn.text = tabs.size.toString()

        if (activeTab.isIncognito) {
            topBar.setBackgroundColor(Color.parseColor("#171717"))
        } else {
            applyTheme()
        }
    }

    private fun currentTab(): BrowserTab? = tabs.getOrNull(currentTabIndex)
    private fun currentWebView(): WebView? = currentTab()?.webView

    private fun loadInput(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> searchPrefix + Uri.encode(trimmed)
        }
        currentWebView()?.loadUrl(target)
    }

    private fun showChromeMenu() {
        val items = arrayOf(
            "Forward",
            "Reload",
            "New tab",
            "New Incognito tab",
            "Add to Bookmarks",
            "Bookmarks",
            if (isDesktopMode) "[ON] Desktop site" else "Desktop site",
            "Download folder info",
            "Settings (AdBlock, Theme, Engine)"
        )

        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> if (currentWebView()?.canGoForward() == true) currentWebView()?.goForward()
                    1 -> currentWebView()?.reload()
                    2 -> createNewTab(defaultHome, incognito = false)
                    3 -> createNewTab(defaultHome, incognito = true)
                    4 -> {
                        val title = currentTab()?.title ?: "Bookmark"
                        val url = currentWebView()?.url ?: return@setItems
                        bookmarks.add(title to url)
                        Toast.makeText(this, "Saved to Bookmarks", Toast.LENGTH_SHORT).show()
                    }
                    5 -> showBookmarksDialog()
                    6 -> toggleDesktopMode()
                    7 -> Toast.makeText(this, "Saved in device Download folder", Toast.LENGTH_LONG).show()
                    8 -> showSettingsDialog()
                }
            }
            .show()
    }

    private fun showSettingsDialog() {
        val settingsItems = arrayOf(
            "AdBlock: ${if (isAdBlockEnabled) "ON" else "OFF"}",
            "Dark Theme: ${if (isDarkMode) "ON" else "OFF"}",
            "Update yt-dlp Engine",
            "Clear Browsing Data (Cache & Cookies)"
        )

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setItems(settingsItems) { _, which ->
                when (which) {
                    0 -> {
                        isAdBlockEnabled = !isAdBlockEnabled
                        currentWebView()?.reload()
                        Toast.makeText(this, if (isAdBlockEnabled) "AdBlock ON" else "AdBlock OFF", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        isDarkMode = !isDarkMode
                        applyTheme()
                        currentWebView()?.reload()
                    }
                    2 -> updateYtDlpEngine()
                    3 -> {
                        WebStorage.getInstance().deleteAllData()
                        CookieManager.getInstance().removeAllCookies(null)
                        currentWebView()?.clearCache(true)
                        currentWebView()?.clearHistory()
                        Toast.makeText(this, "Browsing data cleared", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showBookmarksDialog() {
        val titles = bookmarks.map { "${it.first}
${it.second}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Bookmarks")
            .setItems(titles) { _, which ->
                currentWebView()?.loadUrl(bookmarks[which].second)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showTabSwitcherDialog() {
        val tabTitles = tabs.mapIndexed { idx, t ->
            val prefix = if (t.isIncognito) "[Incognito] " else ""
            val active = if (idx == currentTabIndex) "* " else ""
            "$active$prefix${t.title}"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Tabs (${tabs.size})")
            .setItems(tabTitles) { _, which ->
                switchToTab(which)
            }
            .setPositiveButton("+ New Tab") { _, _ ->
                createNewTab(defaultHome, incognito = false)
            }
            .setNeutralButton("Close Current Tab") { _, _ ->
                if (tabs.size > 1) {
                    val toRemove = tabs.removeAt(currentTabIndex)
                    toRemove.webView.destroy()
                    switchToTab((currentTabIndex - 1).coerceAtLeast(0))
                } else {
                    Toast.makeText(this, "Cannot close the last tab", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun toggleDesktopMode() {
        isDesktopMode = !isDesktopMode
        tabs.forEach { tab ->
            tab.webView.settings.userAgentString = if (isDesktopMode) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            } else null
        }
        currentWebView()?.reload()
        Toast.makeText(this, if (isDesktopMode) "Desktop Mode ON" else "Mobile Mode ON", Toast.LENGTH_SHORT).show()
    }

    private fun updateYtDlpEngine() {
        if (!isEngineReady) {
            Toast.makeText(this, "Engine initializing, try again in 3 seconds", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Checking yt-dlp updates...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel._STABLE)
                runOnUiThread {
                    Toast.makeText(this, "Update status: $status", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun openSealStyleDownloader() {
        val pageUrl = currentWebView()?.url
        if (pageUrl.isNullOrBlank()) return

        if (!isEngineReady) {
            Toast.makeText(this, "Engine initializing, try again in 3 seconds", Toast.LENGTH_SHORT).show()
            return
        }

        val loadingDialog = AlertDialog.Builder(this)
            .setTitle("Analyzing Video...")
            .setMessage("Extracting title and video quality via yt-dlp...")
            .setCancelable(false)
            .create()
        loadingDialog.show()

        Thread {
            try {
                val info = YoutubeDL.getInstance().getInfo(pageUrl)
                val videoTitle = info.title ?: "Downloaded_Video"

                runOnUiThread {
                    loadingDialog.dismiss()
                    showQualityChoiceDialog(pageUrl, videoTitle)
                }
            } catch (e: Exception) {
                val sniffed = currentTab()?.detectedMedia?.toList() ?: emptyList()
                runOnUiThread {
                    loadingDialog.dismiss()
                    if (sniffed.isNotEmpty()) {
                        showSniffedMediaDialog(sniffed)
                    } else {
                        Toast.makeText(this, "No downloadable video found on this page", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    private fun showQualityChoiceDialog(pageUrl: String, title: String) {
        val choices = arrayOf(
            "Best Quality Video (Auto Merge MP4)",
            "1080p Full HD Video (MP4)",
            "720p HD Video (MP4)",
            "480p SD Video (MP4)",
            "Audio Only (MP3)"
        )

        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> executeYtDlpDownload(pageUrl, title, "bestvideo+bestaudio/best", audioOnly = false)
                    1 -> executeYtDlpDownload(pageUrl, title, "bestvideo[height<=1080]+bestaudio/best[height<=1080]", audioOnly = false)
                    2 -> executeYtDlpDownload(pageUrl, title, "bestvideo[height<=720]+bestaudio/best[height<=720]", audioOnly = false)
                    3 -> executeYtDlpDownload(pageUrl, title, "bestvideo[height<=480]+bestaudio/best[height<=480]", audioOnly = false)
                    4 -> executeYtDlpDownload(pageUrl, title, "bestaudio/best", audioOnly = true)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSniffedMediaDialog(mediaUrls: List<String>) {
        val labels = mediaUrls.mapIndexed { i, u ->
            val type = if (u.contains(".m3u8", ignoreCase = true)) "Stream (M3U8)" else "Direct Video (MP4)"
            "Video ${i + 1} [$type]"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Detected Media (${mediaUrls.size})")
            .setItems(labels) { _, which ->
                val selectedUrl = mediaUrls[which]
                if (selectedUrl.contains(".m3u8", ignoreCase = true)) {
                    executeYtDlpDownload(selectedUrl, "WebVideo_${System.currentTimeMillis()}", "best", audioOnly = false)
                } else {
                    startAndroidDownload(selectedUrl, "WebVideo_${System.currentTimeMillis()}.mp4", null)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun executeYtDlpDownload(url: String, title: String, formatSelector: String, audioOnly: Boolean) {
        val safeTitle = title.replace(Regex("[\\/:*?"<>|]"), "_").take(60)
        Toast.makeText(this, "Downloading: $safeTitle", Toast.LENGTH_SHORT).show()

        Thread {
            try {
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val request = YoutubeDLRequest(url)
                request.addOption("-o", "${downloadDir.absolutePath}/$safeTitle.%(ext)s")

                if (audioOnly) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                } else {
                    request.addOption("-f", formatSelector)
                    request.addOption("--merge-output-format", "mp4")
                }

                YoutubeDL.getInstance().execute(request) { progress, _, _ ->
                    runOnUiThread {
                        progressBar.visibility = View.VISIBLE
                        progressBar.progress = progress.toInt().coerceIn(0, 100)
                    }
                }

                runOnUiThread {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this, "Download Complete! (Check Download folder)", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this, "Download Error: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun startAndroidDownload(url: String, fileName: String, userAgent: String?) {
        try {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                if (userAgent != null) addRequestHeader("User-Agent", userAgent)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlEditText.windowToken, 0)
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = currentWebView()
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else if (tabs.size > 1) {
                    val toRemove = tabs.removeAt(currentTabIndex)
                    toRemove.webView.destroy()
                    switchToTab((currentTabIndex - 1).coerceAtLeast(0))
                } else {
                    finish()
                }
            }
        })
    }
                                            }
