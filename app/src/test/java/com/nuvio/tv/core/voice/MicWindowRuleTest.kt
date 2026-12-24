package com.nuvio.tv.core.voice

import com.nuvio.tv.core.voice.MicWindowRule.Step
import org.junit.Assert.assertEquals
import org.junit.Test

class MicWindowRuleTest {

    private val rctv = "com.nuvio.tv"
    private val google = "com.google.android.katniss"
    private val launcher = "com.google.android.tvlauncher"

    private fun rule() = MicWindowRule(rctv)

    @Test
    fun googleOverRctvIsTaken() {
        val rule = rule()
        assertEquals(Step.NOTHING, rule.onWindow(rctv, 0))
        assertEquals(Step.TAKE, rule.onWindow(google, 1_000))
        // RCTV stays the app in front.
        assertEquals(rctv, rule.inFront)
    }

    @Test
    fun googleOutsideRctvIsLeftAlone() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        rule.onWindow(launcher, 500)
        assertEquals(Step.NOTHING, rule.onWindow(google, 1_000))
        assertEquals(google, rule.inFront)
        // Nothing seen yet: Google is Google's.
        assertEquals(Step.NOTHING, rule().onWindow(google, 0))
    }

    @Test
    fun onePressIsOneTake() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        assertEquals(Step.TAKE, rule.onWindow(google, 1_000))
        assertEquals(Step.NOTHING, rule.onWindow(google, 1_200))
        // RCTV back in front, then Google's window once more for the same press.
        rule.onWindow(rctv, 1_400)
        assertEquals(Step.NOTHING, rule.onWindow(google, 1_600))
    }

    @Test
    fun theNextPressIsTakenAgain() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        assertEquals(Step.TAKE, rule.onWindow(google, 1_000))
        rule.onWindow(rctv, 1_300)
        assertEquals(Step.TAKE, rule.onWindow(google, 4_000))
    }

    @Test
    fun aGoogleWindowThatStaysNeverLoops() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        assertEquals(Step.TAKE, rule.onWindow(google, 1_000))
        // RCTV never came back in front: not taken again for a while.
        assertEquals(Step.NOTHING, rule.onWindow(google, 3_000))
        assertEquals(Step.NOTHING, rule.onWindow(google, 5_900))
        assertEquals(Step.TAKE, rule.onWindow(google, 6_100))
    }

    @Test
    fun theTvsOwnBarsDontCount() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        assertEquals(Step.NOTHING, rule.onWindow("com.android.systemui", 200))
        assertEquals(Step.NOTHING, rule.onWindow("", 300))
        assertEquals(Step.TAKE, rule.onWindow(google, 1_000))
    }

    @Test
    fun anotherVoiceWindowOverRctvIsOnlyNoted() {
        val rule = rule()
        rule.onWindow(rctv, 0)
        assertEquals(Step.SEEN, rule.onWindow("com.example.tv.voicesearch", 1_000))
        assertEquals("com.example.tv.voicesearch", rule.inFront)
        // Any other app over RCTV: nothing.
        rule.onWindow(rctv, 2_000)
        assertEquals(Step.NOTHING, rule.onWindow("com.netflix.ninja", 3_000))
    }

    @Test
    fun everyGoogleVoiceAppIsTaken() {
        for (voice in MicWindowRule.GOOGLE_VOICE) {
            val rule = rule()
            rule.onWindow(rctv, 0)
            assertEquals(voice, Step.TAKE, rule.onWindow(voice, 1_000))
        }
    }
}
