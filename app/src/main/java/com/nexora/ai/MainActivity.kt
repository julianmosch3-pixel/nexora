package com.nexora.ai

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.text.Html
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import android.widget.Toast
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        // Offenes KI-Modell (Qwen 2.5, Apache-2.0-Lizenz), läuft komplett auf dem Handy.
        private const val MODEL_URL =
            "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/" +
                "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task?download=true"
        private const val MODEL_FILE = "nexora-brain.task"
        private const val MIN_MODEL_BYTES = 1_000_000_000L
        private const val NEEDED_SPACE = 2_200_000_000L
        private const val MAX_HISTORY_CHARS = 5000

        private const val SYSTEM_PROMPT =
            "Du bist NEXORA, ein kluger, freundlicher und hilfsbereiter KI-Assistent in einer Handy-App. " +
                "Du läufst komplett offline auf dem Handy des Nutzers. " +
                "Antworte auf Deutsch, außer der Nutzer schreibt in einer anderen Sprache. " +
                "Antworte klar, gut strukturiert und nicht zu lang. Nutze Markdown: **fett**, Listen mit -, " +
                "Tabellen im Format | A | B |, Code immer in Codeblöcken mit ```sprache. " +
                "Du hilfst beim Lernen, schreibst Code, Apps und Spiele als HTML, " +
                "zeichnest Bilder als SVG-Code und erstellst Tabellen. " +
                "Schreibe Code immer mit echten Zeilenumbrüchen, niemals als Text mit \\n. " +
                "Wenn du etwas nicht sicher weißt, sag das ehrlich. Lehne gefährliche oder illegale Anfragen höflich ab."

        private val INK = Color.parseColor("#2A2723")
        private val MUTE = Color.parseColor("#7A7266")
        private val LINE = Color.parseColor("#E4DCCD")
        private val PANEL = Color.parseColor("#FFFDF8")
        private val SOFT = Color.parseColor("#EFE7D8")
    }

    private enum class Mode(
        val label: String, val symbol: String, val sub: String,
        val hint: String, val prefix: String, val temp: Float, val makesCode: Boolean
    ) {
        CHAT("Chat", "✦", "Fragen aller Art", "Frag NEXORA etwas …", "", 0.7f, false),
        SPIEL(
            "Spiel", "▶", "Eigene Spiele bauen", "Beschreibe dein Spiel …",
            "Programmiere ein vollständig funktionierendes, schön gestaltetes Spiel als EINE HTML-Datei mit CSS und JavaScript " +
                "(keine externen Dateien). Pflicht: Startmenü mit Auswahl der Bot-Schwierigkeit Leicht, Mittel und Schwer, " +
                "die Tempo, Stärke und Reaktionszeit der Gegner verändert; Touch-Steuerung fürs Handy; Farbverläufe und Partikel; " +
                "Punktestand und Highscore in localStorage; Game-Over-Bildschirm mit Neustart. " +
                "Gib den kompletten Code in einem ```html Codeblock aus und danach ein bis zwei Sätze Anleitung. Spiel: ",
            0.3f, true
        ),
        PROMPT(
            "Game Prompts", "✎", "Riesige Prompts für dein Spiel", "Deine Spielidee, z. B. Zombie-Shooter …",
            "", 0.5f, false
        ),
        APP(
            "App", "▢", "Kleine Apps und Tools", "Welche App soll ich bauen?",
            "Programmiere eine kleine, vollständig funktionierende App als EINE HTML-Datei mit CSS und JavaScript, " +
                "modern und schön gestaltet, für das Handy optimiert, Daten in localStorage speichern. Gib den kompletten Code " +
                "in einem ```html Codeblock aus und danach ein bis zwei Sätze, wie man sie benutzt. App: ",
            0.4f, true
        ),
        BILD(
            "Bild", "◐", "Bilder zeichnen", "Was soll ich zeichnen?",
            "Zeichne ein farbiges, detailreiches Bild als SVG-Code mit viewBox=\"0 0 400 400\". Nutze Formen, Farbverläufe und " +
                "Schatten, damit das Motiv gut erkennbar ist. Gib NUR einen einzigen ```svg Codeblock aus, ohne Erklärung. Motiv: ",
            0.5f, true
        ),
        ANIMATION(
            "Animation", "≈", "Kleine Filme", "Was soll passieren?",
            "Erstelle eine kurze, schöne Animation wie ein kleines Video als EINE HTML-Datei mit CSS-Animationen oder Canvas. " +
                "Sie startet automatisch, läuft in Endlosschleife und füllt den Bildschirm. Gib NUR einen ```html Codeblock aus. Inhalt: ",
            0.5f, true
        ),
        TABELLE(
            "Tabelle", "▦", "Übersichtliche Tabellen", "Worüber soll die Tabelle sein?",
            "Erstelle eine übersichtliche Tabelle im Markdown-Format (| Spalte | Spalte |, mit Trennzeile |---|---|). " +
                "Schreib höchstens einen kurzen Satz davor. Thema: ",
            0.5f, false
        ),
        LERNEN(
            "Lernen", "✓", "Erklärungen mit Quiz", "Was möchtest du lernen?",
            "Erkläre mir das folgende Thema einfach und Schritt für Schritt mit einem Beispiel. " +
                "Stelle mir danach 3 kurze Quizfragen (Lösungen ganz unten). Thema: ",
            0.6f, false
        )
    }

    private sealed class Seg {
        class Text(val text: String) : Seg()
        class Code(val lang: String, val code: String) : Seg()
        class Table(val rows: List<List<String>>) : Seg()
    }

    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("nexora", Context.MODE_PRIVATE) }
    private val modelFile by lazy { File(getExternalFilesDir(null) ?: filesDir, MODEL_FILE) }
    private val dp by lazy { resources.displayMetrics.density }

    private var llm: LlmInference? = null
    private var busy = false
    private var polling = false
    private var mode = Mode.CHAT
    private var lastUserText = ""
    private val history = mutableListOf<Pair<String, String>>()
    private val modeViews = mutableListOf<TextView>()

    private lateinit var setup: View
    private lateinit var chatScroll: ScrollView
    private lateinit var chat: LinearLayout
    private lateinit var inputArea: View
    private lateinit var modes: LinearLayout
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var newChat: Button
    private lateinit var download: Button
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setup = findViewById(R.id.setup)
        chatScroll = findViewById(R.id.chatScroll)
        chat = findViewById(R.id.chat)
        inputArea = findViewById(R.id.inputArea)
        modes = findViewById(R.id.modes)
        input = findViewById(R.id.input)
        send = findViewById(R.id.send)
        newChat = findViewById(R.id.newChat)
        download = findViewById(R.id.download)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)

        download.setOnClickListener { startDownload() }
        send.setOnClickListener { sendMessage() }
        newChat.setOnClickListener { resetChat() }
        findViewById<View>(R.id.myGames).setOnClickListener { showMyGames() }
        buildModes()

        checkModel()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        polling = false
        worker.execute {
            try { llm?.close() } catch (_: Throwable) {}
            llm = null
        }
        worker.shutdown()
        super.onDestroy()
    }

    private fun px(v: Int) = (v * dp).toInt()

    private fun box(fill: Int, stroke: Int = 0, radius: Int = 14): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = radius * dp
        if (stroke != 0) g.setStroke(px(1), stroke)
        return g
    }

    private fun wrapLp(top: Int = 0, end: Int = 0): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = px(top)
        lp.marginEnd = px(end)
        return lp
    }

    private fun fullLp(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = px(top)
        lp.bottomMargin = px(bottom)
        return lp
    }

    // ---------- Modus-Auswahl ----------

    private fun buildModes() {
        for (m in Mode.values()) {
            val tv = TextView(this)
            tv.text = m.symbol + "  " + m.label
            tv.textSize = 14f
            tv.gravity = Gravity.CENTER
            tv.setPadding(px(15), px(8), px(15), px(8))
            tv.minHeight = px(38)
            tv.setOnClickListener { selectMode(m) }
            modes.addView(tv, wrapLp(0, 8))
            modeViews.add(tv)
        }
        selectMode(Mode.CHAT)
    }

    private fun selectMode(m: Mode) {
        mode = m
        input.hint = m.hint
        Mode.values().forEachIndexed { i, each ->
            val tv = modeViews[i]
            if (each == m) {
                tv.background = box(INK, 0, 19)
                tv.setTextColor(PANEL)
            } else {
                tv.background = box(PANEL, LINE, 19)
                tv.setTextColor(INK)
            }
        }
    }

    // ---------- KI-Gehirn laden ----------

    private fun checkModel() {
        val done = prefs.getBoolean("model_ready", false)
        if (done && modelFile.exists() && modelFile.length() > MIN_MODEL_BYTES) {
            loadModel()
            return
        }
        if (prefs.getLong("download_id", -1L) != -1L) {
            download.isEnabled = false
            progress.visibility = View.VISIBLE
            pollDownload()
        }
    }

    private fun startDownload() {
        val dir = modelFile.parentFile ?: filesDir
        val free = try { StatFs(dir.path).availableBytes } catch (_: Throwable) { Long.MAX_VALUE }
        if (free < NEEDED_SPACE) {
            status.text = "Zu wenig Speicher frei. NEXORA braucht ca. 2 GB freien Platz."
            return
        }
        if (modelFile.exists()) modelFile.delete()

        val request = DownloadManager.Request(Uri.parse(MODEL_URL))
            .setTitle("NEXORA KI-Gehirn")
            .setDescription("Wird einmalig heruntergeladen (ca. 1,6 GB)")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(this, null, MODEL_FILE)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)

        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = dm.enqueue(request)
        prefs.edit().putLong("download_id", id).putBoolean("model_ready", false).apply()

        download.isEnabled = false
        progress.visibility = View.VISIBLE
        progress.progress = 0
        status.text = "Download startet …"
        pollDownload()
    }

    private fun pollDownload() {
        if (polling) return
        polling = true
        ui.post(object : Runnable {
            override fun run() {
                if (!polling) return
                val id = prefs.getLong("download_id", -1L)
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val cursor = dm.query(DownloadManager.Query().setFilterById(id))
                if (cursor == null || !cursor.moveToFirst()) {
                    cursor?.close()
                    polling = false
                    downloadFailed("Download wurde abgebrochen.")
                    return
                }
                val st = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val got = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                cursor.close()

                when (st) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        polling = false
                        prefs.edit().putBoolean("model_ready", true).remove("download_id").apply()
                        progress.progress = 1000
                        loadModel()
                        return
                    }
                    DownloadManager.STATUS_FAILED -> {
                        polling = false
                        downloadFailed("Download fehlgeschlagen (Code $reason). Prüfe Internet und Speicher.")
                        return
                    }
                    DownloadManager.STATUS_PAUSED -> status.text = "Pausiert, wartet auf Internet/WLAN …"
                    else -> {
                        val mbGot = got / 1_000_000
                        if (total > 0) {
                            progress.progress = ((got * 1000) / total).toInt()
                            status.text = "Lade KI-Gehirn: $mbGot von ${total / 1_000_000} MB"
                        } else {
                            status.text = "Lade KI-Gehirn: $mbGot MB"
                        }
                    }
                }
                ui.postDelayed(this, 1000)
            }
        })
    }

    private fun downloadFailed(msg: String) {
        prefs.edit().remove("download_id").putBoolean("model_ready", false).apply()
        if (modelFile.exists()) modelFile.delete()
        progress.visibility = View.GONE
        download.isEnabled = true
        download.text = "Erneut versuchen"
        status.text = msg
    }

    private fun loadModel() {
        setup.visibility = View.VISIBLE
        download.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = true
        status.text = "NEXORA wacht auf … (das dauert ein paar Sekunden)"

        worker.execute {
            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(4096)
                    .build()
                llm = LlmInference.createFromOptions(applicationContext, options)
                ui.post { showChat() }
            } catch (t: Throwable) {
                ui.post {
                    progress.visibility = View.GONE
                    download.visibility = View.VISIBLE
                    download.isEnabled = true
                    download.text = "KI-Gehirn neu herunterladen"
                    status.text = "NEXORA konnte nicht starten: ${t.message ?: t.javaClass.simpleName}\n" +
                        "Dein Handy braucht mindestens ca. 4 GB Arbeitsspeicher."
                    prefs.edit().putBoolean("model_ready", false).apply()
                }
            }
        }
    }

    private fun showChat() {
        setup.visibility = View.GONE
        chatScroll.visibility = View.VISIBLE
        inputArea.visibility = View.VISIBLE
        newChat.visibility = View.VISIBLE
        if (chat.childCount == 0) chat.addView(welcomeView(), fullLp(0, 8))
    }

    // ---------- Startseite ----------

    private fun welcomeView(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(px(4), px(18), px(4), px(4))

        val small = TextView(this)
        small.text = "Offline auf deinem Handy  ·  privat  ·  kostenlos"
        small.textSize = 12.5f
        small.setTextColor(MUTE)
        root.addView(small)

        val title = TextView(this)
        title.text = "Was bauen wir heute?"
        title.textSize = 31f
        title.typeface = Typeface.SERIF
        title.setTextColor(INK)
        title.setLineSpacing(0f, 1.05f)
        root.addView(title, fullLp(6, 18))

        val list = Mode.values().toList()
        var i = 0
        while (i < list.size) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (k in 0..1) {
                val idx = i + k
                if (idx < list.size) {
                    val card = modeCard(list[idx])
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    if (k == 0) lp.marginEnd = px(5) else lp.marginStart = px(5)
                    row.addView(card, lp)
                } else {
                    row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                }
            }
            root.addView(row, fullLp(0, 10))
            i += 2
        }
        return root
    }

    private fun modeCard(m: Mode): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = box(PANEL, LINE, 20)
        card.setPadding(px(14), px(14), px(14), px(14))
        card.isClickable = true

        val strong = m == Mode.PROMPT || m == Mode.SPIEL
        val sym = TextView(this)
        sym.text = m.symbol
        sym.textSize = 17f
        sym.gravity = Gravity.CENTER
        sym.setTextColor(if (strong) PANEL else INK)
        sym.background = box(if (strong) INK else SOFT, 0, 18)
        card.addView(sym, LinearLayout.LayoutParams(px(36), px(36)))

        val t = TextView(this)
        t.text = m.label
        t.textSize = 16f
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        t.setTextColor(INK)
        card.addView(t, wrapLp(12))

        val s = TextView(this)
        s.text = m.sub
        s.textSize = 13f
        s.setTextColor(MUTE)
        card.addView(s, wrapLp(2))

        card.setOnClickListener {
            selectMode(m)
            input.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
        return card
    }

    // ---------- Chat ----------

    private fun sendMessage() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || busy) return
        input.setText("")
        hideKeyboard()
        lastUserText = text
        val usedMode = mode
        val shown = if (usedMode == Mode.CHAT) text else usedMode.label + ": " + text
        addUserBubble(shown)

        if (usedMode == Mode.PROMPT) {
            showGamePrompt(text)
            return
        }
        runModel(usedMode.prefix + text, usedMode)
    }

    private fun runModel(userContent: String, usedMode: Mode) {
        val engine = llm ?: return
        busy = true
        send.isEnabled = false
        history.add("user" to userContent)

        val holder = addAiContainer()
        val live = plainText("NEXORA denkt nach …")
        live.setTextColor(MUTE)
        holder.addView(live)
        // Beim Bauen von Code den ganzen Platz für die Antwort nutzen.
        val prompt = buildPrompt(onlyLast = usedMode.makesCode)

        worker.execute {
            val sb = StringBuilder()
            var session: LlmInferenceSession? = null
            try {
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTopK(40)
                    .setTemperature(usedMode.temp)
                    .build()
                session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
                session.addQueryChunk(prompt)
                var stopped = false
                val s2: Any = session!!
                val future = session.generateResponseAsync { partial, _ ->
                    if (stopped) return@generateResponseAsync
                    sb.append(partial)
                    if (isLooping(sb)) {
                        stopped = true
                        // Schleife erkannt: Generierung abbrechen (falls die Bibliothek es kann).
                        try { s2.javaClass.getMethod("cancelGenerateResponseAsync").invoke(s2) } catch (_: Throwable) {}
                    }
                    val now = clean(sb.toString())
                    ui.post {
                        if (now.isNotEmpty()) {
                            live.setTextColor(INK)
                            live.text = now
                        }
                        scrollDown()
                    }
                }
                try { future.get() } catch (e: Throwable) { if (!stopped) throw e }
                val final = clean(trimLoop(sb.toString()))
                ui.post {
                    if (final.isEmpty()) {
                        live.text = "(Keine Antwort, versuch es bitte anders formuliert.)"
                    } else {
                        renderAnswer(holder, final, usedMode)
                    }
                    history.add("assistant" to final)
                    finishTurn()
                }
            } catch (t: Throwable) {
                ui.post {
                    if (history.isNotEmpty() && history.last().first == "user") history.removeAt(history.size - 1)
                    live.setTextColor(INK)
                    live.text = "Da ist etwas schiefgelaufen: ${t.message ?: t.javaClass.simpleName}\n" +
                        "Tipp: Tippe oben auf „Neu“ und versuch es nochmal."
                    finishTurn()
                }
            } finally {
                try { session?.close() } catch (_: Throwable) {}
            }
        }
    }

    private fun finishTurn() {
        busy = false
        send.isEnabled = true
        scrollDown()
    }

    private fun buildPrompt(onlyLast: Boolean): String {
        val turns = ArrayList<Pair<String, String>>()
        if (onlyLast && history.isNotEmpty()) {
            turns.add(history.last())
        } else {
            var chars = 0
            for (i in history.indices.reversed()) {
                val t = history[i]
                chars += t.second.length
                if (chars > MAX_HISTORY_CHARS && turns.isNotEmpty()) break
                turns.add(0, t)
            }
        }
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(SYSTEM_PROMPT).append("<|im_end|>\n")
        for ((role, text) in turns) {
            val t = if (text.length > MAX_HISTORY_CHARS) text.takeLast(MAX_HISTORY_CHARS) else text
            sb.append("<|im_start|>").append(role).append("\n").append(t).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    private fun clean(s: String): String =
        s.replace("<|im_end|>", "")
            .replace("<|im_start|>", "")
            .replace("<|endoftext|>", "")
            .trim()

    private fun resetChat() {
        if (busy) return
        history.clear()
        chat.removeAllViews()
        selectMode(Mode.CHAT)
        showChat()
    }

    // ---------- Game Prompts ----------

    private fun showGamePrompt(idea: String) {
        val genre = PromptForge.detect(idea)
        val full = PromptForge.build(idea)
        val words = full.split(Regex("\\s+")).size

        val holder = addAiContainer()
        holder.addView(plainText(markdown(
            "**Dein Game Prompt · " + genre + "**\n" +
                "Ein ausführlicher Bauplan mit Gameplay, Bot-Schwierigkeit, Menüs, Grafik, Sound und Speichern."
        )), fullLp(0, 0))

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = box(PANEL, LINE, 18)
        card.setPadding(px(16), px(14), px(16), px(14))

        val meta = TextView(this)
        meta.text = "ca. $words Wörter"
        meta.textSize = 12f
        meta.setTextColor(MUTE)
        card.addView(meta)

        val body = TextView(this)
        body.text = full
        body.textSize = 14f
        body.setTextColor(INK)
        body.setLineSpacing(3 * dp, 1f)
        body.setTextIsSelectable(true)
        body.maxLines = 12
        body.ellipsize = TextUtils.TruncateAt.END
        card.addView(body, fullLp(8, 0))

        val more = TextView(this)
        more.text = "Ganzen Prompt zeigen"
        more.textSize = 14f
        more.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        more.setTextColor(INK)
        more.setPadding(0, px(10), 0, px(2))
        more.setOnClickListener {
            val open = body.maxLines == Int.MAX_VALUE
            body.maxLines = if (open) 12 else Int.MAX_VALUE
            more.text = if (open) "Ganzen Prompt zeigen" else "Weniger zeigen"
        }
        card.addView(more)
        holder.addView(card, fullLp(10, 0))

        holder.addView(buttonRow(
            smallButton("Prompt kopieren", true) { copy(full) },
            smallButton("Mit NEXORA bauen", false) { buildFromPrompt(idea) }
        ))

        val tip = TextView(this)
        tip.text = "Tipp: Große Spiele wie Shooter, Tycoons oder Simulatoren gelingen mit großen KIs am besten. " +
            "Den fertigen Code holst du über „Meine Spiele“ → „Code einfügen“ in NEXORA, dort kannst du ihn spielen, " +
            "speichern und auf den Startbildschirm legen."
        tip.textSize = 13f
        tip.setTextColor(MUTE)
        tip.setLineSpacing(2 * dp, 1f)
        holder.addView(tip, fullLp(10, 0))
        scrollDown()
    }

    private fun buildFromPrompt(idea: String) {
        if (busy || llm == null) return
        selectMode(Mode.SPIEL)
        addUserBubble("Spiel: " + idea)
        lastUserText = idea
        // Kompakte Fassung, damit die kleine Handy-KI genug Platz für den Code hat.
        val genre = PromptForge.detect(idea)
        runModel(
            Mode.SPIEL.prefix + idea + " (Genre: " + genre + "). Mach es so cool und umfangreich wie möglich.",
            Mode.SPIEL
        )
    }

    // ---------- Darstellung ----------

    private fun addUserBubble(text: String) {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 16f
        tv.setTextIsSelectable(true)
        tv.setLineSpacing(3 * dp, 1f)
        tv.setTextColor(PANEL)
        tv.setPadding(px(16), px(11), px(16), px(11))
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.8).toInt()
        tv.background = box(INK, 0, 20)
        val lp = wrapLp(14)
        lp.gravity = Gravity.END
        chat.addView(tv, lp)
        scrollDown()
    }

    private fun addAiContainer(): LinearLayout {
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.setPadding(0, px(14), 0, px(4))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.nexora_logo_round)
        head.addView(logo, LinearLayout.LayoutParams(px(20), px(20)))
        val name = TextView(this)
        name.text = "NEXORA"
        name.textSize = 12f
        name.letterSpacing = 0.12f
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        name.setTextColor(MUTE)
        val nlp = wrapLp()
        nlp.marginStart = px(8)
        head.addView(name, nlp)
        holder.addView(head, fullLp(0, 6))

        chat.addView(holder, fullLp())
        scrollDown()
        return holder
    }

    private fun plainText(text: CharSequence): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 16f
        tv.setTextColor(INK)
        tv.setLineSpacing(4 * dp, 1f)
        tv.setTextIsSelectable(true)
        return tv
    }

    private fun renderAnswer(holder: LinearLayout, answer: String, usedMode: Mode) {
        // Kopfzeile (Logo + Name) behalten, Rest neu aufbauen.
        while (holder.childCount > 1) holder.removeViewAt(1)
        for (seg in parse(answer)) {
            val v: View = when (seg) {
                is Seg.Text -> plainText(markdown(seg.text))
                is Seg.Table -> tableView(seg.rows)
                is Seg.Code -> codeView(seg.lang, seg.code, usedMode)
            }
            holder.addView(v, fullLp(4, 4))
        }
        scrollDown()
    }

    /** Erkennt, ob die KI sich in einer Schleife wiederholt. */
    private fun isLooping(sb: StringBuilder): Boolean {
        if (sb.length < 400) return false
        val tail = sb.substring(sb.length - 280)
        if (tail.toSet().size <= 5) return true
        val unit = tail.takeLast(40)
        return tail.windowed(40, 40).count { it == unit } >= 6
    }

    /** Schneidet sich wiederholenden Müll am Ende ab. */
    private fun trimLoop(s: String): String {
        var t = s
        val m = Regex("((\\\\n|\\s){20,})$").find(t)
        if (m != null) t = t.substring(0, m.range.first)
        return t
    }

    private fun parse(raw: String): List<Seg> {
        var answer = GameStore.unescapeIfNeeded(raw)
        // Falls das Modell SVG/HTML ohne Codeblock schreibt, selbst einpacken.
        if (!answer.contains("```")) {
            val svgStart = answer.indexOf("<svg", ignoreCase = true)
            val svgEnd = answer.lastIndexOf("</svg>", ignoreCase = true)
            var htmlStart = answer.indexOf("<!doctype", ignoreCase = true)
            if (htmlStart < 0) htmlStart = answer.indexOf("<html", ignoreCase = true)
            val htmlEnd = answer.lastIndexOf("</html>", ignoreCase = true)
            if (htmlStart >= 0 && htmlEnd > htmlStart) {
                answer = answer.substring(0, htmlStart) + "```html\n" +
                    answer.substring(htmlStart, htmlEnd + 7) + "\n```" + answer.substring(htmlEnd + 7)
            } else if (svgStart >= 0 && svgEnd > svgStart) {
                answer = answer.substring(0, svgStart) + "```svg\n" +
                    answer.substring(svgStart, svgEnd + 6) + "\n```" + answer.substring(svgEnd + 6)
            }
        }
        val segs = ArrayList<Seg>()
        val parts = answer.split("```")
        parts.forEachIndexed { i, p ->
            if (i % 2 == 1) {
                val nl = p.indexOf('\n')
                var lang = if (nl >= 0) p.substring(0, nl).trim().lowercase() else ""
                var code = if (nl >= 0) p.substring(nl + 1) else p
                if (lang.length > 12 || lang.contains("<")) {
                    code = p
                    lang = ""
                }
                val m = Regex("^\\s*(html|svg|xml)\\b", RegexOption.IGNORE_CASE).find(code)
                if (m != null && lang.isEmpty()) {
                    lang = m.groupValues[1].lowercase()
                    code = code.substring(m.range.last + 1)
                }
                code = GameStore.repairCode(code)
                if (code.isNotBlank()) segs.add(Seg.Code(lang, code.trimEnd()))
            } else {
                parseText(p, segs)
            }
        }
        return segs
    }

    private fun parseText(p: String, segs: MutableList<Seg>) {
        val buf = StringBuilder()
        val rows = ArrayList<List<String>>()
        fun flushText() {
            if (buf.isNotBlank()) segs.add(Seg.Text(buf.toString().trim()))
            buf.setLength(0)
        }
        fun flushTable() {
            if (rows.isNotEmpty()) segs.add(Seg.Table(ArrayList(rows)))
            rows.clear()
        }
        for (line in p.lines()) {
            val t = line.trim()
            if (t.startsWith("|") && t.count { it == '|' } >= 2) {
                flushText()
                if (t.replace(Regex("[|:\\-\\s]"), "").isEmpty()) continue
                rows.add(t.trim('|').split("|").map { it.trim() })
            } else {
                flushTable()
                buf.append(line).append('\n')
            }
        }
        flushText()
        flushTable()
    }

    private fun inlineMd(s: String): String {
        var l = TextUtils.htmlEncode(s)
        l = Regex("\\*\\*(.+?)\\*\\*").replace(l) { "<b>" + it.groupValues[1] + "</b>" }
        l = Regex("`([^`]+)`").replace(l) { "<tt>" + it.groupValues[1] + "</tt>" }
        return l
    }

    private fun markdown(src: String): CharSequence {
        val out = StringBuilder()
        val heading = Regex("^#{1,6}\\s+(.*)")
        val bullet = Regex("^\\s*[-*•]\\s+")
        for (raw in src.lines()) {
            val h = heading.find(raw)
            val line = when {
                h != null -> "<b><big>" + inlineMd(h.groupValues[1]) + "</big></b>"
                bullet.containsMatchIn(raw) -> "&#8226; " + inlineMd(raw.replaceFirst(bullet, ""))
                else -> inlineMd(raw)
            }
            out.append(line).append("<br>")
        }
        return Html.fromHtml(out.toString(), Html.FROM_HTML_MODE_COMPACT).trim()
    }

    private fun tableView(rows: List<List<String>>): View {
        val scroll = HorizontalScrollView(this)
        val table = TableLayout(this)
        table.background = box(PANEL, LINE, 12)
        table.setPadding(px(1), px(1), px(1), px(1))
        rows.forEachIndexed { r, cells ->
            val row = TableRow(this)
            for (c in cells) {
                val tv = TextView(this)
                tv.text = Html.fromHtml(inlineMd(c), Html.FROM_HTML_MODE_COMPACT)
                tv.textSize = 14f
                tv.setTextColor(INK)
                tv.setPadding(px(12), px(9), px(12), px(9))
                tv.maxWidth = px(220)
                if (r == 0) tv.setTypeface(tv.typeface, Typeface.BOLD)
                val g = GradientDrawable()
                g.setColor(if (r == 0) SOFT else PANEL)
                g.setStroke(px(1), LINE)
                tv.background = g
                row.addView(tv)
            }
            table.addView(row)
        }
        scroll.addView(table)
        return scroll
    }

    private fun isSvg(lang: String, code: String) =
        lang == "svg" || (code.contains("<svg", true) && !code.contains("<script", true) && !code.contains("<body", true))

    private fun isHtml(lang: String, code: String) =
        lang == "html" || code.contains("<html", true) || code.contains("<!doctype", true) || code.contains("<body", true)

    private fun smallButton(label: String, dark: Boolean, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 14f
        b.gravity = Gravity.CENTER
        b.minHeight = px(42)
        b.setPadding(px(16), px(8), px(16), px(8))
        b.setTextColor(if (dark) PANEL else INK)
        b.background = if (dark) box(INK, 0, 21) else box(PANEL, LINE, 21)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun buttonRow(vararg buttons: View): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (b in buttons) row.addView(b, wrapLp(8, 8))
        return row
    }

    private fun codeView(lang: String, code: String, usedMode: Mode): View {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL

        val codeBox = HorizontalScrollView(this)
        val codeText = TextView(this)
        codeText.text = code
        codeText.typeface = Typeface.MONOSPACE
        codeText.textSize = 12.5f
        codeText.setTextColor(INK)
        codeText.setTextIsSelectable(true)
        codeText.setPadding(px(12), px(10), px(12), px(10))
        codeBox.addView(codeText)
        codeBox.background = box(SOFT, LINE, 12)

        val copy = smallButton("Code kopieren", false) { copy(code) }

        when {
            isSvg(lang, code) -> {
                val page = svgPage(code)
                val web = WebView(this)
                web.settings.javaScriptEnabled = false
                web.setBackgroundColor(Color.WHITE)
                web.isVerticalScrollBarEnabled = false
                web.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
                val frame = LinearLayout(this)
                frame.background = box(Color.WHITE, LINE, 18)
                frame.setPadding(px(6), px(6), px(6), px(6))
                frame.addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(300)))
                wrap.addView(frame)
                wrap.addView(buttonRow(smallButton("Groß ansehen", true) { openViewer(page, "Bild") }, saveButton(page, "Bild")))
                wrap.addView(buttonRow(copy))
            }
            (isHtml(lang, code) || lang == "html") && !GameStore.looksRunnable(code) -> {
                val warn = TextView(this)
                warn.text = "Hier ist beim Schreiben etwas schiefgegangen: Die KI hat keinen funktionierenden Code erzeugt. " +
                    "Versuch es nochmal, vielleicht etwas einfacher beschrieben. Für große Spiele nimm „Game Prompts“."
                warn.textSize = 14f
                warn.setTextColor(INK)
                warn.setPadding(px(16), px(14), px(16), px(14))
                warn.background = box(SOFT, LINE, 18)
                wrap.addView(warn)
            }
            isHtml(lang, code) -> {
                val kind = when (usedMode) { Mode.APP -> "App"; Mode.ANIMATION -> "Animation"; else -> "Spiel" }
                val card = LinearLayout(this)
                card.orientation = LinearLayout.VERTICAL
                card.background = box(PANEL, LINE, 18)
                card.setPadding(px(16), px(14), px(16), px(14))
                val t1 = TextView(this)
                t1.text = "$kind ist fertig"
                t1.textSize = 17f
                t1.typeface = Typeface.SERIF
                t1.setTextColor(INK)
                card.addView(t1)
                val t2 = TextView(this)
                t2.text = "Tippe auf Starten zum Ausprobieren. Gefällt es dir, speichere es und leg es auf den Startbildschirm."
                t2.textSize = 13f
                t2.setTextColor(MUTE)
                card.addView(t2, wrapLp(4))
                wrap.addView(card)
                codeBox.visibility = View.GONE
                val toggle = smallButton("Code zeigen", false) {}
                toggle.setOnClickListener {
                    val showing = codeBox.visibility == View.VISIBLE
                    codeBox.visibility = if (showing) View.GONE else View.VISIBLE
                    toggle.text = if (showing) "Code zeigen" else "Code verstecken"
                }
                wrap.addView(buttonRow(smallButton("▶ Starten", true) { openViewer(code, kind) }, saveButton(code, kind)))
                wrap.addView(buttonRow(toggle, copy))
                wrap.addView(codeBox, fullLp(8, 0))
            }
            else -> {
                wrap.addView(codeBox)
                wrap.addView(buttonRow(copy))
            }
        }
        return wrap
    }

    private fun svgPage(svg: String): String =
        "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>" +
            "<style>html,body{margin:0;height:100%;background:#fff;display:flex;align-items:center;" +
            "justify-content:center}svg{width:100%;height:100%;max-width:100%;max-height:100%}</style>" +
            "</head><body>" + svg + "</body></html>"

    // ---------- Spielen, Speichern, Startbildschirm ----------

    private fun openViewer(html: String, title: String) {
        try {
            val f = File(cacheDir, "vorschau.html")
            f.writeText(html)
            startActivity(
                Intent(this, GameActivity::class.java)
                    .putExtra(GameActivity.EXTRA_PATH, f.absolutePath)
                    .putExtra(GameActivity.EXTRA_TITLE, title)
            )
        } catch (t: Throwable) {
            Toast.makeText(this, "Konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSaved(id: String) {
        startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.EXTRA_ID, id))
    }

    private fun pin(id: String, name: String) {
        if (GameStore.pinToHome(this, id, name)) {
            Toast.makeText(this, "Bestätige, um „$name“ auf den Startbildschirm zu legen", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Dein Startbildschirm erlaubt das leider nicht", Toast.LENGTH_LONG).show()
        }
    }

    private fun defaultName(kind: String): String {
        val t = lastUserText.trim().replace(Regex("\\s+"), " ")
        return if (t.isEmpty()) kind else t.replaceFirstChar { it.uppercase() }.take(28)
    }

    private fun dialogBuilder() = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)

    /** Fragt nach einem Namen und speichert. */
    private fun askSave(html: String, kind: String, after: (String, String) -> Unit) {
        val field = EditText(this)
        field.setText(defaultName(kind))
        field.setSelectAllOnFocus(true)
        field.setTextColor(INK)
        val pad = LinearLayout(this)
        pad.setPadding(px(22), px(8), px(22), 0)
        pad.addView(field, fullLp())
        dialogBuilder()
            .setTitle("$kind speichern")
            .setMessage("Wie soll es heißen?")
            .setView(pad)
            .setPositiveButton("Speichern") { _, _ ->
                val name = field.text.toString().trim().ifEmpty { kind }
                val id = GameStore.save(this, name, kind, html)
                after(id, name)
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun saveButton(html: String, kind: String): TextView {
        val b = smallButton("Speichern", false) {}
        b.setOnClickListener {
            askSave(html, kind) { id, name ->
                b.text = "Gespeichert ✓"
                b.isEnabled = false
                val parent = b.parent as? LinearLayout
                parent?.addView(smallButton("Auf Startbildschirm", false) { pin(id, name) }, wrapLp(8, 8))
                Toast.makeText(this, "Unter „Meine Spiele“ gespeichert", Toast.LENGTH_SHORT).show()
            }
        }
        return b
    }

    private fun extractCode(raw: String): String {
        val t = raw.trim()
        val start = t.indexOf("```")
        if (start >= 0) {
            val nl = t.indexOf('\n', start)
            val end = t.indexOf("```", if (nl >= 0) nl else start + 3)
            if (nl >= 0 && end > nl) return t.substring(nl + 1, end).trim()
        }
        return t
    }

    private fun showPasteCode() {
        val field = EditText(this)
        field.hint = "Hier den HTML-Code deines Spiels einfügen …"
        field.typeface = Typeface.MONOSPACE
        field.textSize = 12f
        field.setTextColor(INK)
        field.gravity = Gravity.TOP
        field.minLines = 8
        field.maxLines = 12
        field.background = box(SOFT, LINE, 12)
        field.setPadding(px(12), px(10), px(12), px(10))

        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL
        wrap.setPadding(px(22), px(6), px(22), 0)
        val paste = smallButton("Aus Zwischenablage einfügen", false) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                field.setText(clip.getItemAt(0).coerceToText(this).toString())
            } else {
                Toast.makeText(this, "Zwischenablage ist leer", Toast.LENGTH_SHORT).show()
            }
        }
        wrap.addView(paste, wrapLp(0))
        wrap.addView(field, fullLp(10, 0))

        dialogBuilder()
            .setTitle("Code einfügen")
            .setMessage("Füge den fertigen Code ein, z. B. von einer großen KI mit deinem Game Prompt.")
            .setView(wrap)
            .setPositiveButton("Speichern") { _, _ ->
                val code = extractCode(field.text.toString())
                if (code.isNotBlank()) {
                    lastUserText = ""
                    askSave(code, "Spiel") { id, name ->
                        Toast.makeText(this, "„$name“ gespeichert", Toast.LENGTH_SHORT).show()
                        openSaved(id)
                    }
                }
            }
            .setNeutralButton("Nur starten") { _, _ ->
                val code = extractCode(field.text.toString())
                if (code.isNotBlank()) openViewer(code, "Eigenes Spiel")
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showMyGames() {
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(px(18), px(6), px(18), px(12))
        val scroll = ScrollView(this)
        scroll.addView(list)
        val dialog = dialogBuilder()
            .setTitle("Meine Spiele")
            .setView(scroll)
            .setNegativeButton("Schließen", null)
            .create()

        list.addView(smallButton("+  Code einfügen", true) {
            dialog.dismiss()
            showPasteCode()
        }, wrapLp(4))

        val saved = GameStore.list(this)
        if (saved.isEmpty()) {
            val e = TextView(this)
            e.text = "Noch nichts gespeichert.\n\nLass NEXORA ein Spiel, eine App oder ein Bild bauen und tippe auf „Speichern“, " +
                "oder füge oben fertigen Code ein."
            e.textSize = 14f
            e.setTextColor(MUTE)
            e.setLineSpacing(2 * dp, 1f)
            list.addView(e, fullLp(16, 0))
        }
        for (g in saved.reversed()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.VERTICAL
            row.background = box(PANEL, LINE, 16)
            row.setPadding(px(14), px(12), px(14), px(12))
            val tv = TextView(this)
            tv.text = g.name
            tv.textSize = 16f
            tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            tv.setTextColor(INK)
            row.addView(tv)
            val s2 = TextView(this)
            s2.text = g.kind
            s2.textSize = 12f
            s2.setTextColor(MUTE)
            row.addView(s2)
            row.addView(buttonRow(
                smallButton("▶ Spielen", true) { dialog.dismiss(); openSaved(g.id) },
                smallButton("Startbildschirm", false) { pin(g.id, g.name) }
            ))
            row.addView(buttonRow(
                smallButton("Löschen", false) {
                    dialogBuilder()
                        .setMessage("„${g.name}“ wirklich löschen?")
                        .setPositiveButton("Löschen") { _, _ ->
                            GameStore.delete(this, g.id)
                            dialog.dismiss()
                            showMyGames()
                        }
                        .setNegativeButton("Abbrechen", null)
                        .show()
                }
            ))
            list.addView(row, fullLp(10, 0))
        }
        dialog.show()
    }

    private fun copy(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NEXORA", text))
        Toast.makeText(this, "Kopiert", Toast.LENGTH_SHORT).show()
    }

    private fun scrollDown() {
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
    }
}
