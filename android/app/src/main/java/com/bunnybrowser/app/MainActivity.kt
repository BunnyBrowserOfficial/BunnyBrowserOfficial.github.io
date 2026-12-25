package com.bunnybrowser.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText
    private var uploadCallback: ValueCallback<Array<Uri>>? = null

    private val filePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val result = if (uri != null) arrayOf(uri) else null
        uploadCallback?.onReceiveValue(result)
        uploadCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = buildLayout()
        setContentView(root)
        loadHome()
    }

    private fun prefs() = BunnyPrefs.get(this)

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        if (prefs().getBoolean(BunnyPrefs.KEY_DARK_MODE, false)) {
            root.setBackgroundColor(Color.parseColor("#121212"))
        }
        addressBar = buildAddressBar()
        webView = buildWebView()
        root.addView(addressBar)
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(buildBottomToolbar())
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
        view.webChromeClient = buildChromeClient()
        return view
    }

    private fun buildChromeClient(): WebChromeClient {
        return object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                uploadCallback = callback
                filePicker.launch("*/*")
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                request.grant(request.resources)
            }
        }
    }

    private fun buildClient(): WebViewClient {
        return object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val host = request.url.host ?: return null
                val adBlockOn = prefs().getBoolean(BunnyPrefs.KEY_AD_BLOCK, true)
                if (adBlockOn && BunnyCore.isBlocked(host)) return emptyResponse()
                return null
            }

            override fun onPageFinished(view: WebView, url: String) {
                addressBar.setText(url)
                val script = ExtensionStore.combinedEnabledScript(this@MainActivity)
                if (script.isNotBlank()) view.evaluateJavascript(script, null)
            }
        }
    }

    private fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", null)
    }

    private fun buildBottomToolbar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER

        val back = buildToolbarButton("<") { if (webView.canGoBack()) webView.goBack() }
        val forward = buildToolbarButton(">") { if (webView.canGoForward()) webView.goForward() }
        val reload = buildToolbarButton("R") { webView.reload() }
        val menu = buildToolbarButton(":::") { showMenu(it) }

        bar.addView(back)
        bar.addView(forward)
        bar.addView(reload)
        bar.addView(menu)
        return bar
    }

    private fun buildToolbarButton(label: String, action: (android.view.View) -> Unit): Button {
        val button = Button(this)
        button.text = label
        button.setOnClickListener { action(it) }
        return button
    }

    private fun showMenu(anchor: android.view.View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add("Settings")
        popup.menu.add("Extensions")
        popup.setOnMenuItemClickListener { item ->
            when (item.title) {
                "Settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                "Extensions" -> startActivity(Intent(this, ExtensionsActivity::class.java))
            }
            true
        }
        popup.show()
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
