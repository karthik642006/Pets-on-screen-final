package com.petsonscreen.app.ai

import java.math.BigDecimal
import java.math.MathContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One instance per service. The previous Q&A expires after two minutes or on a pet change. */
internal class PetChat {
    private val lock = Mutex()
    private var previous = ""
    private var owner = ""
    private var until = 0L

    suspend fun respond(brain: PetBrain, transcripts: List<String>, petName: String,
                        userName: String?, language: String, petId: Int): PetBrainTurn = lock.withLock {
        val raw = transcripts.firstOrNull()?.trim().orEmpty()
        val q = PetBrain.normalize(raw.take(500))
        val key = "$petId/$language/$petName"
        if (key != owner || System.nanoTime() > until) previous = ""
        owner = key
        val primary = brain.respond(raw,petName,userName,language)
        val question = Regex("""^(what|who|when|why|how|where|which|whose|whats|is|are|does|do|tell me about|explain|define|calculate|can you explain|can you tell me|என்ன|ஏன்|எப்படி|யார்|क्या|कौन)\b""").containsMatchIn(q) ||
            raw.endsWith("?") || q.endsWith(" enna") || q.endsWith(" என்ன")
        val followUp = if (previous.startsWith("User:") &&
            previous.substringBefore("\n").contains("capital",ignoreCase=true) &&
            previous.substringAfter("Pet: ") in capitals.values)
            Regex("""^(?:and|what about|how about) (?:the )?(.+)""").matchEntire(q)?.let { capitals[it.groupValues[1]] }
            else null
        val direct = primary.action != null && !primary.requiresConfirmation
        val local = if (raw.length <= 500 && !direct && !q.startsWith("do not ")) followUp ?: basic(raw,q,language,petName) else null
        val turn = if (local != null || question && primary.action==null) primary else
            brain.respondAlternatives(transcripts,petName,userName,language)
        if (raw.isBlank() || raw.length > 500 || q.isBlank()) return@withLock primary
        val personal = (!question || turn.prediction.confidence == 1f) && turn.intent in setOf("RECALL_NAME","IDENTITY","CAPABILITIES","HOW_ARE_YOU","JOKE")
        val ordinary = (!question || turn.action != null) && turn.intent != "UNKNOWN"
        if (local == null && (personal || ordinary || turn.action != null && turn.requiresConfirmation &&
                q.startsWith("can you ") && !q.startsWith("can you explain"))) {
            previous = ""
            return@withLock turn
        }
        fun text(answer: String, intent: String): PetBrainTurn {
            return primary.copy(intent=intent,reply=answer,action=null,requiresConfirmation=false,
                prediction=PetBrainPrediction(intent,intent,0f,0f,0f))
        }
        if (local == null && Regex("""^(don t|dont|never|no|do not|stop|வேண்டாம்|मत)\b""").containsMatchIn(q))
            return@withLock text(unknown(language),"UNKNOWN")
        val response = local
        if (response == null) {
            previous = ""
            return@withLock text(unknown(language),"UNKNOWN")
        }
        previous = "User: ${if (followUp != null) "capital follow-up" else raw}\nPet: $response"
        until = System.nanoTime() + 120_000_000_000L
        text(response,"LOCAL_QA")
    }

    private fun unknown(lang: String) = when(lang) {
        "ta" -> "அதற்கான பதில் எனக்குத் தெரியல. ஒரு கணக்கு கேளுங்க அல்லது ஒரு ஜோக் கேளுங்க!"
        "tanglish" -> "Adhu enakku theriyala. Oru sum illa joke kelunga!"
        "hi" -> "मुझे इसका जवाब नहीं पता। कोई आसान गणित का सवाल पूछो।"
        "es" -> "No sé la respuesta. Prueba con una suma o pídeme un chiste."
        else -> "I don't know that one yet. Try asking why the sky is blue, or give me a sum."
    }

    private val number = """(-?\d{1,12}(?:\.\d{1,6})?)"""
    private val calculation = Regex("""$number\s*(plus|minus|times|multiplied by|divided by|into|over|percent of|% of|[+×x*/÷-])\s*$number""")
    private val words = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty".split(" ")
    private val wordPattern = Regex("""\b(${words.joinToString("|")})\b""")
    private fun math(raw: String, lang: String): String? {
        val s = raw.lowercase(Locale.ROOT).trimEnd('?', '.', '!', ' ').replace('−','-')
            .replace(Regex("""^(?:what is|what's|whats|calculate|solve|how much is|tell me|என்ன)\s+"""),"")
            .removeSuffix(" equals").removeSuffix(" enna").removeSuffix(" என்ன")
        val m = calculation.matchEntire(wordPattern.replace(s) { words.indexOf(it.value).toString() }) ?: return null
        val (left,op,right) = m.destructured
        val a = BigDecimal(left)
        val b = BigDecimal(right)
        val result = when(op) {
            "+","plus" -> a+b
            "-","minus" -> a-b
            "percent of","% of" -> (a*b).movePointLeft(2)
            "/","÷","over","divided by" -> {
                if (b.signum()==0) return when(lang) {
                    "ta" -> "பூஜ்ஜியத்தால் வகுக்க முடியாது."
                    "tanglish" -> "Zero vaala divide panna mudiyaadhu."
                    else -> "Division by zero is undefined."
                }
                a.divide(b,MathContext.DECIMAL64)
            }
            else -> a*b
        }
        return result.stripTrailingZeros().toPlainString()
    }

