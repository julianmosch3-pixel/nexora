package com.nexora.ai

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Fest eingebautes Spiel. */
class BuiltIn(val id: String, val name: String, val file: String, val symbol: String, val keywords: Regex)

/** Gespeichertes Spiel, App, Bild oder Animation. */
class Saved(val id: String, val name: String, val kind: String, val symbol: String)

object GameStore {

    /** Keine fest eingebauten Spiele mehr: Spiele baut man selbst. */
    val BUILT_INS: List<BuiltIn> = emptyList()

    fun findBuiltIn(text: String): BuiltIn? {
        val t = text.lowercase()
        return BUILT_INS.firstOrNull { it.keywords.containsMatchIn(t) }
    }

    private fun dir(ctx: Context): File = File(ctx.filesDir, "games").apply { mkdirs() }
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("nexora_games", Context.MODE_PRIVATE)

    fun list(ctx: Context): List<Saved> {
        val out = ArrayList<Saved>()
        val arr = try { JSONArray(prefs(ctx).getString("index", "[]")) } catch (_: Throwable) { JSONArray() }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Saved(o.getString("id"), o.getString("name"), o.optString("kind", "Spiel"), o.optString("symbol", "")))
        }
        return out
    }

    fun save(ctx: Context, name: String, kind: String, html: String): String {
        val id = "g" + System.currentTimeMillis()
        File(dir(ctx), "$id.html").writeText(html)
        val arr = try { JSONArray(prefs(ctx).getString("index", "[]")) } catch (_: Throwable) { JSONArray() }
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        o.put("kind", kind)
        o.put("symbol", name.trim().take(1).uppercase())
        arr.put(o)
        prefs(ctx).edit().putString("index", arr.toString()).apply()
        return id
    }

    fun delete(ctx: Context, id: String) {
        File(dir(ctx), "$id.html").delete()
        val arr = try { JSONArray(prefs(ctx).getString("index", "[]")) } catch (_: Throwable) { JSONArray() }
        val keep = JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") != id) keep.put(arr.getJSONObject(i))
        prefs(ctx).edit().putString("index", keep.toString()).apply()
        try {
            ctx.getSystemService(ShortcutManager::class.java)?.disableShortcuts(listOf(id))
        } catch (_: Throwable) {}
    }


    /** Wandelt als Text geschriebene Zeilenumbrüche (\\n) in echte um, wenn die KI den Code "escaped" ausgegeben hat. */
    fun unescapeIfNeeded(text: String): String {
        val escaped = Regex("\\\\n").findAll(text).count()
        val real = text.count { it == '\n' }
        if (escaped < 5 || real * 4 > escaped) return text
        return text.replace("\\r\\n", "\n")
            .replace("\\n", "\n")
            .replace("\\t", "  ")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("\\/", "/")
    }

    /** Repariert typische Fehler im Spiel-Code der kleinen KI. */
    fun repairCode(raw: String): String {
        var c = unescapeIfNeeded(raw).trim()
        // Sprachangabe vom Codeblock am Anfang entfernen ("html", "```html" ...)
        c = c.replace(Regex("^`{0,3}\\s*(html|svg|xml|javascript|js)\\b", RegexOption.IGNORE_CASE), "").trim()
        c = c.trim('`').trim().trim('"').trim()
        // Leere Schleifen-Zeilen am Ende kürzen
        c = c.replace(Regex("(\\s*\\n){4,}"), "\n\n")
        return c
    }

    /** Ob der Code wie eine echte Webseite / ein echtes Spiel aussieht. */
    fun looksRunnable(code: String): Boolean {
        val c = code.lowercase()
        val tags = Regex("<[a-z!/][^>]*>").findAll(c).count()
        return tags >= 3 && (c.contains("<script") || c.contains("<canvas") || c.contains("<body") ||
            c.contains("<div") || c.contains("<svg") || c.contains("<html"))
    }

    /** Baut ein Spiel aus einem fertigen Spiel-Motor und der Konfiguration der KI. */
    fun engineHtml(ctx: Context, engine: String, json: String): String {
        val tpl = ctx.assets.open("engines/$engine.html").bufferedReader().use { it.readText() }
        return tpl.replace("/*CFG*/null", JSONObject.quote(json).replace("</", "<\\/"))
    }

    /** Liefert Name und HTML zu einer ID (eingebaut oder gespeichert). */
    fun load(ctx: Context, id: String): Pair<String, String>? {
        BUILT_INS.firstOrNull { it.id == id }?.let { b ->
            val html = ctx.assets.open("games/" + b.file).bufferedReader().use { it.readText() }
            return b.name to html
        }
        val f = File(dir(ctx), "$id.html")
        if (!f.exists()) return null
        val name = list(ctx).firstOrNull { it.id == id }?.name ?: "NEXORA"
        return name to repairCode(f.readText())
    }

    fun symbolFor(ctx: Context, id: String): String =
        BUILT_INS.firstOrNull { it.id == id }?.symbol
            ?: list(ctx).firstOrNull { it.id == id }?.symbol
            ?: "N"

    /** Legt ein Symbol auf den Startbildschirm. Gibt false zurück, wenn der Launcher das nicht kann. */
    fun pinToHome(ctx: Context, id: String, name: String): Boolean {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false
        val intent = Intent(ctx, GameActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(GameActivity.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val info = ShortcutInfo.Builder(ctx, id)
            .setShortLabel(name.take(24))
            .setLongLabel(name.take(40))
            .setIcon(Icon.createWithBitmap(iconBitmap(symbolFor(ctx, id))))
            .setIntent(intent)
            .build()
        return try { sm.requestPinShortcut(info, null) } catch (_: Throwable) { false }
    }

    private fun iconBitmap(symbol: String): Bitmap {
        val s = 192
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.color = Color.parseColor("#F6F1E7")
        c.drawRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), 44f, 44f, bg)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG)
        ring.style = Paint.Style.STROKE
        ring.strokeWidth = 6f
        ring.color = Color.parseColor("#2A2723")
        c.drawRoundRect(RectF(10f, 10f, s - 10f, s - 10f), 36f, 36f, ring)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.color = Color.parseColor("#2A2723")
        tp.textAlign = Paint.Align.CENTER
        tp.textSize = if (symbol.length > 2) 54f else 96f
        tp.isFakeBoldText = true
        val y = s / 2f - (tp.descent() + tp.ascent()) / 2f
        c.drawText(symbol, s / 2f, y, tp)
        return bmp
    }
}
