package com.bunnybrowser.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

object PinnedSites {
    private const val KEY = "pinned_sites"

    fun list(context: android.content.Context): List<Pair<String, String>> {
        val raw = BunnyPrefs.get(context).getString(KEY, "") ?: ""
        if (raw.isBlank()) return defaultSites()
        return raw.split(";;").mapNotNull {
            val parts = it.split("||")
            if (parts.size == 2) parts[0] to parts[1] else null
        }
    }

    fun add(context: android.content.Context, name: String, url: String) {
        val current = list(context).toMutableList()
        current.add(name to url)
        save(context, current)
    }

    fun remove(context: android.content.Context, url: String) {
        val current = list(context).filter { it.second != url }
        save(context, current)
    }

    private fun save(context: android.content.Context, sites: List<Pair<String, String>>) {
        val raw = sites.joinToString(";;") { "${it.first}||${it.second}" }
        BunnyPrefs.get(context).edit().putString(KEY, raw).apply()
    }

    private fun defaultSites(): List<Pair<String, String>> {
        return listOf(
            "Google" to "https://www.google.com",
            "Wikipedia" to "https://www.wikipedia.org",
            "YouTube" to "https://www.youtube.com"
        )
    }
}

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var addressBar: EditText
    private lateinit var contentFrame: FrameLayout
    private lateinit var homeView: LinearLayout
    private var uploadCallback: ValueCallback<Array<Uri>>? = null
    private var incognitoMode = false

    private val filePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val result = if (uri != null) arrayOf(uri) else null
        uploadCallback?.onReceiveValue(result)
        uploadCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        showHome()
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
        homeView = buildHomeScreen()

        contentFrame = FrameLayout(this)
        contentFrame.addView(webView)
        contentFrame.addView(homeView)

        root.addView(addressBar)
        root.addView(contentFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(buildBottomToolbar())
        return root
    }

    private fun buildHomeScreen(): LinearLayout {
        val home = LinearLayout(this)
        home.orientation = LinearLayout.VERTICAL
        home.setPadding(40, 60, 40, 40)

        val title = TextView(this)
        title.text = "Bunny Browser"
        title.textSize = 26f
        home.addView(title)

        val incognitoRow = LinearLayout(this)
        incognitoRow.orientation = LinearLayout.HORIZONTAL
        val incognitoButton = Button(this)
        incognitoButton.text = if (incognitoMode) "Incognito: ON" else "Incognito: OFF"
        incognitoButton.setOnClickListener {
            incognitoMode = !incognitoMode
            incognitoButton.text = if (incognitoMode) "Incognito: ON" else "Incognito: OFF"
            if (incognitoMode) {
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
            }
        }
        incognitoRow.addView(incognitoButton)
        home.addView(incognitoRow)

        val grid = GridLayout(this)
        grid.columnCount = 3
        for ((name, url) in PinnedSites.list(this)) {
            grid.addView(buildShortcut(name, url))
        }
        home.addView(grid)

        val addRow = LinearLayout(this)
        addRow.orientation = LinearLayout.HORIZONTAL
        val nameField = EditText(this)
        nameField.hint = "Name"
        val urlField = EditText(this)
        urlField.hint = "URL"
        val addButton = Button(this)
        addButton.text = "Pin"
        addButton.setOnClickListener {
            val name = nameField.text.toString()
            val url = BunnyCore.normalizeUrl(urlField.text.toString())
            if (name.isNotBlank()) {
                PinnedSites.add(this, name, url)
                refreshHomeShortcuts(grid)
                nameField.setText("")
                urlField.setText("")
            }
        }
        addRow.addView(nameField)
        addRow.addView(urlField)
        addRow.addView(addButton)
        home.addView(addRow)

        return home
    }

    private fun refreshHomeShortcuts(grid: GridLayout) {
        grid.removeAllViews()
        for ((name, url) in PinnedSites.list(this)) {
            grid.addView(buildShortcut(name, url))
        }
    }

    private fun buildShortcut(name: String, url: String): TextView {
        val shortcut = TextView(this)
        shortcut.text = name
        shortcut.setPadding(24, 24, 24, 24)
        shortcut.setOnClickListener { openUrl(url) }
        shortcut.setOnLongClickListener {
            PinnedSites.remove(this, url)
            true
        }
        return shortcut
    }

    private fun showHome() {
        homeView.visibility = View.VISIBLE
        webView.visibility = View.GONE
        addressBar.setText("")
    }

    private fun showWeb() {
        homeView.visibility = View.GONE
        webView.visibility = View.VISIBLE
    }

    private fun openUrl(url: String) {
        showWeb()
        webView.loadUrl(url)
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

        val home = buildToolbarButton("Home") { showHome() }
        val back = buildToolbarButton("<") { if (webView.canGoBack()) webView.goBack() }
        val forward = buildToolbarButton(">") { if (webView.canGoForward()) webView.goForward() }
        val reload = buildToolbarButton("R") { webView.reload() }
        val menu = buildToolbarButton(":::") { showMenu(it) }

        bar.addView(home)
        bar.addView(back)
        bar.addView(forward)
        bar.addView(reload)
        bar.addView(menu)
        return bar
    }

    private fun buildToolbarButton(label: String, action: (View) -> Unit): Button {
        val button = Button(this)
        button.text = label
        button.setOnClickListener { action(it) }
        return button
    }

    private fun showMenu(anchor: View) {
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
        openUrl(target)
    }
}
