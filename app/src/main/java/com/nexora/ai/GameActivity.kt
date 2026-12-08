package com.nexora.ai

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/** Zeigt ein Spiel, eine App, ein Bild oder eine Animation im Vollbild. */
class GameActivity : Activity() {

    companion object {
        const val EXTRA_ID = "game_id"
        const val EXTRA_PATH = "html_path"
        const val EXTRA_TITLE = "title"
    }

    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val ink = Color.parseColor("#2A2723")

        var title = intent.getStringExtra(EXTRA_TITLE) ?: "NEXORA"
        var html: String? = null
        val id = intent.getStringExtra(EXTRA_ID)
        if (id != null) {
            val loaded = try { GameStore.load(this, id) } catch (_: Throwable) { null }
            if (loaded != null) {
                title = loaded.first
                html = loaded.second
            }
        } else {
            val path = intent.getStringExtra(EXTRA_PATH)
            if (path != null) html = try { GameStore.repairCode(File(path).readText()) } catch (_: Throwable) { null }
        }
        if (html != null && !GameStore.looksRunnable(html)) {
            html = "<html><body style='font-family:sans-serif;background:#F6F1E7;color:#2A2723;padding:24px;line-height:1.5'>" +
                "<h2 style='font-family:Georgia,serif;font-weight:normal'>Dieses Spiel ist kaputt</h2>" +
                "<p>Die KI hat beim Schreiben einen Fehler gemacht, deshalb gibt es hier nichts zu spielen.</p>" +
                "<p>Lösch es unter <b>Meine Spiele</b> und lass NEXORA es nochmal bauen. " +
                "Bei großen Spielen klappt es am besten mit einem <b>Game Prompt</b> und einer großen KI.</p></body></html>"
        }
        if (html == null) {
            html = "<html><body style='font-family:sans-serif;background:#F6F1E7;color:#2A2723;padding:24px'>" +
                "<h2>Nicht gefunden</h2><p>Dieses Spiel wurde gelöscht.</p></body></html>"
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#F6F1E7"))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding((18 * dp).toInt(), (10 * dp).toInt(), (12 * dp).toInt(), (10 * dp).toInt())
        val name = TextView(this)
        name.text = title
        name.textSize = 18f
        name.setTextColor(ink)
        name.typeface = Typeface.SERIF
        bar.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val close = TextView(this)
        close.text = "Schließen"
        close.textSize = 14f
        close.gravity = Gravity.CENTER
        close.minHeight = (40 * dp).toInt()
        close.setPadding((16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
        close.setTextColor(Color.parseColor("#FFFDF8"))
        val bg = GradientDrawable()
        bg.setColor(ink)
        bg.cornerRadius = 12 * dp
        close.background = bg
        close.setOnClickListener { finish() }
        bar.addView(close)
        root.addView(bar)

        val w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.setBackgroundColor(Color.parseColor("#F6F1E7"))
        w.webChromeClient = WebChromeClient()
        // Feste Adresse, damit Spielstände (localStorage) erhalten bleiben.
        w.loadDataWithBaseURL("https://nexora.app/", html, "text/html", "utf-8", null)
        root.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        web = w

        setContentView(root)
    }

    override fun onDestroy() {
        try { web?.destroy() } catch (_: Throwable) {}
        super.onDestroy()
    }
}
