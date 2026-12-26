package com.bunnybrowser.app

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import android.content.Context
import android.content.SharedPreferences
import com.google.android.material.materialswitch.MaterialSwitch

object BunnyPrefs {
    private const val FILE = "bunny_prefs"
    const val KEY_DARK_MODE = "dark_mode"
    const val KEY_AD_BLOCK = "ad_block"
    const val KEY_SEARCH_ENGINE = "search_engine"
    const val KEY_THEME = "theme"
    const val KEY_ACCENT = "accent"
    const val KEY_GRADIENT = "gradient"

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

object BunnyTheme {
    val themes = listOf("Bunny Green", "Dark", "Light", "Mint", "AMOLED Black")

    fun accent(context: Context): Int {
        val custom = BunnyPrefs.get(context).getString(KEY_ACCENT, null)
        return try {
            if (custom != null) Color.parseColor(custom) else Color.rgb(127, 216, 138)
        } catch (_: Exception) {
            Color.rgb(127, 216, 138)
        }
    }

    fun background(context: Context): Int {
        return when (BunnyPrefs.get(context).getString(KEY_THEME, "Bunny Green")) {
            "Light" -> Color.rgb(242, 248, 243)
            "Mint" -> Color.rgb(12, 48, 39)
            "AMOLED Black" -> Color.BLACK
            "Dark" -> Color.rgb(18, 22, 20)
            else -> Color.rgb(13, 35, 25)
        }
    }

    fun surface(context: Context): Int {
        return when (BunnyPrefs.get(context).getString(KEY_THEME, "Bunny Green")) {
            "Light" -> Color.WHITE
            "Mint" -> Color.rgb(24, 75, 59)
            "AMOLED Black" -> Color.rgb(15, 15, 15)
            "Dark" -> Color.rgb(34, 39, 36)
            else -> Color.rgb(27, 62, 42)
        }
    }

    fun text(context: Context): Int {
        return if (BunnyPrefs.get(context).getString(KEY_THEME, "Bunny Green") == "Light") {
            Color.rgb(25, 38, 29)
        } else {
            Color.rgb(240, 248, 241)
        }
    }
}

class SettingsActivity : AppCompatActivity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = BunnyPrefs.get(this)
        AppCompatDelegate.setDefaultNightMode(
            if (prefs.getBoolean(BunnyPrefs.KEY_DARK_MODE, true))
                AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
        buildScreen()
    }

