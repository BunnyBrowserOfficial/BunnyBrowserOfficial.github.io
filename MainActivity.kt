package com.bunnybrowser.app

import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = buildLayout()
        setContentView(root)
        loadHome()
    }

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        addressBar = buildAddressBar()
        webView = buildWebView()
        root.addView(addressBar)
        root.addView(webView)
        return root
    }

    private fun buildAddressBar(): EditText {
        val bar = EditText(this)
        bar.hint = "Search or enter address"
        bar.imeOptions = EditorInfo.IME_ACTION_GO
        bar.setOnEditorActionListener { _, actionId, event ->
            val pressedGo = actionId == EditorInfo.IME_ACTION_GO
            val pressedEnter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER
            if (pressedGo || pressedEnter) navigateFromBar()
            true
        }
        return bar
    }

    private fun buildWebView(): WebView {
        val view = WebView(this)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.webViewClient = buildClient()
        return view
    }

    private fun buildClient(): WebViewClient {
        return object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val host = request.url.host ?: return null
                if (BunnyCore.isBlocked(host)) return emptyResponse()
                return null
            }

            override fun onPageFinished(view: WebView, url: String) {
                addressBar.setText(url)
            }
        }
    }

    private fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", null)
    }

    private fun navigateFromBar() {
        val typed = addressBar.text.toString()
        val target = BunnyCore.normalizeUrl(typed)
        webView.loadUrl(target)
    }

    private fun loadHome() {
        webView.loadUrl("https://www.google.com")
    }
}
