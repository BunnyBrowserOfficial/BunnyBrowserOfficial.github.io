package com.bunnybrowser.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

private const val COLOR_BG = "#121212"
private const val COLOR_SURFACE = "#1E1E1E"
private const val COLOR_SURFACE_LIGHT = "#2A2A2A"
private const val COLOR_ACCENT = "#7FD88A"
private const val COLOR_TEXT = "#F2F2F2"
private const val COLOR_TEXT_MUTED = "#A0A0A0"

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

class BunnyTab(val webView: WebView) {
    var title: String = "New Tab"
}

class MainActivity : AppCompatActivity() {

    private val tabs = mutableListOf<BunnyTab>()
    private var activeTabIndex = 0

    private lateinit var addressBar: EditText
    private lateinit var contentFrame: FrameLayout
    private lateinit var homeView: LinearLayout
    private lateinit var tabStrip: LinearLayout
    private lateinit var refreshLayout: SwipeRefreshLayout
    private lateinit var findBar: LinearLayout
    private lateinit var findField: EditText

    private var uploadCallback: ValueCallback<Array<Uri>>? = null
    private var incognitoMode = false
    private var desktopMode = false

    private val mobileUserAgent =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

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
        createTab()
        showHome()
    }

    private fun prefs() = BunnyPrefs.get(this)
    private fun activeTab(): BunnyTab = tabs[activeTabIndex]
    private fun activeWebView(): WebView = activeTab().webView

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
        ).toInt()
    }

    private fun roundedDrawable(color: String, radiusDp: Int): GradientDrawable {
        val drawable = GradientDrawable()
        drawable.setColor(Color.parseColor(color))
        drawable.cornerRadius = dp(radiusDp).toFloat()
        return drawable
    }

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor(COLOR_BG))

        addressBar = buildAddressBar()
        homeView = buildHomeScreen()
        tabStrip = buildTabStrip()
        findBar = buildFindBar()

        refreshLayout = SwipeRefreshLayout(this)
        refreshLayout.setOnRefreshListener {
            activeWebView().reload()
            refreshLayout.isRefreshing = false
        }

        contentFrame = FrameLayout(this)
        contentFrame.addView(refreshLayout)
        contentFrame.addView(homeView)

        val barWrap = LinearLayout(this)
        barWrap.orientation = LinearLayout.VERTICAL
        barWrap.setPadding(dp(12), dp(8), dp(12), dp(4))
        barWrap.addView(tabStrip)
        barWrap.addView(addressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })

        root.addView(barWrap)
        root.addView(findBar)
        root.addView(contentFrame, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(buildBottomToolbar())
        return root
    }

    private fun buildTabStrip(): LinearLayout {
        val scrollWrap = HorizontalScrollView(this)
        val strip = LinearLayout(this)
        strip.orientation = LinearLayout.HORIZONTAL
        scrollWrap.addView(strip)
        val outer = LinearLayout(this)
        outer.addView(scrollWrap)
        val newTabButton = styledButton("+")
        newTabButton.setOnClickListener { createTab(); renderTabStrip() }
        outer.addView(newTabButton)
        return outer
    }

    private fun renderTabStrip() {
        val scrollWrap = tabStrip.getChildAt(0) as HorizontalScrollView
        val strip = scrollWrap.getChildAt(0) as LinearLayout
        strip.removeAllViews()
        for ((index, tab) in tabs.withIndex()) {
            val chip = TextView(this)
            chip.text = if (tab.title.length > 14) tab.title.take(14) + "…" else tab.title
            chip.setTextColor(Color.parseColor(if (index == activeTabIndex) COLOR_ACCENT else COLOR_TEXT_MUTED))
            chip.background = roundedDrawable(
                if (index == activeTabIndex) COLOR_SURFACE_LIGHT else COLOR_BG, 14
            )
            chip.setPadding(dp(14), dp(8), dp(14), dp(8))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.marginEnd = dp(6)
            chip.layoutParams = params
            chip.setOnClickListener { switchToTab(index) }
            chip.setOnLongClickListener { closeTab(index); true }
            strip.addView(chip)
        }
    }

    private fun createTab(): BunnyTab {
        val webView = buildWebView()
        val tab = BunnyTab(webView)
        tabs.add(tab)
        activeTabIndex = tabs.size - 1
        refreshLayout.removeAllViews()
        refreshLayout.addView(webView)
        return tab
    }

    private fun switchToTab(index: Int) {
        activeTabIndex = index
        refreshLayout.removeAllViews()
        refreshLayout.addView(activeTab().webView)
        renderTabStrip()
        showWeb()
    }

    private fun closeTab(index: Int) {
        if (tabs.size <= 1) return
        tabs.removeAt(index)
        if (activeTabIndex >= tabs.size) activeTabIndex = tabs.size - 1
        switchToTab(activeTabIndex)
    }

    private fun buildAddressBar(): EditText {
        val bar = EditText(this)
        bar.hint = "Search or enter address"
        bar.setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        bar.setTextColor(Color.parseColor(COLOR_TEXT))
        bar.background = roundedDrawable(COLOR_SURFACE_LIGHT, 24)
        bar.setPadding(dp(20), dp(14), dp(20), dp(14))
        bar.isSingleLine = true
        bar.inputType = android.text.InputType.TYPE_CLASS_TEXT
        bar.imeOptions = EditorInfo.IME_ACTION_GO
        bar.setOnEditorActionListener { _, actionId, event ->
            val pressedGo = actionId == EditorInfo.IME_ACTION_GO
            val pressedEnter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER
            if (pressedGo || pressedEnter) navigateFromBar()
            true
        }
        return bar
    }

    private fun buildFindBar(): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.visibility = View.GONE
        row.setPadding(dp(12), dp(4), dp(12), dp(4))

        findField = EditText(this)
        findField.hint = "Find in page"
        findField.setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        findField.setTextColor(Color.parseColor(COLOR_TEXT))
        findField.background = roundedDrawable(COLOR_SURFACE_LIGHT, 16)
        findField.setPadding(dp(14), dp(8), dp(14), dp(8))
        findField.isSingleLine = true
        findField.imeOptions = EditorInfo.IME_ACTION_SEARCH
        findField.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                activeWebView().findAllAsync(findField.text.toString())
            }
            true
        }
        row.addView(findField, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val closeButton = styledButton("X")
        closeButton.setOnClickListener {
            activeWebView().clearMatches()
            findBar.visibility = View.GONE
        }
        row.addView(closeButton)
        return row
    }

    private fun toggleFindBar() {
        findBar.visibility = if (findBar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        if (findBar.visibility == View.VISIBLE) findField.requestFocus()
    }

    private fun buildWebView(): WebView {
        val view = WebView(this)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.loadsImagesAutomatically = true
        view.settings.userAgentString = mobileUserAgent
        view.webViewClient = buildClient(view)
        view.webChromeClient = buildChromeClient(view)
        return view
    }

    private fun buildChromeClient(view: WebView): WebChromeClient {
        return object : WebChromeClient() {
            override fun onShowFileChooser(
                v: WebView,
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

            override fun onReceivedIcon(v: WebView, icon: Bitmap) {
                tabFor(v)?.let { renderTabStrip() }
            }

            override fun onReceivedTitle(v: WebView, title: String) {
                tabFor(v)?.title = title
                renderTabStrip()
            }
        }
    }

    private fun tabFor(view: WebView): BunnyTab? {
        return tabs.find { it.webView == view }
    }

    private fun buildClient(view: WebView): WebViewClient {
        return object : WebViewClient() {
            override fun shouldInterceptRequest(
                v: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val host = request.url.host ?: return null
                val adBlockOn = prefs().getBoolean(BunnyPrefs.KEY_AD_BLOCK, true)
                if (adBlockOn && BunnyCore.isBlocked(host)) return emptyResponse()
                return null
            }

            override fun onPageFinished(v: WebView, url: String) {
                if (v == activeWebView()) addressBar.setText(url)
                val script = ExtensionStore.combinedEnabledScript(this@MainActivity)
                if (script.isNotBlank()) v.evaluateJavascript(script, null)
            }
        }
    }

    private fun emptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "utf-8", null)
    }

    private fun buildHomeScreen(): LinearLayout {
        val home = LinearLayout(this)
        home.orientation = LinearLayout.VERTICAL
        home.setBackgroundColor(Color.parseColor(COLOR_BG))
        home.setPadding(dp(24), dp(32), dp(24), dp(24))

        val title = TextView(this)
        title.text = "Bunny Browser"
        title.textSize = 28f
        title.setTextColor(Color.parseColor(COLOR_TEXT))
        home.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "Your pinned sites"
        subtitle.textSize = 14f
        subtitle.setTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        subtitle.setPadding(0, dp(4), 0, dp(20))
        home.addView(subtitle)

        val incognitoButton = styledButton(incognitoLabel())
        incognitoButton.setOnClickListener {
            incognitoMode = !incognitoMode
            incognitoButton.text = incognitoLabel()
            if (incognitoMode) {
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
            }
        }
        home.addView(incognitoButton)

        val grid = GridLayout(this)
        grid.columnCount = 3
        grid.setPadding(0, dp(24), 0, dp(8))
        for ((name, url) in PinnedSites.list(this)) {
            grid.addView(buildShortcut(name, url))
        }
        home.addView(grid)

        home.addView(buildPinForm(grid))
        return home
    }

    private fun incognitoLabel(): String {
        return if (incognitoMode) "Incognito: ON" else "Incognito: OFF"
    }

    private fun buildPinForm(grid: GridLayout): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = roundedDrawable(COLOR_SURFACE, 16)
        card.setPadding(dp(16), dp(16), dp(16), dp(16))

        val label = TextView(this)
        label.text = "Pin a new site"
        label.setTextColor(Color.parseColor(COLOR_TEXT))
        label.textSize = 14f
        card.addView(label)

        val nameField = styledField("Name")
        val urlField = styledField("URL")
        card.addView(nameField)
        card.addView(urlField)

        val addButton = styledButton("Pin")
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
        card.addView(addButton)
        return card
    }

    private fun styledField(hintText: String): EditText {
        val field = EditText(this)
        field.hint = hintText
        field.setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        field.setTextColor(Color.parseColor(COLOR_TEXT))
        field.background = roundedDrawable(COLOR_SURFACE_LIGHT, 12)
        field.setPadding(dp(14), dp(10), dp(14), dp(10))
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(8)
        field.layoutParams = params
        return field
    }

    private fun styledButton(label: String): Button {
        val button = Button(this)
        button.text = label
        button.setTextColor(Color.parseColor(COLOR_TEXT))
        button.background = roundedDrawable(COLOR_SURFACE_LIGHT, 20)
        button.setPadding(dp(20), dp(10), dp(20), dp(10))
        button.isAllCaps = false
        return button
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
        shortcut.setTextColor(Color.parseColor(COLOR_TEXT))
        shortcut.background = roundedDrawable(COLOR_SURFACE, 14)
        shortcut.setPadding(dp(18), dp(16), dp(18), dp(16))
        val params = GridLayout.LayoutParams()
        params.setMargins(dp(6), dp(6), dp(6), dp(6))
        shortcut.layoutParams = params
        shortcut.setOnClickListener { openUrl(url) }
        shortcut.setOnLongClickListener {
            PinnedSites.remove(this, url)
            true
        }
        return shortcut
    }

    private fun showHome() {
        homeView.visibility = View.VISIBLE
        refreshLayout.visibility = View.GONE
        addressBar.setText("")
    }

    private fun showWeb() {
        homeView.visibility = View.GONE
        refreshLayout.visibility = View.VISIBLE
    }

    private fun openUrl(url: String) {
        showWeb()
        activeWebView().loadUrl(url)
    }

    private fun navigateFromBar() {
        val typed = addressBar.text.toString()
        val target = BunnyCore.normalizeUrl(typed)
        openUrl(target)
    }

    private fun buildBottomToolbar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER
        bar.setBackgroundColor(Color.parseColor(COLOR_SURFACE))
        bar.setPadding(dp(8), dp(10), dp(8), dp(10))

        bar.addView(toolbarIcon("⌂") { showHome() })
        bar.addView(toolbarIcon("←") { if (activeWebView().canGoBack()) activeWebView().goBack() })
        bar.addView(toolbarIcon("→") { if (activeWebView().canGoForward()) activeWebView().goForward() })
        bar.addView(toolbarIcon("⟳") { activeWebView().reload() })
        bar.addView(toolbarIcon("🔍") { toggleFindBar() })
        bar.addView(toolbarIcon("⋮") { showMenu(it) })
        return bar
    }

    private fun toolbarIcon(symbol: String, action: (View) -> Unit): TextView {
        val icon = TextView(this)
        icon.text = symbol
        icon.textSize = 18f
        icon.setTextColor(Color.parseColor(COLOR_ACCENT))
        icon.gravity = Gravity.CENTER
        val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        icon.layoutParams = params
        icon.setOnClickListener { action(it) }
        return icon
    }

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add("Settings")
        popup.menu.add("Extensions")
        popup.menu.add(if (desktopMode) "Desktop mode: ON" else "Desktop mode: OFF")
        popup.setOnMenuItemClickListener { item ->
            when {
                item.title == "Settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                item.title == "Extensions" -> startActivity(Intent(this, ExtensionsActivity::class.java))
                item.title.toString().startsWith("Desktop mode") -> toggleDesktopMode()
            }
            true
        }
        popup.show()
    }

    private fun toggleDesktopMode() {
        desktopMo
