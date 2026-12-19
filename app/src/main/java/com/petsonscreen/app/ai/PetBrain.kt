package com.petsonscreen.app.ai

import android.content.Context
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

data class PetBrainAction(
    val type: String,
    val id: String
)

data class PetBrainPrediction(
    val intent: String,
    val candidate: String,
    val confidence: Float,
    val margin: Float,
    val coverage: Float
)

data class PetBrainTurn(
    val intent: String,
    val reply: String,
    val action: PetBrainAction?,
    val requiresConfirmation: Boolean,
    val prediction: PetBrainPrediction,
    val language: String
)

data class PetBrainLocale(
    val code: String,
    val label: String,
    val bcp47: String
)

data class PetVoiceProfile(
    val name: String,
    val style: String,
    val pitch: Float,
    val rate: Float
)

/**
 * Local offline multilingual intent classifier & response router for Pets on Screen
 * (PetBrain Global v0.2). Uses bundled quantized weights (`assets/petbrain/model.json`)
 * and localized response tables (`assets/petbrain/companion.json`) with zero network calls.
 *
 * Safety contract: only deterministic exact/canonical aliases may auto-dispatch.
 * Every ML-only proposed action returns `requiresConfirmation = true` and must wait
 * for an explicit user tap before dispatching.
 */
class PetBrain(context: Context) {

    private val labels: Array<String>
    private val featureIndex: HashMap<String, Int>
    private val scale: Float
    private val weights: Array<IntArray>
    private val bias: IntArray
    private val minProbability: Float
    private val minMargin: Float
    private val minCoverage: Float

    private val actions: Map<String, PetBrainAction>
    private val exactAliases: Map<String, String>
    private val canonicalAliases: Map<String, String>
    private val responses: Map<String, List<String>>
    private val localizedCommands: Map<String, Map<String, String>>
    private val localizedReplies: Map<String, Map<String, String>>
    private val speechLocaleTags: Map<String, String>
    private val profiles: Map<String, PetVoiceProfile>

    init {
        val assets = context.applicationContext.assets
        val modelJson = assets.open(MODEL_ASSET_PATH).bufferedReader(Charsets.UTF_8).use {
            JSONObject(it.readText())
        }
        val companionJson = assets.open(COMPANION_ASSET_PATH).bufferedReader(Charsets.UTF_8).use {
            JSONObject(it.readText())
        }

        val labelsArr = modelJson.getJSONArray("labels")
        labels = Array(labelsArr.length()) { labelsArr.getString(it) }

        val featsArr = modelJson.getJSONArray("features")
        featureIndex = HashMap(featsArr.length() * 2)
        for (i in 0 until featsArr.length()) {
            featureIndex[featsArr.getString(i)] = i
        }

        scale = modelJson.getDouble("scale").toFloat()
        minProbability = modelJson.getDouble("min_probability").toFloat()
        minMargin = modelJson.getDouble("min_margin").toFloat()
        minCoverage = modelJson.getDouble("min_coverage").toFloat()

        val weightsArr = modelJson.getJSONArray("weights")
        weights = Array(weightsArr.length()) { k ->
            val row = weightsArr.getJSONArray(k)
            IntArray(row.length()) { j -> row.getInt(j) }
        }
        val biasArr = modelJson.getJSONArray("bias")
        bias = IntArray(biasArr.length()) { biasArr.getInt(it) }

        // Actions
        val actionsObj = companionJson.getJSONObject("actions")
        actions = buildMap {
            val keys = actionsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = actionsObj.getJSONObject(k)
                put(k, PetBrainAction(obj.getString("type"), obj.optString("id", "")))
            }
        }

        // Exact & canonical normalized alias maps
        exactAliases = parseNormalizedStringMap(companionJson.getJSONObject("exact_action_aliases"))
        canonicalAliases = if (companionJson.has("global_canonical_aliases")) {
            parseNormalizedStringMap(companionJson.getJSONObject("global_canonical_aliases"))
        } else {
            emptyMap()
        }

