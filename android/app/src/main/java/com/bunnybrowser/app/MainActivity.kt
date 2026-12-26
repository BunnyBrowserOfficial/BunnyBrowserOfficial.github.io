
package com.bunnybrowser.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONArray
import org.json.JSONObject

private const val COLOR_BG = "#121212"
private const val COLOR_SURFACE = "#1E1E1E"
private const val COLOR_SURFACE_LIGHT = "#2A2A2A"
private const val COLOR_ACCENT = "#7FD88A"
private const val COLOR_TEXT = "#F2F2F2"
private const val COLOR_TEXT_MUTED = "#A0A0A0"

object PinnedSites {
    private const val KEY = "pinned_sites_json"

    fun list(context: android.content.Context): List<Pair<String, String>> {
        val raw = BunnyPrefs.get(context).getString(KEY, null)
            ?: return defaultSites()

        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val n = o.optString("name")
                val u = o.optString("url")
                if (n.isNotBlank() && u.isNotBlank()) n to u else null
            }
        }.getOrElse { defaultSites() }
    }

    fun add(context: android.content.Context, name: String, url: String) {
        save(context, list(context) + (name to url))
    }

    fun remove(context: android.content.Context, url: String) {
        save(context, list(context).filter { it.second != url })
    }

    private fun save(context: android.content.Context, sites: List<Pair<String, String>>) {
        val arr = JSONArray()
        sites.forEach { (n, u) ->
            arr.put(JSONObject().put("name", n).put("url", u))
        }
        BunnyPrefs.get(context).edit().putString(KEY, arr.toString()).apply()
    }

    private fun defaultSites() = listOf(
        "Google" to "https://www.google.com",
        "Wikipedia" to "https://www.wikipedia.org",
        "YouTube" to "https://www.youtube.com"
    )
}

