package com.lumaris.app.core

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Local, offline French speech for Luma. The text is sent only to Android's TTS engine. */
class LocalLumaSpeech(context: Context) : AutoCloseable {
    private val ready = CompletableDeferred<Unit>()
    private val utteranceIds = AtomicLong()
    private val lock = Any()
    private val active = mutableMapOf<String, kotlinx.coroutines.CancellableContinuation<Unit>>()

    @Volatile private var closed = false
    private lateinit var engine: TextToSpeech

    init {
        engine = TextToSpeech(context.applicationContext, ::onInitialized)
    }

    suspend fun prepare() {
        ready.await()
    }

    suspend fun speak(text: String) {
        prepare()
        val normalized = FrenchSpeechNormalizer.normalize(text).trim()
        if (normalized.isEmpty()) return

        suspendCancellableCoroutine<Unit> { continuation ->
            val id = "luma-local-${utteranceIds.incrementAndGet()}"
            synchronized(lock) {
                if (closed) {
                    continuation.resumeWithException(CancellationException("La voix de Luma est arrêtée."))
                    return@suspendCancellableCoroutine
                }
                active[id] = continuation
            }
            continuation.invokeOnCancellation {
                val wasActive = synchronized(lock) { active.remove(id) != null }
                if (wasActive && !closed && ::engine.isInitialized) runCatching { engine.stop() }
            }
            if (!continuation.isActive) return@suspendCancellableCoroutine

            val status = try {
                engine.speak(normalized, TextToSpeech.QUEUE_FLUSH, null, id)
            } catch (failure: Exception) {
                finish(id, failure)
                return@suspendCancellableCoroutine
            }
            if (status != TextToSpeech.SUCCESS) {
                finish(id, IllegalStateException("Android n’a pas pu démarrer la synthèse vocale."))
            }
        }
    }

    /** Stops the active utterance and releases its suspending caller immediately. */
    fun stop() {
        val pending = synchronized(lock) {
            active.values.toList().also { active.clear() }
        }
        if (::engine.isInitialized) runCatching { engine.stop() }
        pending.forEach { if (it.isActive) it.cancel(CancellationException("Lecture arrêtée.")) }
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
        if (::engine.isInitialized) engine.shutdown()
        if (!ready.isCompleted) ready.completeExceptionally(CancellationException("La voix de Luma est arrêtée."))
    }

    private fun onInitialized(status: Int) {
        if (closed) return
        if (status != TextToSpeech.SUCCESS) {
            ready.completeExceptionally(noOfflineVoice())
            return
        }

        val voice = runCatching {
            engine.voices.orEmpty()
                .filter { it.locale.language.equals("fr", ignoreCase = true) && !it.isNetworkConnectionRequired }
                .sortedWith(
                    compareByDescending<Voice> { it.quality }
                        .thenByDescending { it.locale.country.equals("FR", ignoreCase = true) }
                        .thenBy { it.latency },
                )
                .firstOrNull()
        }.getOrNull()
        val voiceSelected = voice?.let { selected ->
            runCatching { engine.setVoice(selected) == TextToSpeech.SUCCESS }.getOrDefault(false)
        } ?: false
        if (!voiceSelected) {
            ready.completeExceptionally(noOfflineVoice())
            return
        }

        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        engine.setSpeechRate(0.96f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                utteranceId?.let { finish(it, null) }
            }

            override fun onError(utteranceId: String?) {
                utteranceId?.let { finish(it, IllegalStateException("Android n’a pas pu lire la réponse de Luma.")) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                utteranceId?.let { finish(it, IllegalStateException("Android n’a pas pu lire la réponse de Luma (code $errorCode).")) }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                utteranceId?.let { finish(it, CancellationException("Lecture arrêtée.")) }
            }
        })
        ready.complete(Unit)
    }

    private fun finish(id: String, failure: Throwable?) {
        val continuation = synchronized(lock) { active.remove(id) } ?: return
        if (!continuation.isActive) return
        if (failure == null) continuation.resume(Unit) else continuation.resumeWithException(failure)
    }

    private fun noOfflineVoice() = IllegalStateException(
        "Aucune voix française hors ligne n’est installée. Installe une voix française dans les paramètres de synthèse vocale Android.",
    )
}