        // Fallback response bank
        val respObj = companionJson.getJSONObject("responses")
        responses = buildMap {
            val keys = respObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = respObj.getJSONArray(k)
                put(k, List(arr.length()) { arr.getString(it) })
            }
        }

        // Localized command labels & replies
        localizedCommands = parseNestedStringMap(companionJson.optJSONObject("localized_commands"))
        localizedReplies = parseNestedStringMap(companionJson.optJSONObject("localized_replies"))

        // Speech locale tags
        val tagsObj = companionJson.optJSONObject("speech_locale_tags")
        speechLocaleTags = buildMap {
            if (tagsObj != null) {
                val keys = tagsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, tagsObj.getString(k))
                }
            }
        }

        // Voice profiles
        val profObj = companionJson.optJSONObject("profiles")
        profiles = buildMap {
            if (profObj != null) {
                val keys = profObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val p = profObj.getJSONObject(k)
                    put(
                        k,
                        PetVoiceProfile(
                            name = p.getString("name"),
                            style = p.optString("style", "default"),
                            pitch = p.optDouble("pitch", 1.0).toFloat(),
                            rate = p.optDouble("rate", 1.0).toFloat()
                        )
                    )
                }
            }
        }
    }

    /** Runs the quantized linear classifier on normalized text features. */
    fun predict(text: String): PetBrainPrediction {
        val clipped = if (text.length > MAX_INPUT_LEN) text.substring(0, MAX_INPUT_LEN) else text
        val feats = extractFeatures(clipped)
        val matchedIds = ArrayList<Int>(feats.size)
        for (f in feats) {
            val idx = featureIndex[f]
            if (idx != null) matchedIds.add(idx)
        }
        val coverage = if (feats.isEmpty()) 0f else matchedIds.size.toFloat() / feats.size.toFloat()
        val kCount = labels.size
        val scores = DoubleArray(kCount) { bias[it].toDouble() / scale }
        if (matchedIds.isNotEmpty()) {
            val invNormScale = 1.0 / (sqrt(matchedIds.size.toDouble()) * scale)
            for (k in 0 until kCount) {
                val row = weights[k]
                var sum = 0L
                for (fid in matchedIds) {
                    sum += row[fid]
                }
                scores[k] += sum.toDouble() * invNormScale
            }
        }

        var maxScore = Double.NEGATIVE_INFINITY
        for (s in scores) if (s > maxScore) maxScore = s

        val probs = DoubleArray(kCount)
        var expSum = 0.0
        for (k in 0 until kCount) {
            val e = exp(scores[k] - maxScore)
            probs[k] = e
            expSum += e
        }
        if (expSum > 0.0) {
            for (k in 0 until kCount) probs[k] /= expSum
        }

        var bestIdx = 0
        var secondIdx = 1
        if (probs.size > 1 && probs[1] > probs[0]) {
            bestIdx = 1
            secondIdx = 0
        }
        for (k in 2 until kCount) {
            if (probs[k] > probs[bestIdx]) {
                secondIdx = bestIdx
                bestIdx = k
            } else if (probs[k] > probs[secondIdx]) {
                secondIdx = k
            }
        }

        val bestProb = probs[bestIdx].toFloat()
        val secondProb = if (kCount > 1) probs[secondIdx].toFloat() else 0f
        val margin = bestProb - secondProb
        val candidate = labels[bestIdx]
        val accepted = matchedIds.isNotEmpty() &&
            coverage >= minCoverage &&
            bestProb >= minProbability &&
            margin >= minMargin

        return PetBrainPrediction(
            intent = if (accepted) candidate else UNKNOWN_INTENT,
            candidate = candidate,
            confidence = bestProb,
            margin = margin,
            coverage = coverage
        )
    }

    /**
     * Classifies and routes a single user utterance into a reply + optional proposed action.
     * Exact/canonical aliases auto-dispatch (`requiresConfirmation = false`).
     * Every ML-only action prediction returns `requiresConfirmation = true`.
     */
    fun respond(
        text: String,
        petName: String = "Sheru Bhai",
        userName: String? = null,
        language: String = "en",
        random: Random = Random.Default
    ): PetBrainTurn {
        val clipped = if (text.length > MAX_INPUT_LEN) text.substring(0, MAX_INPUT_LEN) else text
        val normalized = normalize(clipped)
        val trimmedPlease = if (normalized.endsWith(" please")) {
            normalized.removeSuffix(" please").trimEnd()
        } else {
            normalized
        }
        val explicit = canonicalAliases[normalized]
            ?: exactAliases[normalized]
            ?: exactAliases[trimmedPlease]

        val prediction = predict(clipped)
        val intent = explicit ?: prediction.intent
        val locReplies = localizedReplies[language].orEmpty()
        val cleanUser = userName?.trim().orEmpty()

        val action = actions[intent]
        val requiresConfirmation = action != null && explicit == null

        val reply = when {
            action != null -> {
                if (requiresConfirmation) {
                    val cmdLabel = localizedCommands[language]?.get(intent)
                        ?.takeIf { it.isNotBlank() }
                        ?: (action.id.ifBlank { action.type }).replace('_', ' ').lowercase(Locale.ROOT)
                    (locReplies["CONFIRM"] ?: "Did you mean {command}?")
                        .replace("{command}", cmdLabel)
                } else {
                    locReplies["OK"] ?: "Okay."
                }
            }
            intent == "RECALL_NAME" && cleanUser.isEmpty() -> {
                locReplies["NO_NAME"] ?: "I do not know your name yet."
            }
            else -> {
                val localized = locReplies[intent]
                val raw = if (!localized.isNullOrBlank()) {
                    localized
                } else {
                    val pool = responses[intent] ?: responses[UNKNOWN_INTENT].orEmpty()
                    if (pool.isNotEmpty()) pool[random.nextInt(pool.size)]
                    else "I did not understand that."
                }
                raw.replace("{pet}", petName).replace("{user}", cleanUser)
            }
        }

        return PetBrainTurn(
            intent = intent,
            reply = reply,
            action = action,
            requiresConfirmation = requiresConfirmation,
            prediction = prediction,
            language = language
        )
    }

    fun speechLocaleTag(language: String): String =
        speechLocaleTags[language] ?: "en-US"

    fun voiceProfile(petId: Int): PetVoiceProfile = when (petId) {
        8 -> profiles["sheru"] ?: PetVoiceProfile("Sheru Bhai", "royal", 0.83f, 0.92f)
        9 -> profiles["panther"] ?: PetVoiceProfile("Black Panther", "professional", 0.90f, 0.95f)
        else -> PetVoiceProfile("Companion", "default", 1.0f, 1.0f)
    }

    fun supportedLocales(): List<PetBrainLocale> = SUPPORTED_LOCALES.map { base ->
        base.copy(bcp47 = speechLocaleTags[base.code] ?: base.bcp47)
    }

    fun localizedActionLabel(intent: String, language: String): String? =
        localizedCommands[language]?.get(intent)

    companion object {
        const val MODEL_ASSET_PATH = "petbrain/model.json"
        const val COMPANION_ASSET_PATH = "petbrain/companion.json"
        const val UNKNOWN_INTENT = "UNKNOWN"
        private const val MAX_INPUT_LEN = 500

        val SUPPORTED_LOCALES: List<PetBrainLocale> = listOf(
            PetBrainLocale("en", "English", "en-US"),
            PetBrainLocale("ta", "தமிழ்", "ta-IN"),
            PetBrainLocale("tanglish", "Tanglish", "ta-IN"),
            PetBrainLocale("hi", "हिन्दी", "hi-IN"),
            PetBrainLocale("es", "Español", "es-ES"),
            PetBrainLocale("fr", "Français", "fr-FR"),
            PetBrainLocale("de", "Deutsch", "de-DE"),
            PetBrainLocale("pt", "Português", "pt-BR"),
            PetBrainLocale("ar", "العربية", "ar-SA"),
            PetBrainLocale("ja", "日本語", "ja-JP"),
            PetBrainLocale("zh", "中文", "zh-CN"),
            PetBrainLocale("ko", "한국어", "ko-KR"),
            PetBrainLocale("id", "Bahasa", "id-ID")
        )

        /** Maps the device default locale to the closest supported PetBrain mode. */
        fun defaultLanguageForDevice(locale: Locale = Locale.getDefault()): String {
            val lang = locale.language.lowercase(Locale.ROOT)
            return if (SUPPORTED_LOCALES.any { it.code == lang }) lang else "en"
        }

        /**
         * Normalizes text identically to Python:
         * `unicodedata.normalize('NFC', s).lower()`, keeping only Unicode L/M/N code points.
         */
        internal fun normalize(input: String): String {
            val nfc = Normalizer.normalize(input, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            val sb = StringBuilder(nfc.length)
            var lastWasSpace = true
            var i = 0
            while (i < nfc.length) {
                val cp = nfc.codePointAt(i)
                val step = Character.charCount(cp)
                if (isLmnCategory(cp)) {
                    sb.appendCodePoint(cp)
                    lastWasSpace = false
                } else if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
                i += step
            }
            if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
                sb.setLength(sb.length - 1)
            }
            return sb.toString()
        }

        /** Extracts binary word, char 2..4-gram on `^word$`, and word-bigram features. */
        internal fun extractFeatures(input: String): Set<String> {
            val normalized = normalize(input)
            if (normalized.isEmpty()) return emptySet()
            val words = normalized.split(' ')
            val features = HashSet<String>(words.size * 12)
            for (word in words) {
                features.add("w:$word")
                val wrapped = "^$word$"
                val len = wrapped.length
                for (n in 2..4) {
                    if (len >= n) {
                        for (start in 0..(len - n)) {
                            features.add("c:${wrapped.substring(start, start + n)}")
                        }
                    }
                }
            }
            for (i in 0 until words.size - 1) {
                features.add("b:${words[i]} ${words[i + 1]}")
            }
            return features
        }

        private fun isLmnCategory(codePoint: Int): Boolean {
            return when (Character.getType(codePoint).toByte()) {
                Character.UPPERCASE_LETTER,
                Character.LOWERCASE_LETTER,
                Character.TITLECASE_LETTER,
                Character.MODIFIER_LETTER,
                Character.OTHER_LETTER,
                Character.NON_SPACING_MARK,
                Character.ENCLOSING_MARK,
                Character.COMBINING_SPACING_MARK,
                Character.DECIMAL_DIGIT_NUMBER,
                Character.LETTER_NUMBER,
                Character.OTHER_NUMBER -> true
                else -> false
            }
        }

        private fun parseNormalizedStringMap(obj: JSONObject): Map<String, String> = buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                put(normalize(rawKey), obj.getString(rawKey))
            }
        }

        private fun parseNestedStringMap(obj: JSONObject?): Map<String, Map<String, String>> = buildMap {
            if (obj == null) return@buildMap
            val outer = obj.keys()
            while (outer.hasNext()) {
                val locale = outer.next()
                val inner = obj.getJSONObject(locale)
                put(locale, buildMap {
                    val keys = inner.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        put(k, inner.getString(k))
                    }
                })
            }
        }
    }
}
