package com.nexora.ai

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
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
        private const val MAX_HISTORY_CHARS = 6000

        private const val SYSTEM_PROMPT =
            "Du bist NEXORA, ein kluger, freundlicher und hilfsbereiter KI-Assistent in einer Handy-App. " +
                "Du läufst komplett offline auf dem Handy des Nutzers. " +
                "Antworte auf Deutsch, außer der Nutzer schreibt in einer anderen Sprache. " +
                "Antworte klar, gut strukturiert und nicht zu lang. " +
                "Du hilfst beim Lernen (erkläre Schritt für Schritt und stelle auf Wunsch Übungsfragen), " +
                "schreibst Code und kleine Apps, hilfst bei Texten, Ideen und allen Fragen. " +
                "Bei Hausaufgaben erklärst du den Lösungsweg. Wenn du etwas nicht sicher weißt, sag das ehrlich. " +
                "Lehne gefährliche oder illegale Anfragen höflich ab."
    }

    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("nexora", Context.MODE_PRIVATE) }
    private val modelFile by lazy { File(getExternalFilesDir(null) ?: filesDir, MODEL_FILE) }

    private var llm: LlmInference? = null
    private var busy = false
    private var polling = false
    private val history = mutableListOf<Pair<String, String>>()

    private lateinit var setup: View
    private lateinit var chatScroll: ScrollView
    private lateinit var chat: LinearLayout
    private lateinit var inputRow: View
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
        inputRow = findViewById(R.id.inputRow)
        input = findViewById(R.id.input)
        send = findViewById(R.id.send)
        newChat = findViewById(R.id.newChat)
        download = findViewById(R.id.download)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)

        download.setOnClickListener { startDownload() }
        send.setOnClickListener { sendMessage() }
        newChat.setOnClickListener { resetChat() }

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
                    DownloadManager.STATUS_PAUSED -> status.text = "Pausiert – wartet auf Internet/WLAN …"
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
        status.text = "NEXORA wacht auf … (das dauert beim Start ein paar Sekunden)"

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
        inputRow.visibility = View.VISIBLE
        newChat.visibility = View.VISIBLE
        if (chat.childCount == 0) {
            addBubble(
                "Hallo, ich bin NEXORA! 👋\nIch laufe komplett auf deinem Handy. Frag mich alles – " +
                    "ich helfe beim Lernen, schreibe Code und Texte und beantworte deine Fragen.",
                fromUser = false
            )
        }
    }

    // ---------- Chat ----------

    private fun sendMessage() {
        val text = input.text.toString().trim()
        val engine = llm
        if (text.isEmpty() || busy || engine == null) return

        busy = true
        send.isEnabled = false
        input.setText("")
        hideKeyboard()
        addBubble(text, fromUser = true)
        history.add("user" to text)
        val answer = addBubble("…", fromUser = false)
        val prompt = buildPrompt()

        worker.execute {
            val sb = StringBuilder()
            var session: LlmInferenceSession? = null
            try {
                val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTopK(40)
                    .setTemperature(0.7f)
                    .build()
                session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
                session.addQueryChunk(prompt)
                val future = session.generateResponseAsync { partial, _ ->
                    sb.append(partial)
                    val shown = clean(sb.toString())
                    ui.post {
                        answer.text = if (shown.isEmpty()) "…" else shown
                        scrollDown()
                    }
                }
                future.get()
                val final = clean(sb.toString())
                ui.post {
                    answer.text = if (final.isEmpty()) "(Keine Antwort – versuch es bitte anders formuliert.)" else final
                    history.add("assistant" to final)
                    finishTurn()
                }
            } catch (t: Throwable) {
                ui.post {
                    if (history.isNotEmpty() && history.last().first == "user") history.removeAt(history.size - 1)
                    answer.text = "Da ist etwas schiefgelaufen: ${t.message ?: t.javaClass.simpleName}\n" +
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

    private fun buildPrompt(): String {
        // Nur so viel Verlauf, wie in das Gedächtnis des Modells passt.
        val turns = ArrayList<Pair<String, String>>()
        var chars = 0
        for (i in history.indices.reversed()) {
            val t = history[i]
            chars += t.second.length
            if (chars > MAX_HISTORY_CHARS && turns.isNotEmpty()) break
            turns.add(0, t)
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
            .replace("assistant\n", "")
            .trim()

    private fun resetChat() {
        if (busy) return
        history.clear()
        chat.removeAllViews()
        showChat()
    }

    private fun addBubble(text: String, fromUser: Boolean): TextView {
        val d = resources.displayMetrics.density
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 16f
        tv.setTextIsSelectable(true)
        tv.setLineSpacing(3 * d, 1f)
        tv.setTextColor(if (fromUser) Color.WHITE else Color.parseColor("#E6F6FF"))
        tv.setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.85).toInt()

        val bg = GradientDrawable()
        bg.cornerRadius = 16 * d
        if (fromUser) {
            bg.setColor(Color.parseColor("#1A7FB0"))
        } else {
            bg.setColor(Color.parseColor("#0C1A2E"))
            bg.setStroke((1 * d).toInt(), Color.parseColor("#16324F"))
        }
        tv.background = bg

        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = (6 * d).toInt()
        lp.bottomMargin = (6 * d).toInt()
        lp.gravity = if (fromUser) Gravity.END else Gravity.START
        chat.addView(tv, lp)
        scrollDown()
        return tv
    }

    private fun scrollDown() {
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
    }
}