    private val capitals = """
austria|Vienna
belgium|Brussels
netherlands|Amsterdam
sweden|Stockholm
norway|Oslo
denmark|Copenhagen
finland|Helsinki
ireland|Dublin
portugal|Lisbon
poland|Warsaw
greece|Athens
turkey|Ankara
saudi arabia|Riyadh
qatar|Doha
maldives|Malé
bhutan|Thimphu
malaysia|Kuala Lumpur
philippines|Manila
vietnam|Hanoi
mexico|Mexico City
argentina|Buenos Aires
peru|Lima
chile|Santiago
kenya|Nairobi
nigeria|Abuja
ghana|Accra
morocco|Rabat
gujarat|Gandhinagar
goa|Panaji
west bengal|Kolkata
rajasthan|Jaipur
uttar pradesh|Lucknow
bihar|Patna
odisha|Bhubaneswar
punjab|Chandigarh
assam|Dispur
india|New Delhi
tamil nadu|Chennai
karnataka|Bengaluru
kerala|Thiruvananthapuram
telangana|Hyderabad
maharashtra|Mumbai
france|Paris
germany|Berlin
uk|London
united kingdom|London
england|London
usa|Washington, D.C.
united states|Washington, D.C.
canada|Ottawa
japan|Tokyo
china|Beijing
south korea|Seoul
australia|Canberra
new zealand|Wellington
nepal|Kathmandu
pakistan|Islamabad
bangladesh|Dhaka
brazil|Brasília
italy|Rome
russia|Moscow
spain|Madrid
egypt|Cairo
uae|Abu Dhabi
thailand|Bangkok
singapore|Singapore
    """.trim().lines().associate { it.substringBefore('|') to it.substringAfter('|') }

    private val facts = """
ai|artificial intelligence|AI is software that learns patterns or uses rules to do tasks like answering questions or recognizing pictures.
machine learning|Machine learning teaches computers to spot patterns in examples and use them to make predictions.
chatgpt|ChatGPT is an AI assistant made by OpenAI. It can answer questions, explain ideas and help with writing.
gemini|Google Gemini is a family of AI models that can work with things like text and images.
computer|a computer|A computer follows instructions to process information. Your phone is a small computer too!
internet|the internet|The internet connects computers around the world so they can exchange information.
python|python programming|Python is a programming language people use to build apps, automate tasks and work with data.
gravity|Gravity is the pull between objects that have mass. Earth's gravity brings a ball back down when you throw it.
photosynthesis|Plants use sunlight to turn water and carbon dioxide into sugar. They release oxygen along the way.
water|Water is made of molecules with two hydrogen atoms and one oxygen atom. That's why we call it H2O.
the sun|sun|The Sun is the star at the center of our solar system. It gives Earth light and heat.
earth|the earth|Earth is our home planet, third from the Sun. Most of its surface is covered by water.
the moon|moon|The Moon is Earth's natural satellite. It shines because it reflects sunlight.
a rainbow|rainbow|Sunlight bends, reflects and spreads into colors inside water droplets. That's how a rainbow forms.
love|Love is a deep feeling of care and connection. One way to show it is to listen when someone needs you.
friendship|Friendship means trusting each other, sharing happy moments and showing up when things get hard.
why is the sky blue|why sky is blue|why is sky blue|Air scatters blue light from the Sun more strongly than red light, so the sky looks blue.
why do we have day and night|Earth spins. The side facing the Sun has day, and the other side has night.
why does it rain|how does rain form|Water vapor cools into tiny drops in clouds. When those drops grow heavy enough, they fall as rain.
how many planets are there|how many planets are in our solar system|There are eight planets in our solar system, from Mercury to Neptune.
largest planet|the largest planet|the biggest planet|Jupiter is the largest planet in our solar system.
closest planet to the sun|the closest planet to the sun|Mercury is the closest planet to the Sun.
the red planet|red planet|Mars is called the red planet because its surface contains rusty iron minerals.
the largest ocean|the biggest ocean|The Pacific is the largest ocean on Earth.
the fastest land animal|the fastest animal on land|The cheetah is the fastest land animal.
the largest animal|the biggest animal|The blue whale is the largest animal on Earth.
how many days are in a week|how many days in a week|A week has seven days.
how many seconds in a minute|how many seconds are in a minute|There are sixty seconds in a minute.
how old are you|I don't age like a real pet. Every time you open the app, I'm ready to play!
where do you live|I live on your screen. Best view in the house!
are you real|I'm a virtual pet. I can talk and play on your screen.
are you my friend|will you be my friend|Of course! I'm your little screen buddy. What shall we do together?
do you love me|I love hanging out with you. You're my favorite part of screen time!
what are you doing|I'm hanging out on your screen, waiting to see what we do next.
what do you eat|what is your favorite food|I run on pixels and pretend snacks. Got any digital biscuits?
what is your favorite color|what is your favourite colour|Gold! It makes me feel like royalty.
tell me a story|tell me a short story|Once a tiny lion tried to catch the moon in a puddle. He missed, but the splash woke a frog who became his best friend.
tell me a fun fact|tell me something interesting|An octopus has three hearts. That's a lot of love for eight arms!
    """.trim().lines().flatMap { row ->
        val items = row.split('|')
        items.dropLast(1).map { it to items.last() }
    }.toMap()