class BunnyTab(val webView: WebView, var title: String = "New Tab")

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

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uploadCallback?.onReceiveValue(uri?.let { arrayOf(it) })
            uploadCallback = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        createTab()
        showHome()
    }

    private fun prefs() = BunnyPrefs.get(this)
    private fun activeTab() = tabs[activeTabIndex]
    private fun activeWebView() = activeTab().webView

    private fun dp(v: Int) =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun rounded(color: String, radiusDp: Int) =
        GradientDrawable().apply {
            setColor(Color.parseColor(color))
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun buildLayout() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.parseColor(COLOR_BG))

        addressBar = buildAddressBar()
        homeView = buildHomeScreen()
        tabStrip = buildTabStrip()
        findBar = buildFindBar()

        refreshLayout = SwipeRefreshLayout(this@MainActivity).apply {
            setOnRefreshListener {
                activeWebView().reload()
                isRefreshing = false
            }
        }

        contentFrame = FrameLayout(this@MainActivity).apply {
            addView(refreshLayout)
            addView(homeView)
        }

        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(4))

            addView(tabStrip)

            addView(
                addressBar,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(8)
                }
            )
        })

        addView(findBar)

        addView(
            contentFrame,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        addView(buildBottomToolbar())
    }

    private fun buildTabStrip() = LinearLayout(this).apply {
        val scroll = HorizontalScrollView(this@MainActivity).apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
            })
        }

        addView(scroll)

        addView(styledButton("+").apply {
            setOnClickListener {
                createTab()
                renderTabStrip()
            }
        })
    }

    private fun renderTabStrip() {
        val strip = (
            (tabStrip.getChildAt(0) as HorizontalScrollView)
                .getChildAt(0) as LinearLayout
            )

        strip.removeAllViews()

        tabs.forEachIndexed { i, tab ->
            strip.addView(TextView(this).apply {
                text = if (tab.title.length > 14) {
                    tab.title.take(14) + "…"
                } else {
                    tab.title
                }

                setTextColor(
                    Color.parseColor(
                        if (i == activeTabIndex) COLOR_ACCENT
                        else COLOR_TEXT_MUTED
                    )
                )

                background = rounded(
                    if (i == activeTabIndex) COLOR_SURFACE_LIGHT
                    else COLOR_BG,
                    14
                )

                setPadding(dp(14), dp(8), dp(14), dp(8))

                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }

                setOnClickListener { switchToTab(i) }
                setOnLongClickListener {
                    closeTab(i)
                    true
                }
            })
        }
    }

    private fun createTab() = BunnyTab(buildWebView()).also {
        tabs.add(it)
        activeTabIndex = tabs.lastIndex
        refreshLayout.removeAllViews()
        refreshLayout.addView(it.webView)
    }

    private fun switchToTab(i: Int) {
        activeTabIndex = i
        refreshLayout.removeAllViews()
        refreshLayout.addView(activeTab().webView)
        renderTabStrip()
        showWeb()
    }

    private fun closeTab(i: Int) {
        if (tabs.size <= 1) return

        tabs.removeAt(i).webView.destroy()

        if (activeTabIndex >= tabs.size) {
            activeTabIndex = tabs.lastIndex
        }

        switchToTab(activeTabIndex)
    }

    private fun buildAddressBar() = EditText(this).apply {
        hint = "Search or enter address"
        setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        setTextColor(Color.parseColor(COLOR_TEXT))
        background = rounded(COLOR_SURFACE_LIGHT, 24)
        setPadding(dp(20), dp(14), dp(20), dp(14))
        isSingleLine = true
        inputType = android.text.InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_GO

        setOnEditorActionListener { _, actionId, event ->
            if (
                actionId == EditorInfo.IME_ACTION_GO ||
                event?.keyCode == KeyEvent.KEYCODE_ENTER
            ) {
                navigateFromBar()
            }
            true
        }
    }

    private fun buildFindBar() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        visibility = View.GONE
        setPadding(dp(12), dp(4), dp(12), dp(4))

        findField = EditText(this@MainActivity).apply {
            hint = "Find in page"
            setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
            setTextColor(Color.parseColor(COLOR_TEXT))
            background = rounded(COLOR_SURFACE_LIGHT, 16)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH

            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_SEARCH) {
                    activeWebView().findAllAsync(text.toString())
                }
                true
            }
        }

        addView(
            findField,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )

        addView(styledButton("X").apply {
            setOnClickListener {
                activeWebView().clearMatches()
                visibility = View.GONE
            }
        })
    }

    private fun toggleFindBar() {
        findBar.visibility =
            if (findBar.visibility == View.VISIBLE) View.GONE else View.VISIBLE

        if (findBar.visibility == View.VISIBLE) {
            findField.requestFocus()
        }
    }

    private fun buildWebView() = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.loadsImagesAutomatically = true
        settings.userAgentString =
            if (desktopMode) desktopUserAgent else mobileUserAgent

        webViewClient = buildClient()
        webChromeClient = buildChromeClient()
    }

    private fun buildChromeClient() = object : WebChromeClient() {

        override fun onShowFileChooser(
            v: WebView,
            cb: ValueCallback<Array<Uri>>,
            p: FileChooserParams
        ): Boolean {
            uploadCallback = cb
            filePicker.launch("*/*")
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
        }

        override fun onReceivedIcon(v: WebView, icon: Bitmap) {
            tabFor(v)?.let { renderTabStrip() }
        }

        override fun onReceivedTitle(v: WebView, title: String) {
            tabFor(v)?.title = title
            renderTabStrip()
        }
    }

    private fun tabFor(v: WebView) =
        tabs.find { it.webView == v }

    private fun buildClient() = object : WebViewClient() {

        override fun shouldInterceptRequest(
            v: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val host = request.url.host ?: return null

            return if (
                prefs().getBoolean(BunnyPrefs.KEY_AD_BLOCK, true) &&
                BunnyCore.isBlocked(host)
            ) {
                WebResourceResponse("text/plain", "utf-8", null)
            } else {
                null
            }
        }

        override fun onPageFinished(v: WebView, url: String) {
            if (v == activeWebView()) {
                addressBar.setText(url)
            }

            val script =
                ChromeExtensionStore.combinedContentScripts(this@MainActivity)

            if (script.isNotBlank()) {
                v.evaluateJavascript(script, null)
            }
        }
    }

    private fun buildHomeScreen() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.parseColor(COLOR_BG))
        setPadding(dp(24), dp(32), dp(24), dp(24))

        addView(TextView(this@MainActivity).apply {
            text = "Bunny Browser"
            textSize = 28f
            setTextColor(Color.parseColor(COLOR_TEXT))
        })

        addView(TextView(this@MainActivity).apply {
            text = "Your pinned sites"
            textSize = 14f
            setTextColor(Color.parseColor(COLOR_TEXT_MUTED))
            setPadding(0, dp(4), 0, dp(20))
        })

        val incBtn = styledButton(incognitoLabel()).apply {
            setOnClickListener {
                incognitoMode = !incognitoMode
                text = incognitoLabel()

                if (incognitoMode) {
                    CookieManager.getInstance().removeAllCookies(null)
                    WebStorage.getInstance().deleteAllData()
                }
            }
        }

        addView(incBtn)

        val grid = GridLayout(this@MainActivity).apply {
            columnCount = 3
            setPadding(0, dp(24), 0, dp(8))
        }

        refreshHomeShortcuts(grid)
        addView(grid)
        addView(buildPinForm(grid))
    }

    private fun incognitoLabel() =
        if (incognitoMode) "Incognito: ON" else "Incognito: OFF"

    private fun buildPinForm(grid: GridLayout) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(COLOR_SURFACE, 16)
        setPadding(dp(16), dp(16), dp(16), dp(16))

        addView(TextView(this@MainActivity).apply {
            text = "Pin a new site"
            setTextColor(Color.parseColor(COLOR_TEXT))
            textSize = 14f
        })

        val nameField = styledField("Name")
        val urlField = styledField("URL")

        addView(nameField)
        addView(urlField)

        addView(styledButton("Pin").apply {
            setOnClickListener {
                val name = nameField.text.toString()
                val url = BunnyCore.normalizeUrl(urlField.text.toString())

                if (name.isNotBlank()) {
                    PinnedSites.add(this@MainActivity, name, url)
                    refreshHomeShortcuts(grid)
                    nameField.setText("")
                    urlField.setText("")
                }
            }
        })
    }

    private fun styledField(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.parseColor(COLOR_TEXT_MUTED))
        setTextColor(Color.parseColor(COLOR_TEXT))
        background = rounded(COLOR_SURFACE_LIGHT, 12)
        setPadding(dp(14), dp(10), dp(14), dp(10))

        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(8)
        }
    }

    private fun styledButton(label: String) = Button(this).apply {
        text = label
        setTextColor(Color.parseColor(COLOR_TEXT))
        background = rounded(COLOR_SURFACE_LIGHT, 20)
        setPadding(dp(20), dp(10), dp(20), dp(10))
        isAllCaps = false
    }

    private fun refreshHomeShortcuts(grid: GridLayout) {
        grid.removeAllViews()

        PinnedSites.list(this).forEach { (name, url) ->
            grid.addView(buildShortcut(name, url, grid))
        }
    }

    private fun buildShortcut(
        name: String,
        url: String,
        grid: GridLayout
    ) = TextView(this).apply {
        text = name
        setTextColor(Color.parseColor(COLOR_TEXT))
        background = rounded(COLOR_SURFACE, 14)
        setPadding(dp(18), dp(16), dp(18), dp(16))

        layoutParams = GridLayout.LayoutParams().apply {
            setMargins(dp(6), dp(6), dp(6), dp(6))
        }

        setOnClickListener {
            openUrl(url)
        }

        setOnLongClickListener {
            PinnedSites.remove(this@MainActivity, url)
            refreshHomeShortcuts(grid)
            true
        }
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
        openUrl(BunnyCore.normalizeUrl(addressBar.text.toString()))
    }

    private fun buildBottomToolbar() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.parseColor(COLOR_SURFACE))
        setPadding(dp(8), dp(10), dp(8), dp(10))

        addView(toolbarIcon("⌂") { showHome() })

        addView(toolbarIcon("←") {
            if (activeWebView().canGoBack()) {
                activeWebView().goBack()
            }
        })

        addView(toolbarIcon("→") {
            if (activeWebView().canGoForward()) {
                activeWebView().goForward()
            }
        })

        addView(toolbarIcon("⟳") {
            activeWebView().reload()
        })

        addView(toolbarIcon("🔍") {
            toggleFindBar()
        })

        addView(toolbarIcon("⋮") {
            showMenu(it)
        })
    }

    private fun toolbarIcon(
        symbol: String,
        action: (View) -> Unit
    ) = TextView(this).apply {
        text = symbol
        textSize = 21f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(Color.parseColor(COLOR_ACCENT))
        gravity = Gravity.CENTER

        layoutParams = LinearLayout.LayoutParams(
            0,
            dp(44),
            1f
        )

        setOnClickListener {
            action(it)
        }
    }

    private fun showMenu(anchor: View) =
        PopupMenu(this, anchor).apply {
            menu.add("Settings")
            menu.add("Extensions")
            menu.add(
                if (desktopMode) "Desktop mode: ON"
                else "Desktop mode: OFF"
            )

            setOnMenuItemClickListener { item ->
                when {
                    item.title == "Settings" ->
                        startActivity(
                            Intent(
                                this@MainActivity,
                                SettingsActivity::class.java
                            )
                        )

                    item.title == "Extensions" ->
                        startActivity(
                            Intent(
                                this@MainActivity,
                                ExtensionsActivity::class.java
                            )
                        )

                    item.title.toString().startsWith("Desk