    private fun buildScreen() {
        val bg = BunnyTheme.background(this)
        val surface = BunnyTheme.surface(this)
        val text = BunnyTheme.text(this)
        val accent = BunnyTheme.accent(this)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 28)
            setBackgroundColor(bg)
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 30)
        }

        content.addView(TextView(this).apply {
            this.text = "Settings"
            textSize = 30f
            setTextColor(text)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })

        content.addView(TextView(this).apply {
            this.text = "Make Bunny Browser yours."
            textSize = 14f
            setTextColor(accent)
            setPadding(0, 5, 0, 24)
        })

        section(content, "APPEARANCE", text)

        val themeCard = card(surface)
        themeCard.addView(label("Theme", text, 17f))
        val currentTheme = prefs.getString(BunnyPrefs.KEY_THEME, "Bunny Green")
        val themeSpinner = Spinner(this)
        themeSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            BunnyTheme.themes
        )
        themeSpinner.setSelection(BunnyTheme.themes.indexOf(currentTheme).coerceAtLeast(0))
        themeSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?,
                view: android.view.View?,
                position: Int,
                id: Long
            ) {
                prefs.edit().putString(BunnyPrefs.KEY_THEME, BunnyTheme.themes[position]).apply()
                buildScreen()
            }
        }
        themeCard.addView(themeSpinner)
        content.addView(themeCard)

        val accentCard = card(surface)
        accentCard.addView(label("Custom accent colour", text, 17f))
        accentCard.addView(TextView(this).apply {
            this.text = "Choose the colour used for highlights and controls."
            textSize = 13f
            setTextColor(text)
            alpha = 0.7f
            setPadding(0, 5, 0, 12)
        })
        accentCard.addView(actionButton("Choose accent colour", accent) {
            val input = EditText(this).apply {
                hint = "#7FD88A"
                setSingleLine()
                setText(prefs.getString(BunnyPrefs.KEY_ACCENT, "#7FD88A"))
            }
            AlertDialog.Builder(this)
                .setTitle("Custom accent")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    try {
                        val colour = input.text.toString().trim()
                        Color.parseColor(colour)
                        prefs.edit().putString(BunnyPrefs.KEY_ACCENT, colour).apply()
                        buildScreen()
                    } catch (_: Exception) {
                        Toast.makeText(this, "Enter a valid colour, such as #7FD88A", Toast.LENGTH_LONG).show()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        accentCard.addView(actionButton("Reset accent colour", accent) {
            prefs.edit().remove(BunnyPrefs.KEY_ACCENT).apply()
            buildScreen()
        })
        content.addView(accentCard)

        val gradientCard = card(surface)
        gradientCard.addView(label("Gradient intensity", text, 17f))
        val gradient = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt(BunnyPrefs.KEY_GRADIENT, 65)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) prefs.edit().putInt(BunnyPrefs.KEY_GRADIENT, value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        gradientCard.addView(gradient)
        content.addView(gradientCard)

        section(content, "BROWSING", text)

        val adCard = card(surface)
        adCard.addView(switchRow(
            "Block ads and trackers",
            "Reduce unwanted advertising and tracking.",
            prefs.getBoolean(BunnyPrefs.KEY_AD_BLOCK, true),
            text
        ) { prefs.edit().putBoolean(BunnyPrefs.KEY_AD_BLOCK, it).apply() })
        content.addView(adCard)

        val searchCard = card(surface)
        searchCard.addView(label("Default search engine", text, 17f))
        val engines = listOf("Google", "Bing", "DuckDuckGo")
        val keys = listOf("google", "bing", "duckduckgo")
        val search = Spinner(this)
        search.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, engines)
        search.setSelection(keys.indexOf(prefs.getString(BunnyPrefs.KEY_SEARCH_ENGINE, "google")).coerceAtLeast(0))
        search.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                prefs.edit().putString(BunnyPrefs.KEY_SEARCH_ENGINE, keys[position]).apply()
            }
        }
        searchCard.addView(search)
        content.addView(searchCard)

        section(content, "PRIVACY", text)

        val privacyCard = card(surface)
        privacyCard.addView(actionButton("Clear history and cache", accent) {
            AlertDialog.Builder(this)
                .setTitle("Clear browsing data?")
                .setMessage("This clears website cookies, storage and cache.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear") { _, _ ->
                    android.webkit.WebStorage.getInstance().deleteAllData()
                    android.webkit.CookieManager.getInstance().removeAllCookies {
                        android.webkit.CookieManager.getInstance().flush()
                    }
                    Toast.makeText(this, "Browsing data cleared", Toast.LENGTH_SHORT).show()
                }
                .show()
        })
        content.addView(privacyCard)

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun section(parent: LinearLayout, title: String, colour: Int) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 11f
            letterSpacing = 1.4f
            setTextColor(colour)
            alpha = 0.65f
            setPadding(3, 25, 0, 10)
        })
    }

    private fun card(colour: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(18, 16, 18, 16)
        background = GradientDrawable().apply {
            setColor(colour)
            cornerRadius = 24f
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.bottomMargin = 12
        layoutParams = params
    }

    private fun label(value: String, colour: Int, size: Float) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(colour)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun actionButton(title: String, accent: Int, action: () -> Unit) =
        TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(accent)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 13, 0, 13)
            setOnClickListener { action() }
        }

    private fun switchRow(
        title: String,
        description: String,
        checked: Boolean,
        colour: Int,
        changed: (Boolean) -> Unit
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        val texts = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(label(title, colour, 16f))
            addView(TextView(this@SettingsActivity).apply {
                text = description
                textSize = 12f
                setTextColor(colour)
                alpha = 0.65f
                setPadding(0, 4, 0, 0)
            })
        }

        addView(texts)
        addView(MaterialSwitch(this@SettingsActivity).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> changed(value) }
        })
    }
}
