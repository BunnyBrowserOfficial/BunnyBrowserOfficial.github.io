package com.bunnybrowser.app

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.File

object ExtensionStore {
    fun folder(activity: Activity): File {
        val dir = File(activity.filesDir, "extensions")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listScripts(activity: Activity): List<File> {
        return folder(activity).listFiles { f -> f.name.endsWith(".js") }?.toList() ?: emptyList()
    }

    fun isEnabled(activity: Activity, file: File): Boolean {
        val prefs = BunnyPrefs.get(activity)
        return prefs.getBoolean("ext_${file.name}", true)
    }

    fun setEnabled(activity: Activity, file: File, enabled: Boolean) {
        val prefs = BunnyPrefs.get(activity)
        prefs.edit().putBoolean("ext_${file.name}", enabled).apply()
    }

    fun combinedEnabledScript(activity: Activity): String {
        val builder = StringBuilder()
        for (file in listScripts(activity)) {
            if (isEnabled(activity, file)) {
                builder.append(file.readText())
                builder.append("\n;\n")
            }
        }
        return builder.toString()
    }
}

class ExtensionsActivity : AppCompatActivity() {

    private lateinit var listContainer: LinearLayout
    private val pickScript = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: Uri? -> if (uri != null) importScript(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        refreshList()
    }

    private fun buildLayout(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(40, 60, 40, 40)
        root.addView(buildTitle())
        root.addView(buildExplainer())
        root.addView(buildUploadButton())
        val scroll = ScrollView(this)
        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        scroll.addView(listContainer)
        root.addView(scroll)
        return root
    }

    private fun buildTitle(): TextView {
        val title = TextView(this)
        title.text = "Extensions"
        title.textSize = 24f
        return title
    }

    private fun buildExplainer(): TextView {
        val text = TextView(this)
        text.text = "Upload a .js userscript to run it on every page you visit. This is not full Chrome extension support (no manifest, no background pages, no chrome.* APIs) — it works like Tampermonkey/Greasemonkey userscripts."
        text.textSize = 13f
        text.setPadding(0, 10, 0, 30)
        return text
    }

    private fun buildUploadButton(): Button {
        val button = Button(this)
        button.text = "Upload .js file"
        button.setOnClickListener { pickScript.launch("*/*") }
        return button
    }

    private fun importScript(uri: Uri) {
        val name = queryFileName(uri) ?: "script_${System.currentTimeMillis()}.js"
        val safeName = if (name.endsWith(".js")) name else "$name.js"
        val dest = File(ExtensionStore.folder(this), safeName)
        contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
        refreshList()
    }

    private fun queryFileName(uri: Uri): String? {
        var name: String? = null
        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (it.moveToFirst() && index >= 0) name = it.getString(index)
        }
        return name
    }

    private fun refreshList() {
        listContainer.removeAllViews()
        for (file in ExtensionStore.listScripts(this)) {
            listContainer.addView(buildScriptRow(file))
        }
    }

    private fun buildScriptRow(file: File): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(0, 30, 0, 0)

        val label = TextView(this)
        label.text = file.name
        label.textSize = 15f
        row.addView(label)

        val toggle = Switch(this)
        toggle.isChecked = ExtensionStore.isEnabled(this, file)
        toggle.setOnCheckedChangeListener { _: CompoundButton, checked: Boolean ->
            ExtensionStore.setEnabled(this, file, checked)
        }
        row.addView(toggle)

        val delete = TextView(this)
        delete.text = "Delete"
        delete.setOnClickListener {
            file.delete()
            refreshList()
        }
        row.addView(delete)

        return row
    }
}
