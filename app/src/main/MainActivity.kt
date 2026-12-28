package com.example.mybrowser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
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

    private lateinit var webView: WebView
    private lateinit var urlEditText: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var downloadBtn: ImageButton
    private var isDesktopMode = false
    private var isEngineReady = false
    private val detectedMediaUrls = mutableSetOf<String>()

    private val adHosts = setOf(
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
        "ads.yahoo.com", "taboola.com", "outbrain.com", "criteo.com",
        "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
        "adroll.com", "scorecardresearch.com", "zedo.com", "popads.net",
        "propellerads.com", "exoclick.com", "juicyads.com", "trafficjunky.net"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createBrowserLayout())

        Thread {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                isEngineReady = true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }.start()

        setupWebView()
        setupBackNavigation()

        loadUrlOrSearch("https://www.google.com")
    }

    private fun createBrowserLayout(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(0xFF1E1E1E.toInt())
        }

        urlEditText = EditText(this).apply {
            hint = "검색어 또는 URL 입력"
            setHintTextColor(0xFF888888.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                ) {
                    loadUrlOrSearch(text.toString())
                    true
                } else false
            }
        }

        downloadBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.stat_sys_download)
            setBackgroundColor(0x00000000)
            setColorFilter(0xFF4CAF50.toInt())
            setPadding(20, 12, 20, 12)
            setOnClickListener { showDownloadOptions() }
        }

        topBar.addView(urlEditText)
        topBar.addView(downloadBtn)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 8)
            max = 100
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(0xFF1E1E1E.toInt())
            setPadding(8, 8, 8, 8)
        }

        fun createNavBtn(label: String, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                setTextColor(0xFFFFFFFF.toInt())
                setBackgroundColor(0x00000000)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onClick() }
            }
        }

        bottomBar.addView(createNavBtn("◀") { if (webView.canGoBack()) webView.goBack() })
        bottomBar.addView(createNavBtn("▶") { if (webView.canGoForward()) webView.goForward() })
        bottomBar.addView(createNavBtn("새로고침") { webView.reload() })
        bottomBar.addView(createNavBtn("홈") { loadUrlOrSearch("https://www.google.com") })
        bottomBar.addView(createNavBtn("PC모드") { toggleDesktopMode() })

        root.addView(topBar)
        root.addView(progressBar)
        root.addView(webView)
        root.addView(bottomBar)
        return root
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, true)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress == 100) View.GONE else View.VISIBLE
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                url?.let {
                    urlEditText.setText(it)
                    detectedMediaUrls.clear()
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)
                val host = request.url?.host?.lowercase() ?: ""

                if (adHosts.any { host == it || host.endsWith(".$it") }) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }

                val lowerUrl = url.lowercase()
                if (lowerUrl.contains(".mp4") || lowerUrl.contains(".m3u8")) {
                    detectedMediaUrls.add(url)
                }

                return super.shouldInterceptRequest(view, request)
            }
        }
    }

    private fun loadUrlOrSearch(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val targetUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
        webView.loadUrl(targetUrl)
    }

    private fun toggleDesktopMode() {
        isDesktopMode = !isDesktopMode
        webView.settings.userAgentString = if (isDesktopMode) {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        } else {
            null
        }
        webView.reload()
        Toast.makeText(this, if (isDesktopMode) "PC 모드 켜짐" else "모바일 모드 켜짐", Toast.LENGTH_SHORT).show()
    }

    private fun showDownloadOptions() {
        val currentUrl = webView.url ?: return
        val options = mutableListOf<String>()
        options.add("1. [yt-dlp 엔진] 현재 페이지 영상 최고화질 다운로드 (유튜브/SNS 등)")
        options.add("2. [yt-dlp 엔진] 오디오(MP3)만 추출 다운로드")

        val sniffedList = detectedMediaUrls.toList()
        sniffedList.forEachIndexed { index, mediaUrl ->
            options.add("3-${index + 1}. [직접 감지된 영상] ${mediaUrl.take(45)}...")
        }

        AlertDialog.Builder(this)
            .setTitle("영상 다운로드 선택")
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> downloadWithYtDlp(currentUrl, audioOnly = false)
                    1 -> downloadWithYtDlp(currentUrl, audioOnly = true)
                    else -> {
                        val mediaIndex = which - 2
                        if (mediaIndex in sniffedList.indices) {
                            downloadDirectFile(sniffedList[mediaIndex])
                        }
                    }
                }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun downloadWithYtDlp(pageUrl: String, audioOnly: Boolean) {
        if (!isEngineReady) {
            Toast.makeText(this, "다운로드 엔진 초기화 중입니다. 5초 후 다시 눌러주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "영상 분석 및 다운로드 시작...", Toast.LENGTH_LONG).show()
        Thread {
            try {
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val request = YoutubeDLRequest(pageUrl)
                request.addOption("-o", "${downloadDir.absolutePath}/%(title)s.%(ext)s")

                if (audioOnly) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                } else {
                    request.addOption("-f", "bestvideo+bestaudio/best")
                    request.addOption("--merge-output-format", "mp4")
                }

                YoutubeDL.getInstance().execute(request) { progress, _, _ ->
                    runOnUiThread {
                        progressBar.visibility = View.VISIBLE
                        progressBar.progress = progress.toInt()
                    }
                }

                runOnUiThread {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this, "다운로드 완료! (내 파일 -> Download 폴더 확인)", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    progressBar.visibility = View.GONE
                    Toast.makeText(this, "다운로드 실패: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun downloadDirectFile(fileUrl: String) {
        try {
            val request = DownloadManager.Request(Uri.parse(fileUrl)).apply {
                setTitle("웹 영상 다운로드")
                setDescription("브라우저에서 감지된 영상 저장 중...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "video_${System.currentTimeMillis()}.mp4")
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "일반 영상 다운로드 시작!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "직접 다운로드 오류: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }
}
