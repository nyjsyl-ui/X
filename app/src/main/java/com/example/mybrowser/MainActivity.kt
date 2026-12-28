package com.example.mybrowser

import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        val mainLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val urlInput = EditText(this).apply {
            hint = "주소 또는 검색어 입력"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
        }

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    urlInput.setText(url)
                }
            }
            loadUrl("https://naver.com")
        }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                var query = urlInput.text.toString().trim()
                if (!query.startsWith("http")) {
                    query = if (query.contains(".")) "https://$query"
                            else "https://google.com"
                }
                webView.loadUrl(query)
                true
            } else false
        }

        val downloadBtn = Button(this).apply {
            text = "영상 추출"
            setOnClickListener {
                Toast.makeText(this@MainActivity, "현재 주소: ${webView.url}", Toast.LENGTH_SHORT).show()
            }
        }

        mainLayout.addView(urlInput, LinearLayout.LayoutParams(-1, -2))
        mainLayout.addView(webView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(mainLayout)
        root.addView(downloadBtn, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, 40, 40)
        })
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }
}
