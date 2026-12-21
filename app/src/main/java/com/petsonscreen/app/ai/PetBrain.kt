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
 * (PetBrain Global v0.3). Uses bundled quantized weights (`assets/petbrain/model.json`)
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
            put("SIT", PetBrainAction("PLAY_ANIMATION","sit"))
            put("DISABLE_OVERLAY", PetBrainAction("DISABLE_OVERLAY",""))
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

    // Additional labeled examples for the nearest-neighbour model. No new asset needed.
    private val examples = """
DANCE|little dance|dans|dancing|dance moves|do a little dance|bust a move|shake a leg|show me your moves|show your moves|groove|boogie|dance pannu|dance aadu|dance podu|dance kaatu|oru dance aadu|oru dance podu|oru dance pannu|kuthu dance|aadi kaatu|aadu da|டான்ஸ் ஆடு|டான்ஸ் பண்ணு|டான்ஸ் போடு|ஒரு டான்ஸ் ஆடு|ஆடு|ஆடுங்க|ஆடி காட்டு|नाच कर दिखाओ|डांस करो|dance karo|naacho|bailar|bailes|danser|dançar|tanzen|menari
JUMP|jumping|leap|bounce|jump up high|jump really high|hop up|hop around|do a little jump|jump pannu|jump adi|kudhi|kudhi da|kuthi kaatu|eguru|குதிக்கவும்|குதிச்சு காட்டு|ஜம்ப் பண்ணு|कूद कर दिखाओ|jump karo|salta alto|saute haut|跳一下
WALK|walking|take a stroll|go for a walk|walk across the screen|walk on my screen|roam around|go walking|walk pannu|nada|nadandhu po|nadandhu va|நடந்து வா|நடக்கவும்|நடந்து காட்டு|चलो घूमते हैं|chalo
MOVE_LEFT|left|to the left|go to the left|move to the left|move to my left|walk left|go to the left side|move a little to the left|turn left|shift left|slide left|slide over to the left|slide to the left|left side po|left pakkam po|left la po|left side ku po|idathu pakkam po|இடப்பக்கம் போ|லெப்ட் சைடு போ|இடது பக்கமாக போ|बाएं जाओ|left jao|a la izquierda|à gauche|向左
MOVE_RIGHT|right|to the right|go to the right|move to the right|move to my right|walk right|go to the right side|move a little to the right|turn right|shift right|slide right|slide over to the right|slide to the right|right side po|right pakkam po|right la po|right side ku po|valathu pakkam po|வலப்பக்கம் போ|ரைட் சைடு போ|வலது பக்கமாக போ|दाएं जाओ|right jao|a la derecha|à droite|向右
SIT|sit|sit down|take a seat|have a seat|sit here|sit quietly|sit pannu|ukkaru|utkaru|உட்கார்|உக்காரு|அமரு|बैठो|बैठ जाओ|baith jao|siéntate|assieds toi|setz dich|sente se|اجلس|座って|坐下|앉아|duduk
HOLD|wait|stay|pause|stay still|stay there|stay put|hold still|hold on|stand there|don't move|dont move|stop moving|nillu|inga nillu|நில்|இங்கே நில்|रुको|ruko
STOP|stop dancing|stop walking|stop jumping|stop playing|stop it|cancel|stop emote|stop the animation|cancel emote|stop the dance|stop pannu|niruthunga|நிறுத்துங்க|बंद कर दो
DISABLE_OVERLAY|turn off pets on screen|disable the pet overlay|turn off the pet overlay|disable pets on screen
RESUME|continue|carry on|go on|unpause|start moving|keep moving|walk again|thirumba nada|தொடரு|தொடர்ந்து நட
SLEEP|nap|go to bed|fall asleep|sleep tight|go take a nap|take some rest|have a nap|go sleep|sleep pannu|thoongu da|thungu|thoongunga|தூங்க போ|தூங்குங்க|தூங்கு டா|so jao
WAKE|wake|wakey wakey|wake up sleepyhead|time to wake up|wake up now|ezhunthiru|elundhuru|எழுந்திரு டா|எந்திரி|எழுந்திருங்க|utho
EMOTE_HELICOPTER|chopper|heli copter|helicopter emote|billionaire s command|billionaires command|call your chopper|call your helicopter|call the chopper|call the helicopter|summon a helicopter|bring me a helicopter|helicopter podu|helicopter kaatu|helicopter kondu va|helicopter la va|ஹெலிகாப்டர் காட்டு|हेलीकॉप्टर दिखाओ
EMOTE_CAR|supercar|super car|gold car|golden supercar|car emote|golden sports car|supercar flower shower|super car flower shower|car flower shower|bring me the car|bring the golden car|car kondu va|car podu|car kaatu|கார் காட்டு|கார் எடுத்து வா|கார்|गाड़ी लाओ
EMOTE_HORSE|stallion|royal inferno ride|royal inferno stallion|ride a horse|ride the horse|fire horse|white horse|horse ride|horse riding|kuthirai|horse podu|horse kaatu|குதிரை காட்டு|குதிரையில் வா
EMOTE_TRANSFORM|transformation|transform yourself|special move|special action|change form|lion transformation|transform aagu|உருமாற்றம்
OPEN_SETTINGS|settings menu|open the settings|go to settings|open pet settings|settings open pannu|settings kholo|செட்டிங்ஸ் திற
OPEN_EMOTES|emote list|open the emote menu|open emote menu|list emotes|show emotes|all emotes|emotes kaatu|எமோட் காட்டு
THEME_ICE|ice|frost|blue fire|frost crystal|blue flame ring|ice mode|ice ring|icy ring|blue ring|ice podu|ஐஸ் ரிங்
THEME_FIRE|fire|flames|flame|fire mode|red ring|fire ring podu|ஃபயர் ரிங்
THEME_FLOWER|flowers|flower|floral|floral vine|flower theme|flower ring podu|பூ ரிங்
GREETING|hey there buddy|hi|hey|hello|hii|hiii|helo|hey there|good morning|good evening|good afternoon|vanakkam|வணக்கம்|ஹாய்|namaste|hola|bonjour|oi|こんにちは|你好
HOW_ARE_YOU|how are you|how are u|how r u|how is it going|how s it going|how are you doing|what s up|epdi iruka|eppadi irukka|epdi irukinga|எப்படி இருக்க|எப்படி இருக்கீங்க|kaise ho|cómo estás
IDENTITY|who are you|what is your name|what s your name|whats your name|your name|tell me your name|un peru enna|nee yaaru|உன் பெயர் என்ன|உன் பேரு என்ன|तुम्हारा नाम क्या है
RECALL_NAME|what is my name|what s my name|whats my name|do you remember my name|do you know my name|who am i|en peru enna|என் பேரு என்ன
JOKE|joke|a joke|tell me a joke|tell a joke|make me laugh|say something funny|tell me something funny|joke sollu|oru joke sollu|ஜோக் சொல்லு|ஒரு ஜோக் சொல்லு|joke sunao
SAD|i feel sad|i m sad|i am sad|i am feeling down|i feel lonely|i m lonely|i had a bad day|i am upset|i miss you|i m not happy|i am not happy|feeling low|kashtama iruku|romba sad ah iruku|மனசு சரியில்லை|எனக்கு வருத்தமா இருக்கு
HAPPY|i am happy|i m happy|i feel great|i feel happy|i am excited|i m so happy|i am not sad|semma happy|ரொம்ப சந்தோஷம்
ENCOURAGEMENT|motivate me|encourage me|cheer me up|i need motivation|give me motivation|motivate pannu|ஊக்கம் கொடு
CAPABILITIES|help|help me|what can you do|show me what you can do|what are your commands|commands|enna pannuva|உன்னால என்ன செய்ய முடியும்
THANKS|thank you|thanks|thank you so much|thanks a lot|nandri|நன்றி
GOODBYE|bye|goodbye|see you|see you later|good night|bye bye|poitu varen|போயிட்டு வரேன்
AFFECTION|i love you|love you|you re cute|you are cute|good boy|good girl|you are my best friend|you re my friend|i like you|love you da|உன்னை பிடிக்கும்
BORED|i am bored|i m bored|i feel bored|bore adikuthu|போர் அடிக்குது
    """.trimIndent()

    private val samples by lazy {
        buildMap<String,String> {
            putAll(exactAliases)
            putAll(canonicalAliases)
            localizedCommands.values.forEach { bank -> bank.forEach { (k,v) ->
                if (v.isNotBlank()) put(normalize(v), k)
            } }
            examples.lines().forEach { row ->
                val parts = row.split('|')
                parts.drop(1).forEach { put(normalize(it), parts.first()) }
            }
        }
    }
    private val prefixes = listOf("i would like you to","i want you to","would you mind","could you","can you","can u","will you","would you","could u","let me see","let s see those","let s see","show me a","show me your","show me the","show me","show the","show","a little","the","play the","play","bring out","switch the ring to","change the ring to","change your ring to","change to","switch to","put on","do the","do a","give me","hey","hi","hello","ok","okay","please","pls","plz","kindly","just","buddy","sheru bhai","sharu bhai","sheru","sharu","black panther","bro","boss","konjam","oru","டேய்","கொஞ்சம்","ஒரு","ஷெரு பாய்","कृपया","por favor","bitte","tolong","s il te plaît","من فضلك")
    private val suffixes = listOf("for me","right now","now","please","pls","plz","once","again","a bit","a little","for us","buddy","bro","boss","da","pa","pannu","pannunga","podu","kaatu","kattu","டா","பா","பண்ணு","காட்டு","por favor","bitte","s il te plaît")
    private val negative = Regex("""(?:^| )(?:no|not|don t|dont|never|can t|cannot|cant|without|avoid|won t|wont|shouldn t|shouldnt|stop|cancel|vendam|venda|vena|venam|pannatha|pannadha|aadatha|aadadha|mat|nahi|வேண்டாம்|வேணாம்|மாட்டேன்|मत|नहीं|ne|pas|nicht|kein|não|لا|jangan)(?: |$)|不要|别|ないで|しない|하지 마|க்காதே|ாதே|ாதீங்க""")
    private val ambiguous = Regex("""(?:^| )(?:then|or|instead|and|but|apram|aprom|illana|மற்றும்|பிறகு|और|या)(?: |$)""")
    private fun blocked(s: String) = negative.containsMatchIn(s) || ambiguous.containsMatchIn(s)

    // Optimal string alignment distance with adjacent transpositions, bounded to short inputs.
    private fun distance(a: String, b: String): Int {
        var older = IntArray(b.length + 1)
        var prev = IntArray(b.length + 1) { it }
        var row = IntArray(b.length + 1)
        for (i in 1..a.length) {
            row[0] = i
            for (j in 1..b.length) {
                row[j] = minOf(row[j-1]+1, prev[j]+1, prev[j-1] + if (a[i-1]==b[j-1]) 0 else 1)
                if (i>1 && j>1 && a[i-1]==b[j-2] && a[i-2]==b[j-1])
                    row[j] = minOf(row[j],older[j-2]+1)
            }
            val tmp = older
            older = prev
            prev = row
            row = tmp
        }
        return prev.last()
    }

    private fun reject() = PetBrainPrediction(UNKNOWN_INTENT,UNKNOWN_INTENT,0f,0f,0f)
    private fun match(k: String, score: Float = 1f, gap: Float = 1f) =
        PetBrainPrediction(k,k,score,gap,1f)

    fun predict(text: String): PetBrainPrediction = classify(text,"Sheru Bhai")
    private fun classify(text: String, pet: String): PetBrainPrediction {
        if (text.length > MAX_INPUT_LEN) return reject()
        var s = normalize(text)
        if (s.isBlank()) return reject()
        val name = normalize(pet).takeIf { it.isNotBlank() && it !in samples && !blocked(it) }
        repeat(10) {
            samples[s]?.let { return match(it) }
            if (s.endsWith(" now")) samples[s.removeSuffix(" now")]?.let { return match(it) }
            val head = name?.takeIf { s.startsWith("$it ") } ?: prefixes.firstOrNull { s.startsWith("$it ") }
            val tail = name?.takeIf { s.endsWith(" $it") } ?: suffixes.firstOrNull { s.endsWith(" $it") }
            if (tail != null && tail != "right now") samples[s.removeSuffix(" $tail")]?.let { return match(it) }
            when {
                head != null -> s = s.removePrefix("$head ")
                tail != null -> s = s.removeSuffix(" $tail")
                else -> return infer(s)
            }
        }
        return reject()
    }

    private fun infer(s: String): PetBrainPrediction {
        if (blocked(s) || s.length > 100) return reject()
        val mood = Regex("""(?:i m|i am|i feel|i m feeling|i am feeling|feeling) (?:(?:so|really|very|a bit|quite) )?(sad|down|lonely|upset|unhappy|happy|excited|great|bored)(?: today| lately| tonight)?""").matchEntire(s)
        if (mood != null) return match(when (mood.groupValues[1]) {
            "bored" -> "BORED"
            "happy","excited","great" -> "HAPPY"
            else -> "SAD"
        })
        if (s.startsWith("i ") || s.startsWith("my ") || s.startsWith("what is a ") ||
            s.startsWith("why ") || s.startsWith("how to ") || s.startsWith("do you like "))
            return reject()
        if (s.length in 4..42 && s !in setOf("shop","shopper","ship","dump","pump","bump","lamp","talk","wall","life","light","night","fight","song","sing","test","best","west","east","seat","meet","hair","hear","care","hot","rain","house","heart","love","helpful")) {
            val perClass = mutableMapOf<String,Float>()
            for ((example,k) in samples) {
                if (k == "DISABLE_OVERLAY" || k == UNKNOWN_INTENT || example.length < 4) continue
                val len = maxOf(example.length,s.length)
                val limit = if (len >= 9) 2 else 1
                if (len <= 5 && s.length == example.length && s.toSet() != example.toSet()) continue
                if (kotlin.math.abs(example.length-s.length)>limit) continue
                if (example.contains(" ") && !s.contains(" ") && len > 8) continue
                val d = distance(s,example)
                if (d <= limit) perClass[k] = maxOf(perClass[k] ?: 0f,1f-d.toFloat()/len)
            }
            val rank = perClass.entries.sortedByDescending { it.value }
            if (rank.isNotEmpty()) {
                val gap = rank.first().value - (rank.getOrNull(1)?.value ?: 0f)
                return if (gap >= .08f) match(rank.first().key,rank.first().value,gap) else reject()
            }
        }
        val p = linearPrediction(s)
        if (p.intent in actions || p.confidence < .48f || p.margin < .2f || p.coverage < .55f)
            return p.copy(intent=UNKNOWN_INTENT)
        return p
    }

    /** Keep the first transcript authoritative for negations. Never execute an alternate silently. */
    fun respondAlternatives(transcripts: List<String>, petName: String = "Sheru Bhai",
        userName: String? = null, language: String = "en"): PetBrainTurn {
        val first = transcripts.firstOrNull().orEmpty()
        val top = respond(first,petName,userName,language)
        if (first.isBlank() || first.length > MAX_INPUT_LEN || blocked(normalize(first)) ||
            top.intent != UNKNOWN_INTENT && top.action == null) return top
        val others = transcripts.take(5).drop(1).filter { it.isNotBlank() && it.length <= MAX_INPUT_LEN }
        val turns = others.map { respond(it,petName,userName,language) }.filter { it.intent != UNKNOWN_INTENT }
        val conflict = others.any { blocked(normalize(it)) } || turns.any { it.intent != top.intent }
        if (top.action != null && !conflict) return top
        val chosen = if (top.action != null) top else {
            if (others.any { blocked(normalize(it)) } || turns.map { it.intent }.distinct().size != 1) return top
            turns.first()
        }
        if (chosen.action == null || chosen.requiresConfirmation) return chosen
        return chosen.copy(requiresConfirmation=true,reply=confirmation(chosen.intent,language,chosen.action))
    }

    private fun confirmation(intent: String, language: String, action: PetBrainAction): String {
        val cmd = when (intent) {
            "DISABLE_OVERLAY" -> "turn off Pets on Screen"
            "SIT" -> mapOf("ta" to "உட்கார்","tanglish" to "ukkaru","hi" to "बैठो","es" to "siéntate",
                "fr" to "assieds-toi","de" to "setz dich","pt" to "sente-se","ar" to "اجلس","ja" to "座って",
                "zh" to "坐下","ko" to "앉아","id" to "duduk")[language] ?: "sit down"
            else -> localizedCommands[language]?.get(intent)?.takeIf { it.isNotBlank() }
                ?: mapOf("MOVE_LEFT" to "move left","MOVE_RIGHT" to "move right","THEME_ICE" to "use the ice ring",
                    "THEME_FIRE" to "use the fire ring","THEME_FLOWER" to "use the flower ring")[intent]
                ?: action.id.ifBlank { action.type }.replace('_',' ').lowercase(Locale.ROOT)
        }
        return (localizedReplies[language]?.get("CONFIRM") ?: "Did you mean {command}?").replace("{command}",cmd)
    }

    /** Runs the quantized linear classifier on normalized text features. */
    private fun linearPrediction(text: String): PetBrainPrediction {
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

        val prediction = classify(text,petName)
        val intent = prediction.intent
        val locReplies = localizedReplies[language].orEmpty()
        val cleanUser = userName?.trim().orEmpty()

        val action = actions[intent]
        val requiresConfirmation = action != null && explicit != intent

        val reply = when {
            action != null -> if (requiresConfirmation) confirmation(intent,language,action)
                else locReplies["OK"] ?: responses[intent]?.firstOrNull() ?: "Okay!"
            intent == "AFFECTION" -> when (language) {
                "ta" -> "உங்க கூட இருக்கிறது எனக்கும் ரொம்ப பிடிக்கும்!"
                "tanglish" -> "Unga kooda irukka enakkum romba pidikkum!"
                else -> "You made my day! I love hanging out with you."
            }
            intent == "BORED" -> when (language) {
                "ta" -> "ஒரு ஜோக் சொல்லவா, இல்ல டான்ஸ் ஆடவா?"
                "tanglish" -> "Oru joke sollava, illa dance aadava?"
                else -> "Want a joke or a dance? Say ‘tell me a joke’ or ‘dance’."
            }
            intent == UNKNOWN_INTENT && language == "en" ->
                "I’m not sure what you meant. Try one request, like ‘jump’ or ‘tell me a joke’."
            intent == UNKNOWN_INTENT && language == "ta" -> "சரியா புரியல. ‘குதி’ அல்லது ‘ஜோக் சொல்லு’ மாதிரி ஒண்ணு சொல்லுங்க."
            intent == UNKNOWN_INTENT && language == "tanglish" -> "Puriyala boss. ‘Jump pannu’ illa ‘joke sollu’ nu sollunga."
            intent == "RECALL_NAME" && cleanUser.isEmpty() -> {
                locReplies["NO_NAME"] ?: "I do not know your name yet."
            }
            else -> {
                val localized = locReplies[intent]
                val raw = if (!localized.isNullOrBlank()) {
                    localized
                } else {
                    val pool = responses[intent] ?: responses[UNKNOWN_INTENT].orEmpty()
                    val english = pool.filterNot { line -> line.any { it in '\u0B80'..'\u0BFF' } || line.startsWith("Vanakkam") || line.startsWith("Puriyala") }
                    if (english.isNotEmpty()) english[random.nextInt(english.size)]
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
