package com.nexora.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File
import java.util.concurrent.CountDownLatch

/** Beschreibung eines herunterladbaren KI-Gehirns. */
class BrainInfo(
    val id: String,
    val name: String,
    val desc: String,
    val url: String,
    val file: String,
    val sizeText: String,
    val minBytes: Long,
    val needSpace: Long
)

object Brains {
    val STANDARD = BrainInfo(
        "standard", "Standard-Gehirn",
        "Schnell, läuft auf den meisten Handys (ab ca. 4 GB RAM).",
        "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/" +
            "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task?download=true",
        "nexora-brain.task", "1,6 GB", 1_000_000_000L, 2_200_000_000L
    )
    val PROFI = BrainInfo(
        "profi", "Profi-Gehirn",
        "Deutlich schlauer (Qwen3 4B): bessere Antworten, besserer Code. Für Handys mit 8 GB RAM oder mehr.",
        "https://huggingface.co/litert-community/Qwen3-4B/resolve/main/qwen3_4b_mixed_int4.litertlm?download=true",
        "nexora-profi.litertlm", "2,3 GB", 1_500_000_000L, 3_000_000_000L
    )
    val ALL = listOf(STANDARD, PROFI)
    fun byId(id: String?) = ALL.firstOrNull { it.id == id } ?: STANDARD
    fun file(ctx: Context, b: BrainInfo) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, b.file)
}

/** Gemeinsame Schnittstelle für beide KI-Laufzeiten. */
interface Brain {
    /**
     * Erzeugt eine Antwort (blockiert bis fertig). onPartial bekommt den bisherigen Gesamttext;
     * gibt es false zurück, wird die Erzeugung abgebrochen.
     */
    fun generate(system: String, turns: List<Pair<String, String>>, temperature: Float, onPartial: (String) -> Boolean): String
    fun close()
}

private fun cleanTokens(s: String): String {
    var t = s.replace("<|im_end|>", "").replace("<|im_start|>", "").replace("<|endoftext|>", "")
    // Denk-Abschnitte von Qwen3 entfernen
    t = t.replace(Regex("(?s)<think>.*?</think>"), "")
    val open = t.indexOf("<think>")
    if (open >= 0) t = t.substring(0, open)
    return t.trim()
}

/** Standard-Gehirn über MediaPipe (.task). */
class MediaPipeBrain(ctx: Context, path: String) : Brain {
    private val llm: LlmInference = LlmInference.createFromOptions(
        ctx.applicationContext,
        LlmInference.LlmInferenceOptions.builder().setModelPath(path).setMaxTokens(4096).build()
    )

    override fun generate(system: String, turns: List<Pair<String, String>>, temperature: Float, onPartial: (String) -> Boolean): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
        for ((role, text) in turns) sb.append("<|im_start|>").append(role).append("\n").append(text).append("<|im_end|>\n")
        sb.append("<|im_start|>assistant\n")

        val out = StringBuilder()
        var stopped = false
        val session = LlmInferenceSession.createFromOptions(
            llm,
            LlmInferenceSession.LlmInferenceSessionOptions.builder().setTopK(40).setTemperature(temperature).build()
        )
        try {
            session.addQueryChunk(sb.toString())
            val s2: Any = session
            val future = session.generateResponseAsync { partial, _ ->
                if (stopped) return@generateResponseAsync
                out.append(partial)
                if (!onPartial(cleanTokens(out.toString()))) {
                    stopped = true
                    try { s2.javaClass.getMethod("cancelGenerateResponseAsync").invoke(s2) } catch (_: Throwable) {}
                }
            }
            try { future.get() } catch (e: Throwable) { if (!stopped) throw e }
        } finally {
            try { session.close() } catch (_: Throwable) {}
        }
        return cleanTokens(out.toString())
    }

    override fun close() { try { llm.close() } catch (_: Throwable) {} }
}

/** Profi-Gehirn über LiteRT-LM (.litertlm). */
class LiteRtBrain(ctx: Context, path: String) : Brain {
    private val engine: Engine = Engine(
        EngineConfig(modelPath = path, backend = Backend.CPU(), cacheDir = ctx.cacheDir.path)
    ).also { it.initialize() }

    override fun generate(system: String, turns: List<Pair<String, String>>, temperature: Float, onPartial: (String) -> Boolean): String {
        // Verlauf als Text mitgeben, die neue Nachricht am Ende.
        val sb = StringBuilder()
        if (turns.size > 1) {
            sb.append("Bisheriger Chatverlauf:\n")
            for ((role, text) in turns.dropLast(1)) {
                sb.append(if (role == "user") "Nutzer: " else "NEXORA: ").append(text).append("\n\n")
            }
            sb.append("Neue Nachricht des Nutzers:\n")
        }
        sb.append(turns.lastOrNull()?.second ?: "").append(" /no_think")

        val conv: Conversation = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature.toDouble())
            )
        )
        val out = StringBuilder()
        val latch = CountDownLatch(1)
        var error: Throwable? = null
        var stopped = false
        try {
            @Suppress("DEPRECATION")
            conv.sendMessageAsync(Contents.of(sb.toString()), object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (stopped) return
                    val chunk = message.toString()
                    if (out.isNotEmpty() && chunk.length > out.length && chunk.startsWith(out.toString())) {
                        out.setLength(0)
                    }
                    out.append(chunk)
                    if (!onPartial(cleanTokens(out.toString()))) {
                        stopped = true
                        try { conv.javaClass.getMethod("cancelProcess").invoke(conv) } catch (_: Throwable) {}
                        latch.countDown()
                    }
                }
                override fun onDone() { latch.countDown() }
                override fun onError(throwable: Throwable) {
                    if (!stopped) error = throwable
                    latch.countDown()
                }
            })
            latch.await()
        } finally {
            try { conv.close() } catch (_: Throwable) {}
        }
        error?.let { throw it }
        return cleanTokens(out.toString())
    }

    override fun close() { try { engine.close() } catch (_: Throwable) {} }
}
