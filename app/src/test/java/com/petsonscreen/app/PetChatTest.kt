package com.petsonscreen.app

import android.content.Context
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.ai.PetBrain
import com.petsonscreen.app.ai.PetChat
import com.petsonscreen.app.ai.TypeBox
import kotlinx.coroutines.test.runTest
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
class PetChatTest {

    private lateinit var context: Context
    private lateinit var brain: PetBrain
    private lateinit var chat: PetChat

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        brain = PetBrain(context)
        chat = PetChat()
    }

    @Test
    fun mathAndDivisionByZeroWorkOffline() = runTest {
        val add = chat.respond(brain, listOf("what is 12 plus 8?"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", add.intent)
        assertEquals("20", add.reply)
        assertNull(add.action)

        val pct = chat.respond(brain, listOf("25 percent of 200"), "Sheru Bhai", null, "en", 8)
        assertEquals("50", pct.reply)

        val divZeroTa = chat.respond(brain, listOf("5 / 0"), "Sheru Bhai", null, "ta", 8)
        assertTrue(divZeroTa.reply.contains("பூஜ்ஜியத்தால்"))

        val divZeroEn = chat.respond(brain, listOf("10 divided by 0"), "Sheru Bhai", null, "en", 8)
        assertEquals("Division by zero is undefined.", divZeroEn.reply)
    }

    @Test
    fun capitalFollowUpWorksAndResetsOnPetChange() = runTest {
        val first = chat.respond(brain, listOf("What is the capital of India?"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", first.intent)
        assertEquals("New Delhi", first.reply)

        val followUp = chat.respond(brain, listOf("what about Japan"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", followUp.intent)
        assertEquals("Tokyo", followUp.reply)

        // Switching pet clears follow-up context
        val afterSwitch = chat.respond(brain, listOf("what about France"), "Black Panther", null, "en", 9)
        assertNull(afterSwitch.action)
        assertTrue(afterSwitch.reply != "Paris")
    }

    @Test
    fun localAnswersTfIdfReturnsTextOnlyAndBlocksNegations() = runTest {
        val hit = chat.respond(brain, listOf("why do penguins gather close together"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", hit.intent)
        assertTrue(hit.reply.contains("heat", ignoreCase = true))
        assertNull(hit.action)
        assertFalse(hit.requiresConfirmation)

        val neg = chat.respond(brain, listOf("why do cats not purr"), "Sheru Bhai", null, "en", 8)
        assertNull(neg.action)
        assertTrue(neg.intent == "UNKNOWN")
    }

    @Test
    fun multilingualOfflineQaWorksForTamilTanglishAndHindi() = runTest {
        val ta = chat.respond(brain, listOf("இந்தியாவின் தலைநகரம் என்ன"), "Sheru Bhai", null, "ta", 8)
        assertEquals("LOCAL_QA", ta.intent)
        assertTrue(ta.reply.contains("புது டெல்லி"))

        val tanglish = chat.respond(brain, listOf("tamil nadu capital enna"), "Sheru Bhai", null, "tanglish", 8)
        assertEquals("LOCAL_QA", tanglish.intent)
        assertTrue(tanglish.reply.contains("Chennai"))

        val hi = chat.respond(brain, listOf("भारत की राजधानी क्या है"), "Sheru Bhai", null, "hi", 8)
        assertEquals("LOCAL_QA", hi.intent)
        assertTrue(hi.reply.contains("नई दिल्ली"))
    }

    @Test
    fun timeAndDateFormatSafelyWithJavaTime() = runTest {
        val time = chat.respond(brain, listOf("what time is it"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", time.intent)
        assertTrue(time.reply.isNotBlank())

        val date = chat.respond(brain, listOf("what is today's date"), "Sheru Bhai", null, "en", 8)
        assertEquals("LOCAL_QA", date.intent)
        assertTrue(date.reply.isNotBlank())
    }

    @Test
    fun stopAndDisableOverlayAreSeparatedAndSitIsMapped() = runTest {
        val sit = chat.respond(brain, listOf("sit down"), "Sheru Bhai", null, "en", 8)
        assertEquals("SIT", sit.intent)
        assertNotNull(sit.action)

        val stop = chat.respond(brain, listOf("stop dancing"), "Sheru Bhai", null, "en", 8)
        assertEquals("STOP", stop.intent)
        assertNotNull(stop.action)

        val disable = chat.respond(brain, listOf("turn off pets on screen"), "Sheru Bhai", null, "en", 8)
        assertEquals("DISABLE_OVERLAY", disable.intent)
        assertNotNull(disable.action)
        assertTrue("Disable overlay via fuzzy/unaliased text must require confirmation", disable.requiresConfirmation)
    }

    @Test
    fun respondAlternativesNeverExecutesSilentlyWhenPrimaryIsNegatedOrAmbiguous() {
        val negated = brain.respondAlternatives(listOf("do not dance", "dance"), "Sheru Bhai", null, "en")
        assertTrue(negated.action == null || negated.requiresConfirmation)

        val altOnly = brain.respondAlternatives(listOf("blahblah", "jump"), "Sheru Bhai", null, "en")
        assertEquals("JUMP", altOnly.intent)
        assertNotNull(altOnly.action)
        assertTrue("Alternate transcript match must require explicit confirmation", altOnly.requiresConfirmation)
    }

    @Test
    fun longAndBlankInputsAreHandledSafelyForLowEndDevices() = runTest {
        val blank = chat.respond(brain, listOf("   "), "Sheru Bhai", null, "en", 8)
        assertEquals("UNKNOWN", blank.intent)
        assertNull(blank.action)

        val huge = "a ".repeat(400)
        val longTurn = chat.respond(brain, listOf(huge), "Sheru Bhai", null, "en", 8)
        assertNull(longTurn.action)
    }

    @Test
    fun typeBoxOffersTypeInsteadAndOpensWithoutMicPermission() {
        val panel = LinearLayout(context)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        var submitted: String? = null
        val box = TypeBox(panel, wm, params, onTyping = {}, submit = { submitted = it })
        assertEquals(2, panel.childCount)
        val field = panel.getChildAt(0) as EditText
        val button = panel.getChildAt(1) as TextView
        assertEquals(View.GONE, field.visibility)
        assertEquals("Type instead", button.text.toString())

        // Calling open/hide while detached never crashes
        box.open()
        box.hide()
        assertEquals(View.GONE, field.visibility)
        assertNull(submitted)
    }

    @Test
    fun voiceProfilesExistForSheruPantherAndDefaultCompanion() {
        val sheru = brain.voiceProfile(8)
        val panther = brain.voiceProfile(9)
        val other = brain.voiceProfile(1)
        assertTrue(sheru.pitch in 0.6f..1.5f && sheru.rate in 0.6f..1.4f)
        assertTrue(panther.pitch in 0.6f..1.5f && panther.rate in 0.6f..1.4f)
        assertTrue(other.pitch in 0.6f..1.5f && other.rate in 0.6f..1.4f)
    }
}