    private val index by lazy { LocalAnswers(facts) }
    private fun basic(raw:String, normalized:String, lang:String, name:String):String? {
        math(raw,lang)?.let { return it }
        val q = normalized
            .removePrefix("hey ${PetBrain.normalize(name)} ")
            .removePrefix("ok ")
            .removePrefix("okay ")
            .removePrefix("please ")
            .removePrefix("can you tell me ")
            .removePrefix("tell me ")
            .removeSuffix(" please")
            .removeSuffix(" right now")
            .removeSuffix(" now")
            .trim()
        val now = ZonedDateTime.now()
        val locale = if (lang == "tanglish") Locale.ENGLISH else Locale.forLanguageTag(lang)
        when (q) {
            "time", "the time", "what time", "what time is it", "what is the time", "what s the time",
            "whats the time", "current time", "time enna", "ippo time enna", "மணி என்ன", "இப்போ மணி என்ன", "समय क्या है" ->
                return now.format(DateTimeFormatter.ofPattern("h:mm a", locale))
            "date", "the date", "what date", "what date is it", "what is the date", "what is the date today",
            "what s the date", "what s the date today", "what is today", "what s today", "what is today s date",
            "what s today s date", "today s date", "today date", "todays date", "date today",
            "what day", "what day is it", "what day is it today", "what day is today",
            "இன்று என்ன தேதி", "innaiku enna date", "today enna date", "आज की तारीख क्या है" ->
                return now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))
            "இந்தியாவின் தலைநகரம் என்ன","இந்தியாவின் தலைநகர் என்ன","இந்திய தலைநகரம் எது" -> return "இந்தியாவின் தலைநகர் புது டெல்லி."
            "இந்தியாவின் தலைநகரம் எது","இந்தியாவின் தலைநகர் எது" -> return "இந்தியாவின் தலைநகர் புது டெல்லி."
            "தமிழ்நாட்டின் தலைநகரம் எது","தமிழ்நாட்டின் தலைநகர் என்ன" -> return "தமிழ்நாட்டின் தலைநகர் சென்னை."
            "india oda capital enna","india capital enna" -> return "India oda capital New Delhi."
            "tamil nadu capital enna" -> return "Tamil Nadu oda capital Chennai."
            "भारत की राजधानी क्या है" -> return "भारत की राजधानी नई दिल्ली है।"
            "வானம் ஏன் நீலமாக இருக்கிறது","வானம் ஏன் நீலமாக உள்ளது" -> return "காற்றில் உள்ள மூலக்கூறுகள் நீல ஒளியை அதிகமாகச் சிதறடிப்பதால் வானம் நீலமாகத் தெரிகிறது."
            "ai na enna","ai enna" -> return "AI na artificial intelligence. Computer ku examples moolama sila vishayangalai kathukodukkalaam."
            "செயற்கை நுண்ணறிவு என்றால் என்ன","ஏஐ என்றால் என்ன" -> return "படங்களை அடையாளம் காண்பது, கேள்விகளுக்குப் பதில் சொல்வது போன்ற வேலைகளைக் கணினி செய்ய உதவும் தொழில்நுட்பம்."
            "நீ என் நண்பனா" -> return "ஆமாம்! நான் உங்க திரை நண்பன்."
            "oru story sollu","oru kadhai sollu" -> return "Oru kutti singam nilava pidikka kulathula kudhichadhu. Nila kidaikkala, aana oru thavalai friend kidaichadhu!"
        }
        val topic = q.replace(Regex("""^(?:what is|whats|what s|which is|explain|tell me about|define|can you explain) """),"")
        val place = topic.replace(Regex("""^(?:the )?capital (?:city )?of (?:the )?"""),"")
        if (place != topic) capitals[place]?.let { return it }
        if (place != topic) return null
        return facts[q] ?: facts[topic] ?: index.retrieve(q) ?: (if (q != topic) index.retrieve(topic) else null)
    }
}
