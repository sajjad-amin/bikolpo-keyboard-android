package com.sajjadamin.bikolpo.core.voice

import com.sajjadamin.bikolpo.ime.KeyboardMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimultaneousVoiceCoordinatorTest {

    @Test
    fun keyTapFinalizesVoicePartialAndTriggers200msMicroDucking() {
        var nowMs = 1_000L
        val coordinator = SimultaneousVoiceCoordinator(clockMs = { nowMs })
        val epoch0 = coordinator.resetForNewSession()

        // Apply active voice partial before any manual key tap.
        coordinator.onVoicePartialApplied(true)
        assertTrue(coordinator.isVoicePartialActive())
        assertFalse(coordinator.shouldDuckAudio())

        // User taps a manual key while voice partial is open.
        val directive = coordinator.onManualKeyPreDispatch(
            isVoiceActive = true,
            becomesTypingComposing = true,
            isTypingCommit = false
        )
        assertTrue(directive.finalizeVoicePartialBeforeKey)
        assertTrue(directive.bumpedEpoch)
        assertEquals(epoch0 + 1L, directive.newEpoch)
        assertFalse(coordinator.isVoicePartialActive())

        // Acoustic micro-ducking stays active for 200ms, zero-filling outgoing PCM frames.
        assertTrue(coordinator.shouldDuckAudio())
        val micPcm = floatArrayOf(0.4f, -0.35f, 0.22f, 0.51f)
        val zeroScratch = FloatArray(4) { 99f }
        val ducked = coordinator.filterPcmForDucking(micPcm, 4, zeroScratch)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), ducked, 0.0001f)

        nowMs += 199L
        assertTrue(coordinator.shouldDuckAudio())

        nowMs += 2L // total +201ms
        assertFalse(coordinator.shouldDuckAudio())
        val passthrough = coordinator.filterPcmForDucking(micPcm, 4, zeroScratch)
        assertArrayEquals(micPcm, passthrough, 0.0001f)
    }

    @Test
    fun phoneticComposingHoldsVoiceUntil600msIdleOrCommitDropsStaleEpoch() {
        var nowMs = 5_000L
        val coordinator = SimultaneousVoiceCoordinator(clockMs = { nowMs })
        val epoch = coordinator.resetForNewSession()

        // User begins typing phonetic word ("a").
        val d1 = coordinator.onManualKeyPreDispatch(
            isVoiceActive = true,
            becomesTypingComposing = true,
            isTypingCommit = false
        )
        assertEquals(epoch, d1.newEpoch)
        assertTrue(coordinator.isTypingComposingActive())
        assertTrue(coordinator.isVoiceHoldActive())

        // Incoming voice event during composing is held instead of clobbering phonetic span.
        val incomingPartial = listOf(VoiceRecognitionEvent.Partial("hello", joinFirst = false))
        assertEquals(
            SimultaneousVoiceCoordinator.VoiceDispatchResult.Held,
            coordinator.onIncomingVoiceEvents(incomingPartial, epoch)
        )

        // At 500ms idle, hold is still active and drain returns null.
        nowMs += 500L
        assertTrue(coordinator.isVoiceHoldActive())
        assertNull(coordinator.drainReleasedHeldEvents())

        // At 600ms idle, held events release cleanly and signal finalizing pending composing buffer.
        nowMs += 100L
        assertFalse(coordinator.isVoiceHoldActive())
        val drained = coordinator.drainReleasedHeldEvents()
        assertNotNull(drained)
        assertTrue(drained!!.finalizeTypingBufferFirst)
        assertEquals(1, drained.events.size)

        // Typing commit (e.g. Space or candidate tap) bumps epoch so older in-flight callbacks drop.
        val epochBeforeCommit = coordinator.currentEpoch()
        val dCommit = coordinator.onManualKeyPreDispatch(
            isVoiceActive = true,
            becomesTypingComposing = false,
            isTypingCommit = true
        )
        assertTrue(dCommit.bumpedEpoch)
        assertEquals(
            SimultaneousVoiceCoordinator.VoiceDispatchResult.DropStale,
            coordinator.onIncomingVoiceEvents(
                listOf(VoiceRecognitionEvent.Commit("stale", joinFirst = false)),
                capturedEpoch = epochBeforeCommit
            )
        )

        // Manual cursor jump also bumps epoch cleanly.
        val epochBeforeJump = coordinator.currentEpoch()
        coordinator.onManualCursorJump()
        assertEquals(
            SimultaneousVoiceCoordinator.VoiceDispatchResult.DropStale,
            coordinator.onIncomingVoiceEvents(
                listOf(VoiceRecognitionEvent.Commit("stale jump", joinFirst = false)),
                capturedEpoch = epochBeforeJump
            )
        )
    }

    @Test
    fun silenceAutoSleepAndKeySoundMuteFollowTypingModeRules() {
        var nowMs = 10_000L
        val coordinator = SimultaneousVoiceCoordinator(clockMs = { nowMs })
        coordinator.resetForNewSession()

        // Key sound suppression only applies while mic is live in Typing mode.
        assertTrue(coordinator.shouldMuteKeySounds(isListening = true, mode = KeyboardMode.TYPING))
        assertFalse(coordinator.shouldMuteKeySounds(isListening = false, mode = KeyboardMode.TYPING))
        assertFalse(coordinator.shouldMuteKeySounds(isListening = true, mode = KeyboardMode.VOICE))

        // Auto-sleep triggers after 19s of continuous silence only in Typing mode.
        nowMs += 18_999L
        assertFalse(coordinator.shouldAutoSleepForSilence(isListening = true, mode = KeyboardMode.TYPING))

        nowMs += 1L
        assertTrue(coordinator.shouldAutoSleepForSilence(isListening = true, mode = KeyboardMode.TYPING))
        assertFalse(coordinator.shouldAutoSleepForSilence(isListening = true, mode = KeyboardMode.VOICE))

        // Speech amplitude resets the silence timer.
        coordinator.recordAudioFrameAmplitude(0.25f)
        assertFalse(coordinator.shouldAutoSleepForSilence(isListening = true, mode = KeyboardMode.TYPING))
    }

    @Test
    fun activeEditorSelectionProtectsIdleSelectionAndAllowsDeliberateVoiceReplace() {
        val coordinator = SimultaneousVoiceCoordinator(clockMs = { 20_000L })
        val epoch0 = coordinator.resetForNewSession()

        // Selecting a word in the editor while mic is active enters selection protection & bumps epoch.
        val epochDuringSel = coordinator.setEditorSelectionActive(true)
        assertTrue(coordinator.isEditorSelectionActive())
        assertTrue(epochDuringSel > epoch0)

        // Pre-selection stale events are always dropped.
        assertEquals(
            SimultaneousVoiceCoordinator.VoiceDispatchResult.DropStale,
            coordinator.onIncomingVoiceEvents(
                listOf(
                    VoiceRecognitionEvent.Partial("", joinFirst = false),
                    VoiceRecognitionEvent.Commit("replaced", joinFirst = false)
                ),
                capturedEpoch = epoch0
            )
        )

        // Blank partials / EndOfUtterance during current selection epoch are also dropped safely.
        assertEquals(
            SimultaneousVoiceCoordinator.VoiceDispatchResult.DropStale,
            coordinator.onIncomingVoiceEvents(
                listOf(
                    VoiceRecognitionEvent.Partial("   ", joinFirst = false),
                    VoiceRecognitionEvent.EndOfUtterance(atSeconds = 1.0f, probability = 0.9f)
                ),
                capturedEpoch = epochDuringSel
            )
        )
        assertTrue(coordinator.isEditorSelectionActive())
        assertNull(coordinator.drainReleasedHeldEvents())

        // Deliberate non-empty post-selection speech emits with replaceSelection = true and clears selection guard.
        val replaced = coordinator.onIncomingVoiceEvents(
            listOf(VoiceRecognitionEvent.Partial("সোনার", joinFirst = false)),
            capturedEpoch = epochDuringSel
        )
        assertTrue(replaced is SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit)
        val replaceEmit = replaced as SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit
        assertTrue(replaceEmit.replaceSelection)
        assertFalse(coordinator.isEditorSelectionActive())

        // Subsequent events in the same epoch flow normally (replaceSelection = false).
        val followUp = coordinator.onIncomingVoiceEvents(
            listOf(VoiceRecognitionEvent.Commit("সোনার", joinFirst = false)),
            capturedEpoch = epochDuringSel
        )
        assertTrue(followUp is SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit)
        assertFalse((followUp as SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit).replaceSelection)

        // Clearing selection when nothing was spoken re-enables emission only for the fresh epoch.
        val epochIdleSel = coordinator.setEditorSelectionActive(true)
        val epochAfterSel = coordinator.setEditorSelectionActive(false)
        assertFalse(coordinator.isEditorSelectionActive())
        assertTrue(epochAfterSel > epochIdleSel)
        val emitted = coordinator.onIncomingVoiceEvents(
            listOf(VoiceRecognitionEvent.Commit("next", joinFirst = false)),
            capturedEpoch = epochAfterSel
        )
        assertTrue(emitted is SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit)
        assertFalse((emitted as SimultaneousVoiceCoordinator.VoiceDispatchResult.Emit).replaceSelection)
    }
}
