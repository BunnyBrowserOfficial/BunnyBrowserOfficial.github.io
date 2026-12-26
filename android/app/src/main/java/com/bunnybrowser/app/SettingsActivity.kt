package com.bunnybrowser.app

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

object BunnyPrefs {
    private const val FILE = "bunny_prefs"
    const val KEY_DARK_MODE = "dark_mode"
    const val KEY_AD_BLOCK = "ad_block"
    const val KEY_SEARCH_ENGINE = "search_engine"

    fun get(context: Context): SharedPreferences {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }
}

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = BunnyPrefs.get(this)
        setContentView(buildLayout())
    }

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(40, 60, 40, 40)
        root.addView(buildTitle())
        root.addView(buildDarkModeRow())
        root.addView(buildAdBlockRow())
        root.addView(buildSearchEngineSection())
        root.addView(buildClearDataRow())
        return root
    }

    private fun buildTitle(): TextView {
        val title = TextView(this)
        title.text = "Settings"
        title.textSize = 24f
        return title
    }

    private fun buildDarkModeRow(): LinearLayout {
        val row = buildRow("Dark mode")
        val toggle = Switch(this)
        toggle.isChecked = prefs.getBoolean(BunnyPrefs.KEY_DARK_MODE, false)
        toggle.setOnCheckedChangeListener { _: CompoundButton, checked: Boolean ->
            prefs.edit().putBoolean(BunnyPrefs.KEY_DARK_MODE, checked).apply()
        }
        row.addView(toggle)
        return row
    }

    private fun buildAdBlockRow(): LinearLayout {
        val row = buildRow("Block ads and trackers")
        val toggle = Switch(this)
        toggle.isChecked = prefs.getBoolean(BunnyPrefs.KEY_AD_BLOCK, true)
        toggle.setOnCheckedChangeListener { _: CompoundButton, checked: Boolean ->
            prefs.edit().putBoolean(BunnyPrefs.KEY_AD_BLOCK, checked).apply()
        }
        row.addView(toggle)
        return row
    }

    private fun buildSearchEngineSection(): LinearLayout {
        val section = LinearLayout(this)
        section.orientation = LinearLayout.VERTICAL
        section.addView(buildSectionLabel("Search engine"))
        val group = RadioGroup(this)
        group.orientation = RadioGroup.VERTICAL
        val current = prefs.getString(BunnyPrefs.KEY_SEARCH_ENGINE, "google")
        val engines = listOf("google" to "Google", "bing" to "Bing", "duckduckgo" to "DuckDuckGo")
        for ((key, label) in engines) {
            val button = RadioButton(this)
            button.text = label
            button.isChecked = key == current
            button.setOnClickListener {
                prefs.edit().putString(BunnyPrefs.KEY_SEARCH_ENGINE, key).apply()
            }
            group.addView(button)
        }
        section.addView(group)
        return section
    }

    private fun buildClearDataRow(): LinearLayout {
        val row = buildRow("Clear history and cache")
        val action = TextView(this)
        action.text = "Clear"
        action.setOnClickListener {
            android.webkit.WebStorage.getInstance().deleteAllData()
            action.text = "Cleared"
        }
        row.addView(action)
        return row
    }

    private fun buildRow(label: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, 40, 0, 0)
        val text = TextView(this)
        text.text = label
        text.textSize = 16f
        row.addView(text)
        return row
    }

    private fun buildSectionLabel(label: String): TextView {
        val text = TextView(this)
        text.text = label
        text.textSize = 16f
        text.setPadding(0, 40, 0, 10)
        return text
    }
}
