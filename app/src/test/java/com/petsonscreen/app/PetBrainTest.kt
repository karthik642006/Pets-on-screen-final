package com.petsonscreen.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.ai.PetBrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PetBrainTest {

    private lateinit var brain: PetBrain

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        brain = PetBrain(context)
    }

    @Test
    fun explicitEnglishTamilTanglishAliasesAutoDispatch() {
        val cases = listOf(
            "dance" to "DANCE",
            "குதி" to "JUMP",
            "ice ring podu" to "THEME_ICE",
            "stop the emote" to "STOP",
            "bring the car" to "EMOTE_CAR"
        )
        for ((phrase, expectedIntent) in cases) {
            val turn = brain.respond(phrase, petName = "Sheru Bhai", language = "en")
            assertEquals("Expected $expectedIntent for '$phrase'", expectedIntent, turn.intent)
            assertFalse("Exact alias '$phrase' should auto-dispatch", turn.requiresConfirmation)
            assertNotNull("Expected action for '$phrase'", turn.action)
        }
    }

    @Test
    fun globalCanonicalSpanishPhraseAutoDispatchesWithLocalizedReply() {
        val turn = brain.respond("trae el coche dorado", petName = "Sheru Bhai", language = "es")
        assertEquals("EMOTE_CAR", turn.intent)
        assertFalse(turn.requiresConfirmation)
        assertNotNull(turn.action)
        assertTrue(turn.reply.isNotBlank())
    }

    @Test
    fun unseenActionPredictionRequiresExplicitConfirmation() {
        val turn = brain.respond("can you dance", petName = "Sheru Bhai", language = "en")
        assertEquals("DANCE", turn.intent)
        assertNotNull(turn.action)
        assertTrue("ML-only prediction must require confirmation", turn.requiresConfirmation)
    }

    @Test
    fun unknownOrNegativePhrasesNeverAutoExecute() {
        val cases = listOf(
            "book a flight",
            "delete my files",
            "do not dance",
            "கணினி நிரல் எழுது",
            "zzzzzzz",
            ""
        )
        for (phrase in cases) {
            val turn = brain.respond(phrase, petName = "Sheru Bhai", language = "en")
            assertTrue(
                "Phrase '$phrase' must not auto-execute (intent=${turn.intent}, confirm=${turn.requiresConfirmation})",
                turn.action == null || turn.requiresConfirmation
            )
        }
    }

    @Test
    fun greetingDoesNotProposeAction() {
        val turn = brain.respond("hello", petName = "Sheru Bhai", language = "en")
        assertEquals("GREETING", turn.intent)
        assertNull(turn.action)
        assertFalse(turn.requiresConfirmation)
    }

    @Test
    fun recallNameRespectsSavedUserName() {
        val withoutName = brain.respond("what is my name", petName = "Sheru Bhai", userName = null, language = "en")
        assertEquals("RECALL_NAME", withoutName.intent)
        assertTrue(withoutName.reply.contains("not know", ignoreCase = true))

        val withName = brain.respond("what is my name", petName = "Sheru Bhai", userName = "Arjun", language = "en")
        assertEquals("RECALL_NAME", withName.intent)
        assertTrue(withName.reply.contains("Arjun"))
    }

    @Test
    fun allThirteenSupportedLocalesHaveBcp47Tags() {
        val locales = brain.supportedLocales()
        assertEquals(13, locales.size)
        val expected = mapOf(
            "en" to "en-US",
            "ta" to "ta-IN",
            "tanglish" to "ta-IN",
            "hi" to "hi-IN",
            "es" to "es-ES",
            "fr" to "fr-FR",
            "de" to "de-DE",
            "pt" to "pt-BR",
            "ar" to "ar-SA",
            "ja" to "ja-JP",
            "zh" to "zh-CN",
            "ko" to "ko-KR",
            "id" to "id-ID"
        )
        for ((code, bcp47) in expected) {
            assertEquals("Wrong BCP-47 tag for $code", bcp47, brain.speechLocaleTag(code))
        }
    }
}
