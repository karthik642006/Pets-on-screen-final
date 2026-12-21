package com.petsonscreen.app.ai

import kotlin.math.ln
import kotlin.math.sqrt

/** Fit a small TF-IDF index once, on the first background question.
 * Similarity can return text only. It never proposes an animation or device action.
 */
internal class LocalAnswers(base: Map<String,String>) {
    private val more = """
why do penguins huddle|why do penguins gather together|Penguins huddle to conserve heat. They take turns moving between the cold edge and the warmer center.
why do cats purr|why does a cat purr|Cats often purr when relaxed. They can also purr to comfort themselves when stressed.
why do dogs wag their tails|why does a dog wag its tail|Dogs use their tails to communicate. A wag can mean excitement, curiosity or uncertainty.
why do dogs bark|Dogs bark to communicate. They might be excited, startled or trying to get your attention.
why do lions roar|why does a lion roar|Lions roar to communicate with their pride and warn other lions about their territory.
what do lions eat|what does a lion eat|Lions are carnivores. They mostly eat animals such as zebras and wildebeest.
a group of lions|what is a group of lions called|A group of lions is called a pride.
why do birds fly|how do birds fly|Birds use their wings to generate lift and push air backward to move forward.
how do fish breathe|Fish use gills to take oxygen from water.
why do we sleep|why do humans sleep|Sleep helps your brain organize memories and gives your body time to recover.
why do stars twinkle|Moving layers of air bend starlight slightly, making stars appear to flicker.
why does the moon shine|The Moon reflects light from the Sun. It doesn't produce its own visible light.
why is the ocean blue|why is sea water blue|Water absorbs red light more strongly than blue light. Tiny particles and reflections also affect the color.
why do leaves look green|why are leaves green|Chlorophyll absorbs red and blue light and reflects more green light.
why do we have seasons|Earth's axis is tilted. As Earth goes around the Sun, each hemisphere gets different amounts of sunlight.
how many planets are there in the solar system|how many planets are there in our solar system|Our solar system has eight planets. Earth is the third from the Sun.
name the planets|list the planets|Mercury, Venus, Earth, Mars, Jupiter, Saturn, Uranus and Neptune, in order from the Sun.
a black hole|black hole|A black hole is a region of space where gravity is so strong that even light cannot escape from inside its boundary.
a galaxy|galaxy|A galaxy is a huge group of stars, gas and dust held together by gravity. We live in the Milky Way.
a solar eclipse|solar eclipse|A solar eclipse happens when the Moon passes between Earth and the Sun and blocks part or all of the Sun from view.
a lunar eclipse|lunar eclipse|A lunar eclipse happens when the Moon passes through Earth's shadow.
a light year|light year|A light-year is the distance light travels in one year, about 9.46 trillion kilometers.
how many continents are there|name the continents|In the seven-continent model they are Africa, Antarctica, Asia, Australia, Europe, North America and South America.
the largest continent|largest continent|Asia is the largest continent by area.
the tallest mountain|the highest mountain in the world|Mount Everest has the highest summit above sea level.
the largest country by area|the biggest country in the world|Russia is the largest country by land area.
the smallest country in the world|Vatican City is the smallest country by area.
how many days in a year|how many days are there in a year|A normal year has 365 days. A leap year has 366.
how many hours in a day|how many hours are in a day|A standard day has 24 hours.
how many minutes in an hour|how many minutes are in an hour|One hour has 60 minutes.
how many seconds in an hour|An hour contains 3,600 seconds.
a prime number|prime number|A prime number is a whole number greater than one with exactly two positive divisors, one and itself. Examples include 2, 3 and 5.
a triangle|triangle|A triangle is a shape with three straight sides and three corners.
a fraction|fraction|A fraction describes a share of something. One of four equal slices is one quarter.
an algorithm|algorithm|An algorithm is a sequence of steps for solving a problem. A recipe is a familiar example.
coding|programming|Coding means writing instructions that a computer can follow.
a robot|robot|A robot is a machine that senses or acts on its surroundings by following instructions.
a smartphone|smartphone|A smartphone is a pocket computer that can make calls, run apps and connect to the internet.
android|Android is an operating system used on phones, tablets and other devices.
wifi|wi fi|Wi-Fi lets nearby devices connect to a network using radio waves.
bluetooth|Bluetooth lets nearby devices communicate wirelessly, such as a phone and headphones.
a cpu|cpu|A CPU is a central processing unit. It carries out instructions for your device.
ram|RAM is short-term working memory for the apps your device is using right now.
a chatbot|chatbot|A chatbot is software that responds to messages in a conversation.
a language model|large language model|A language model learns patterns in text and uses them to predict or generate words.
a cloud|clouds|how are clouds formed|Clouds form when water vapor cools into tiny droplets of water or ice crystals.
thunder|what causes thunder|Lightning heats the air very quickly. The expanding air creates a sound wave called thunder.
sound|Sound is a vibration that travels through materials such as air, water or solids.
electricity|Electricity involves electric charges. Moving charges in a wire form an electric current.
oxygen|Oxygen is an element in the air that our bodies use to release energy from food.
an atom|atom|An atom is a tiny unit of an element, with electrons surrounding a nucleus.
are you hungry|I could go for a pixel-sized snack. What are you having?
are you sleeping|are you awake|I'm awake! I was just resting my pixels.
are you happy|I'm happy to see you. What made you smile today?
can you talk|can you speak|I can chat in this bubble. If your phone has a compatible voice, you can hear my replies too.
are you a robot|are you an ai|I'm a virtual pet with a little offline brain. Ask me a question or tell me to dance!
what is your hobby|what do you like to do|I love exploring the edges of your screen and showing off my dance moves.
tell me a riddle|give me a riddle|What has hands but can't clap? A clock!
tell me another joke|Why did the computer go to sleep? It needed to recharge its batteries!
tell me another story|A small cloud wanted to paint the sky. After a shower, the Sun helped it draw a rainbow.
say something nice|You took a moment to say hello. That small act of kindness counts.
    """.trim().lines().flatMap { row ->
        val fields = row.split('|')
        fields.dropLast(1).map { it to fields.last() }
    }.toMap()
    private val data = base + more
    private val ignored = setOf("the","a","an","please","could","you","can","tell","me","about","is","are","what","how","does","do","why","of","in","to","for","there")
    private fun terms(s:String): Set<String> = buildSet {
        for (w in s.split(' ')) {
            if (w.isBlank() || w in ignored) continue
            add("w:$w")
            if (w.length >= 4) ("^"+w+"$").windowed(3).forEach { add("g:$it") }
        }
    }
    private val samples = data.map { terms(it.key) to it.value }
    private val counts = samples.flatMap { it.first }.groupingBy { it }.eachCount()
    private fun weight(t:String):Double {
        val idf = 1.0 + ln((1.0+samples.size)/(1.0+(counts[t] ?: 0)))
        return idf*idf*(if(t.startsWith("w:")) 1.5 else 1.0)
    }
    private val norms = samples.map { sqrt(it.first.sumOf(::weight)) }
    fun retrieve(s:String):String? {
        data[s]?.let { return it }
        if (s.length !in 5..100 || s.any { it.isDigit() } ||
            s.split(' ').any { it in setOf("never","not","no","don","dont","without","or","and","except","instead") }) return null
        val query = terms(s)
        if (query.isEmpty()) return null
        val norm = sqrt(query.sumOf(::weight))
        val scores = mutableMapOf<String,Double>()
        samples.forEachIndexed { i,(terms,answer) ->
            if(norms[i] == 0.0) return@forEachIndexed
            val dot = query.sumOf { if(it in terms) weight(it) else 0.0 }
            val score = dot/(norm*norms[i])
            if (score > .50) scores[answer] = maxOf(score,scores[answer] ?: 0.0)
        }
        val best = scores.entries.sortedByDescending { it.value }
        val first = best.firstOrNull() ?: return null
        return first.key.takeIf { first.value >= .78 && first.value-(best.getOrNull(1)?.value ?: 0.0) >= .09 }
    }
}