/** Converts common maths, unit and date notation into French text before Android TTS reads it. */
object FrenchSpeechNormalizer {
    private val isoDate = Regex("""(?<!\d)(\d{4})-(\d{1,2})-(\d{1,2})(?!\d)""")
    private val frenchDate = Regex("""(?<!\d)(\d{1,2})[/.](\d{1,2})[/.](\d{2,4})(?!\d)""")
    private val frenchHyphenDate = Regex("""(?<!\d)(\d{1,2})-(\d{1,2})-(\d{4})(?!\d)""")
    private val time = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val months = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre",
    )
    private val degreeUnit = Regex("""(-?\d+(?:[.,]\d+)?)\s*°\s*([CF])\b""", RegexOption.IGNORE_CASE)
    private val poweredUnit = Regex("""(?<![\p{L}])(-?\d+(?:[.,]\d+)?)\s*(km|cm|mm|m)([²³])""", RegexOption.IGNORE_CASE)
    private val unit = Regex(
        """(?<![\p{L}])(-?\d+(?:[.,]\d+)?)\s*(km/h|m/s|km|cm|mm|kg|mg|mL|ml|L|l|min|h|s|g|m|%)(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )
    private val fraction = Regex("""(?<![\d/])(\d+)\s*/\s*(\d+)(?![\d/])""")
    private val root = Regex("""√\s*(\([^()]*\)|[\p{L}\d]+(?:[.,]\d+)?)""")
    private val cubeRoot = Regex("""∛\s*(\([^()]*\)|[\p{L}\d]+(?:[.,]\d+)?)""")
    private val latexFraction = Regex("""\\frac\s*\{([^{}]+)}\s*\{([^{}]+)}""")
    private val latexRoot = Regex("""\\sqrt\s*\{([^{}]+)}""")
    private val latexCubeRoot = Regex("""\\sqrt\s*\[3]\s*\{([^{}]+)}""")
    private val latexPower = Regex("""([\p{L}\d)]+)\s*\^\s*(?:\{([^{}]+)}|([\p{L}\d]+))""")
    private val unicodePower = Regex("""([\p{L}\d)]+)([⁰¹²³⁴⁵⁶⁷⁸⁹])""")

    fun normalize(input: String): String {
        var text = input
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\cdot", " × ")
            .replace("\\times", " × ")
            .replace("\\pi", " pi ")
            .replace("\\infty", " infini ")
            .replace("\\leq", " ≤ ")
            .replace("\\le", " ≤ ")
            .replace("\\geq", " ≥ ")
            .replace("\\ge", " ≥ ")
            .replace("\\neq", " ≠ ")
            .replace("\\approx", " ≈ ")
            .replace("\\pm", " ± ")
            .replace("\\,", " ")
            .replace("\\;", " ")
            .replace("\\!", " ")

        text = latexCubeRoot.replace(text) { "racine cubique de ${it.groupValues[1]}" }
        text = latexRoot.replace(text) { "racine carrée de ${it.groupValues[1]}" }
        text = latexFraction.replace(text) { "${it.groupValues[1]} sur ${it.groupValues[2]}" }
        text = text.replace(Regex("""\\(?:text|mathrm)\{([^{}]*)}""")) { it.groupValues[1] }
        text = text.replace("{", " ").replace("}", " ").replace("\$", " ")

        text = isoDate.replace(text) { match ->
            formatDate(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
                ?: match.value
        }
        text = frenchDate.replace(text) { match ->
            val year = match.groupValues[3].toInt().let { if (it < 100) if (it < 50) 2000 + it else 1900 + it else it }
            formatDate(year, match.groupValues[2].toInt(), match.groupValues[1].toInt()) ?: match.value
        }
        text = frenchHyphenDate.replace(text) { match ->
            formatDate(match.groupValues[3].toInt(), match.groupValues[2].toInt(), match.groupValues[1].toInt())
                ?: match.value
        }
        text = time.replace(text) { match ->
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            if (minute == 0) "$hour heure" else "$hour heures $minute"
        }

        text = degreeUnit.replace(text) { match ->
            val value = match.groupValues[1]
            val singular = isOne(match.groupValues[1])
            val degree = if (singular) "degré" else "degrés"
            "$value $degree ${if (match.groupValues[2].equals("C", true)) "Celsius" else "Fahrenheit"}"
        }
        text = poweredUnit.replace(text) { match ->
            val value = match.groupValues[1]
            val singular = isOne(match.groupValues[1])
            val stem = unitStem(match.groupValues[2])
            val power = if (match.groupValues[3] == "²") "carré" else "cube"
            "$value $stem${if (singular) "" else "s"} $power${if (singular) "" else "s"}"
        }
        text = unit.replace(text) { match ->
            val value = match.groupValues[1]
            val rawUnit = match.groupValues[2]
            val singular = isOne(value)
            when (rawUnit.lowercase(Locale.ROOT)) {
                "km/h" -> "$value ${if (singular) "kilomètre" else "kilomètres"} par heure"
                "m/s" -> "$value ${if (singular) "mètre" else "mètres"} par seconde"
                "km", "cm", "mm", "kg", "mg", "g", "ml", "l", "m", "h", "min", "s" -> {
                    val stem = unitStem(rawUnit)
                    "$value $stem${if (singular) "" else "s"}"
                }
                "%" -> "$value pour cent"
                else -> match.value
            }
        }

        text = cubeRoot.replace(text) { "racine cubique de ${unwrap(it.groupValues[1])}" }
        text = root.replace(text) { "racine carrée de ${unwrap(it.groupValues[1])}" }
        text = unicodePower.replace(text) { match ->
            val exponent = match.groupValues[2]
            when (exponent) {
                "²" -> "${match.groupValues[1]} au carré"
                "³" -> "${match.groupValues[1]} au cube"
                else -> "${match.groupValues[1]} puissance ${superscriptDigits[exponent] ?: exponent}"
            }
        }
        text = latexPower.replace(text) { match ->
            val base = match.groupValues[1]
            val exponent = match.groupValues[2].ifBlank { match.groupValues[3] }
            when (exponent) {
                "2" -> "$base au carré"
                "3" -> "$base au cube"
                else -> "$base puissance $exponent"
            }
        }
        text = fraction.replace(text) { "${it.groupValues[1]} sur ${it.groupValues[2]}" }

        text = text
            .replace("≤", " inférieur ou égal à ")
            .replace("≥", " supérieur ou égal à ")
            .replace("≠", " différent de ")
            .replace("≈", " environ égal à ")
            .replace("±", " plus ou moins ")
            .replace("−", " - ")
            .replace(">=", " supérieur ou égal à ")
            .replace("<=", " inférieur ou égal à ")
            .replace("!=", " différent de ")
            .replace(">", " supérieur à ")
            .replace("<", " inférieur à ")
            .replace("=", " égal à ")
            .replace("×", " fois ")
            .replace("*", " fois ")
            .replace("+", " plus ")
            .replace("/", " sur ")
            .replace(Regex("""(?<=\s)-(?=\s)|(?<=\d)\s*-\s*(?=[\p{L}\d(])"""), " moins ")
            .replace(Regex("""(?<![\p{L}])([\p{L}])\s*-\s*(?=[\d(])"""), "\$1 moins ")
            .replace(Regex("""(?<![\p{L}\d])-\s*(?=\d)"""), "moins ")
            .replace(Regex("""\s+([,.;:!?])"""), "\$1")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return text
    }

    private fun formatDate(year: Int, month: Int, day: Int): String? = runCatching {
        val date = LocalDate.of(year, month, day)
        "${date.dayOfMonth} ${months[date.monthValue - 1]} ${date.year}"
    }.getOrNull()

    private fun isOne(value: String): Boolean = value.replace(',', '.').toDoubleOrNull()?.let { kotlin.math.abs(it) == 1.0 } == true

    private fun unitStem(symbol: String): String = when (symbol.lowercase(Locale.ROOT)) {
        "km" -> "kilomètre"
        "cm" -> "centimètre"
        "mm" -> "millimètre"
        "kg" -> "kilogramme"
        "mg" -> "milligramme"
        "g" -> "gramme"
        "ml" -> "millilitre"
        "l" -> "litre"
        "m" -> "mètre"
        "h" -> "heure"
        "min" -> "minute"
        "s" -> "seconde"
        else -> symbol
    }

    private fun unwrap(value: String): String = value.removePrefix("(").removeSuffix(")").trim()

    private val superscriptDigits = mapOf("⁰" to "0", "¹" to "1", "⁴" to "4", "⁵" to "5", "⁶" to "6", "⁷" to "7", "⁸" to "8", "⁹" to "9")
}
