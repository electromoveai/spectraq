package com.spectraq.app.ui.dashboard

import com.spectraq.app.coach.AudioFocusController
import com.spectraq.app.coach.CoachComment
import com.spectraq.app.coach.DriveVoiceCoach
import com.spectraq.app.coach.VoiceSpeaker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Requirement DM-4: Voice coach speaks new comments once, in order, urgent first (fake TTS + fake HTTP).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DM_4_VoiceCoachTest {

    class FakeSpeaker : VoiceSpeaker {
        val spokenItems = mutableListOf<String>()
        override var isSpeaking: Boolean = false
        var stopCount = 0

        override fun speak(text: String, urgent: Boolean, onDone: (() -> Unit)?) {
            spokenItems.add(text)
            onDone?.invoke()
        }

        override fun stop() {
            stopCount++
        }

        override fun shutdown() {}
    }

    class FakeAudioFocus : AudioFocusController {
        var requestDuckingCount = 0
        var abandonCount = 0

        override fun requestDuckingFocus(): Boolean {
            requestDuckingCount++
            return true
        }

        override fun abandonFocus(): Boolean {
            abandonCount++
            return true
        }
    }

    @Test
    fun `DM-4 voice coach speaks comments in order with urgent ones first`() = runTest {
        val speaker = FakeSpeaker()
        val audioFocus = FakeAudioFocus()

        val commentList = listOf(
            CoachComment(id = "c1", t = 100.0, rule = "harsh_accel", text = "Smooth on the throttle", urgent = false),
            CoachComment(id = "c2", t = 101.5, rule = "urgent_coolant", text = "Coolant temperature critical", urgent = true),
            CoachComment(id = "c3", t = 102.0, rule = "speeding", text = "Check vehicle speed", urgent = false)
        )

        val coach = DriveVoiceCoach(
            speaker = speaker,
            audioFocusController = audioFocus,
            commentsFetcher = { commentList },
            enabled = true
        )

        coach.pollOnce()

        // Urgent ones first, then in timestamp order
        assertEquals(3, speaker.spokenItems.size)
        assertEquals("Coolant temperature critical", speaker.spokenItems[0])
        assertEquals("Smooth on the throttle", speaker.spokenItems[1])
        assertEquals("Check vehicle speed", speaker.spokenItems[2])
        assertEquals("Check vehicle speed", coach.lastSpokenText)

        // Ducking audio focus was requested and abandoned for spoken comments
        assertTrue(audioFocus.requestDuckingCount >= 3)
        assertTrue(audioFocus.abandonCount >= 3)
    }

    @Test
    fun `DM-4 voice coach speaks new comments only once and avoids repeats`() = runTest {
        val speaker = FakeSpeaker()
        val audioFocus = FakeAudioFocus()

        val batch1 = listOf(
            CoachComment(id = "c1", t = 10.0, rule = "over_rev", text = "Shift up early", urgent = false)
        )
        val batch2 = listOf(
            CoachComment(id = "c1", t = 10.0, rule = "over_rev", text = "Shift up early", urgent = false),
            CoachComment(id = "c2", t = 20.0, rule = "praise", text = "Great smooth driving", urgent = false)
        )

        var currentBatch = batch1
        val coach = DriveVoiceCoach(
            speaker = speaker,
            audioFocusController = audioFocus,
            commentsFetcher = { currentBatch },
            enabled = true
        )

        // First poll
        coach.pollOnce()
        assertEquals(listOf("Shift up early"), speaker.spokenItems)

        // Second poll with same c1 plus new c2
        currentBatch = batch2
        coach.pollOnce()
        assertEquals(listOf("Shift up early", "Great smooth driving"), speaker.spokenItems)

        // Third poll with batch2 again -> nothing new spoken
        coach.pollOnce()
        assertEquals(listOf("Shift up early", "Great smooth driving"), speaker.spokenItems)
    }

    @Test
    fun `DM-4 network errors during coach poll are silent and retried on next poll`() = runTest {
        val speaker = FakeSpeaker()
        val audioFocus = FakeAudioFocus()

        var shouldFail = true
        val validComments = listOf(
            CoachComment(id = "c1", t = 50.0, rule = "heavy_foot", text = "Ease off throttle", urgent = false)
        )

        val coach = DriveVoiceCoach(
            speaker = speaker,
            audioFocusController = audioFocus,
            commentsFetcher = {
                if (shouldFail) {
                    throw IOException("Network error contacting 127.0.0.1:8160")
                } else {
                    validComments
                }
            },
            enabled = true
        )

        // 1. Failing poll: does not throw, does not speak
        coach.pollOnce()
        assertEquals(0, speaker.spokenItems.size)

        // 2. Next poll: network recovers and comments are spoken
        shouldFail = false
        coach.pollOnce()
        assertEquals(listOf("Ease off throttle"), speaker.spokenItems)
        assertEquals("Ease off throttle", coach.lastSpokenText)
    }

    @Test
    fun `DM-4 voice coach test voice speaks Voice coach ready`() {
        val speaker = FakeSpeaker()
        val audioFocus = FakeAudioFocus()

        val coach = DriveVoiceCoach(
            speaker = speaker,
            audioFocusController = audioFocus,
            commentsFetcher = { emptyList() },
            enabled = true
        )

        coach.testVoice()
        assertEquals(listOf("Voice coach ready"), speaker.spokenItems)
        assertEquals("Voice coach ready", coach.lastSpokenText)
        assertTrue(audioFocus.requestDuckingCount >= 1)
        assertTrue(audioFocus.abandonCount >= 1)
    }

    @Test
    fun `DM-4 voice coach toggle off suppresses comment speech but remembers ids`() = runTest {
        val speaker = FakeSpeaker()
        val audioFocus = FakeAudioFocus()

        val comments = listOf(
            CoachComment(id = "c1", t = 10.0, rule = "speeding", text = "Reduce speed", urgent = false)
        )

        val coach = DriveVoiceCoach(
            speaker = speaker,
            audioFocusController = audioFocus,
            commentsFetcher = { comments },
            enabled = false // Disabled toggle
        )

        coach.pollOnce()
        // Nothing spoken while disabled
        assertEquals(0, speaker.spokenItems.size)
        assertTrue("Seen comment IDs remembers c1 so it is not repeated when re-enabled", coach.seenCommentIds.contains("c1"))

        // Re-enable toggle
        coach.enabled = true
        coach.pollOnce()
        // c1 is not repeated
        assertEquals(0, speaker.spokenItems.size)
    }

    @Test
    fun `DM-4 parseCommentsJson correctly parses server payload format`() {
        val jsonPayload = """
            {
                "comments": [
                    {
                        "t": 1729175400.125,
                        "id": "c1f7a2b3-9c8d-4e7f-b6a1-2d3e4f5a6b7c",
                        "rule": "harsh_brake",
                        "text": "Brake progressively",
                        "urgent": false,
                        "log_id": "job-001"
                    },
                    {
                        "t": 1729175402.500,
                        "id": "c2a8b4c6-1d3e-4f5a-8b7c-9c8d4e7fb6a1",
                        "rule": "coolant_high",
                        "text": "Coolant temp high",
                        "urgent": true,
                        "log_id": null
                    }
                ],
                "now": 1729175405.0
            }
        """.trimIndent()

        val parsed = DriveVoiceCoach.parseCommentsJson(jsonPayload)
        assertEquals(2, parsed.size)
        assertEquals("c1f7a2b3-9c8d-4e7f-b6a1-2d3e4f5a6b7c", parsed[0].id)
        assertEquals("Brake progressively", parsed[0].text)
        assertFalse(parsed[0].urgent)
        assertEquals("job-001", parsed[0].logId)

        assertEquals("c2a8b4c6-1d3e-4f5a-8b7c-9c8d4e7fb6a1", parsed[1].id)
        assertEquals("Coolant temp high", parsed[1].text)
        assertTrue(parsed[1].urgent)
        assertEquals(null, parsed[1].logId)
    }
}
