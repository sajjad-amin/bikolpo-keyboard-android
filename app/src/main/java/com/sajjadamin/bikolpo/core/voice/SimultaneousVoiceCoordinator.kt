package com.sajjadamin.bikolpo.core.voice

import android.os.SystemClock
import com.sajjadamin.bikolpo.ime.KeyboardMode
import java.util.Arrays
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates simultaneous Voice + Typing state transitions:
 * - Monotonic `voiceSessionEpoch` to drop stale in-flight ASR callbacks across commits/cursor jumps
 * - Clean buffer handover when manual key taps occur during active voice partials
 * - ~600ms typing-idle gating while a phonetic/typing composing span is active
 * - ~200ms zero-filled PCM micro-ducking on keystrokes
 * - 19s continuous-silence auto-sleep while voice remains open in Typing mode
 */
class SimultaneousVoiceCoordinator(
    private val clockMs: () -> Long = { SystemClock.uptimeMillis() }
) {
    data class HandoverDirective(
        val finalizeVoicePartialBeforeKey: Boolean,
        val bumpedEpoch: Boolean,
        val newEpoch: Long
    )

    sealed class VoiceDispatchResult {
        data object DropStale : VoiceDispatchResult()
        data object Held : VoiceDispatchResult()
        data class Emit(
            val events: List<VoiceRecognitionEvent>,
            val finalizeTypingBufferFirst: Boolean,
            val replaceSelection: Boolean = false
        ) : VoiceDispatchResult()
    }

    private val lock = Any()
    private val epochCounter = AtomicLong(0L)

    private var voicePartialActive: Boolean = false
    private var typingComposingActive: Boolean = false
    @Volatile
    private var editorSelectionActive: Boolean = false
    private var lastKeyTapMs: Long = Long.MIN_VALUE / 2
    private var microDuckUntilMs: Long = Long.MIN_VALUE / 2
    private var lastSpeechActivityMs: Long = clockMs()

    private var heldEpoch: Long = -1L
    private val heldEvents = ArrayList<VoiceRecognitionEvent>()

    fun currentEpoch(): Long = epochCounter.get()

    fun isEpochCurrent(capturedEpoch: Long): Boolean = capturedEpoch == epochCounter.get()

    fun isVoicePartialActive(): Boolean = synchronized(lock) { voicePartialActive }

    fun isTypingComposingActive(): Boolean = synchronized(lock) { typingComposingActive }

    fun isEditorSelectionActive(): Boolean = editorSelectionActive

    fun setEditorSelectionActive(active: Boolean): Long = synchronized(lock) {
        if (editorSelectionActive == active) {
            return@synchronized epochCounter.get()
        }
        editorSelectionActive = active
        val next = epochCounter.incrementAndGet()
        voicePartialActive = false
        heldEpoch = -1L
        heldEvents.clear()
        next
    }

    fun bumpEpoch(): Long = synchronized(lock) {
        val next = epochCounter.incrementAndGet()
        voicePartialActive = false
        heldEpoch = -1L
        heldEvents.clear()
        next
    }

    fun resetForNewSession(): Long = synchronized(lock) {
        val now = clockMs()
        val next = epochCounter.incrementAndGet()
        voicePartialActive = false
        typingComposingActive = false
        editorSelectionActive = false
        lastSpeechActivityMs = now
        microDuckUntilMs = Long.MIN_VALUE / 2
        heldEpoch = -1L
        heldEvents.clear()
        next
    }

    fun resetSilenceTimer() = synchronized(lock) {
        lastSpeechActivityMs = clockMs()
    }

    fun recordAudioFrameAmplitude(amplitude: Float) {
        if (amplitude >= SILENCE_AMPLITUDE_THRESHOLD) {
            synchronized(lock) {
                lastSpeechActivityMs = clockMs()
            }
        }
    }

    fun shouldAutoSleepForSilence(isListening: Boolean, mode: KeyboardMode): Boolean {
        if (!isListening || mode != KeyboardMode.TYPING) return false
        val now = clockMs()
        return synchronized(lock) {
            (now - lastSpeechActivityMs) >= TYPING_SILENCE_AUTO_SLEEP_MS
        }
    }

    fun triggerMicroDuck(durationMs: Long = MICRO_DUCK_DURATION_MS) {
        val now = clockMs()
        synchronized(lock) {
            val target = now + durationMs
            if (target > microDuckUntilMs) {
                microDuckUntilMs = target
            }
        }
    }

    fun shouldDuckAudio(): Boolean {
        val now = clockMs()
        return synchronized(lock) {
            now < microDuckUntilMs
        }
    }

    /**
     * Returns either the original [pcm] buffer or a zero-filled [zeroScratch] window
     * when within the ~200ms post-keystroke micro-duck window.
     */
    fun filterPcmForDucking(
        pcm: FloatArray,
        len: Int,
        zeroScratch: FloatArray
    ): FloatArray {
        if (!shouldDuckAudio()) return pcm
        val count = len.coerceAtMost(zeroScratch.size).coerceAtLeast(0)
        Arrays.fill(zeroScratch, 0, count, 0f)
        return zeroScratch
    }

    fun shouldMuteKeySounds(isListening: Boolean, mode: KeyboardMode): Boolean =
        isListening && mode == KeyboardMode.TYPING

    fun onManualCursorJump(): Long = bumpEpoch()

    fun onVoicePartialApplied(hasPartialText: Boolean) {
        synchronized(lock) {
            voicePartialActive = hasPartialText
        }
    }

    /**
     * Called right before executing a manual key/candidate action while voice may be live.
     */
    fun onManualKeyPreDispatch(
        isVoiceActive: Boolean,
        becomesTypingComposing: Boolean,
        isTypingCommit: Boolean
    ): HandoverDirective = synchronized(lock) {
        val now = clockMs()
        lastKeyTapMs = now
        typingComposingActive = becomesTypingComposing

        if (!isVoiceActive) {
            return@synchronized HandoverDirective(
                finalizeVoicePartialBeforeKey = false,
                bumpedEpoch = false,
                newEpoch = epochCounter.get()
            )
        }

        val targetDuck = now + MICRO_DUCK_DURATION_MS
        if (targetDuck > microDuckUntilMs) {
            microDuckUntilMs = targetDuck
        }

        val finalizePartial = voicePartialActive
        if (finalizePartial || isTypingCommit) {
            val nextEpoch = epochCounter.incrementAndGet()
            voicePartialActive = false
            heldEpoch = -1L
            heldEvents.clear()
            return@synchronized HandoverDirective(
                finalizeVoicePartialBeforeKey = finalizePartial,
                bumpedEpoch = true,
                newEpoch = nextEpoch
            )
        }

        HandoverDirective(
            finalizeVoicePartialBeforeKey = false,
            bumpedEpoch = false,
            newEpoch = epochCounter.get()
        )
    }

    fun setTypingComposingActive(active: Boolean) {
        synchronized(lock) {
            typingComposingActive = active
        }
    }

    fun isVoiceHoldActive(): Boolean {
        val now = clockMs()
        return synchronized(lock) {
            typingComposingActive && (now - lastKeyTapMs) < TYPING_IDLE_RELEASE_MS
        }
    }

    fun onIncomingVoiceEvents(
        events: List<VoiceRecognitionEvent>,
        capturedEpoch: Long
    ): VoiceDispatchResult = synchronized(lock) {
        if (capturedEpoch != epochCounter.get()) {
            return@synchronized VoiceDispatchResult.DropStale
        }
        val now = clockMs()
        val hasDeliberateSpeech = events.any {
            (it is VoiceRecognitionEvent.Partial || it is VoiceRecognitionEvent.Commit) &&
                eventHasSpeechContent(it)
        }
        if (editorSelectionActive) {
            if (!hasDeliberateSpeech) {
                return@synchronized VoiceDispatchResult.DropStale
            }
            // Deliberate post-selection speech replaces the active editor selection and exits selection guard.
            editorSelectionActive = false
            typingComposingActive = false
            heldEvents.clear()
            heldEpoch = -1L
            lastSpeechActivityMs = now
            return@synchronized VoiceDispatchResult.Emit(
                events = events,
                finalizeTypingBufferFirst = false,
                replaceSelection = true
            )
        }
        if (events.any { eventHasSpeechContent(it) }) {
            lastSpeechActivityMs = now
        }

        val holdActive = typingComposingActive && (now - lastKeyTapMs) < TYPING_IDLE_RELEASE_MS
        if (holdActive) {
            if (heldEpoch != capturedEpoch) {
                heldEvents.clear()
                heldEpoch = capturedEpoch
            }
            bufferHeldEventsLocked(events)
            return@synchronized VoiceDispatchResult.Held
        }

        val hadPendingTypingBuffer = typingComposingActive
        if (hadPendingTypingBuffer) {
            typingComposingActive = false
        }

        val combined = drainHeldAndAppendLocked(capturedEpoch, events)
        VoiceDispatchResult.Emit(
            events = combined,
            finalizeTypingBufferFirst = hadPendingTypingBuffer
        )
    }

    fun drainReleasedHeldEvents(): VoiceDispatchResult.Emit? = synchronized(lock) {
        if (editorSelectionActive) {
            heldEvents.clear()
            heldEpoch = -1L
            return@synchronized null
        }
        val now = clockMs()
        if (typingComposingActive && (now - lastKeyTapMs) < TYPING_IDLE_RELEASE_MS) {
            return@synchronized null
        }
        if (heldEvents.isEmpty() || heldEpoch != epochCounter.get()) {
            if (heldEpoch != epochCounter.get()) {
                heldEvents.clear()
                heldEpoch = -1L
            }
            return@synchronized null
        }
        val hadPendingTypingBuffer = typingComposingActive
        if (hadPendingTypingBuffer) {
            typingComposingActive = false
        }
        val out = ArrayList(heldEvents)
        heldEvents.clear()
        heldEpoch = -1L
        VoiceDispatchResult.Emit(
            events = out,
            finalizeTypingBufferFirst = hadPendingTypingBuffer
        )
    }

    private fun bufferHeldEventsLocked(incoming: List<VoiceRecognitionEvent>) {
        for (event in incoming) {
            when (event) {
                is VoiceRecognitionEvent.Commit -> {
                    heldEvents.removeAll { it is VoiceRecognitionEvent.Partial }
                    heldEvents.add(event)
                }
                is VoiceRecognitionEvent.Partial -> {
                    heldEvents.removeAll { it is VoiceRecognitionEvent.Partial }
                    heldEvents.add(event)
                }
                is VoiceRecognitionEvent.EndOfUtterance -> Unit
            }
        }
    }

    private fun drainHeldAndAppendLocked(
        capturedEpoch: Long,
        incoming: List<VoiceRecognitionEvent>
    ): List<VoiceRecognitionEvent> {
        if (heldEvents.isEmpty() || heldEpoch != capturedEpoch) {
            heldEvents.clear()
            heldEpoch = -1L
            return incoming
        }
        val out = ArrayList<VoiceRecognitionEvent>(heldEvents.size + incoming.size)
        val incomingHasCommitOrPartial = incoming.any {
            it is VoiceRecognitionEvent.Commit || it is VoiceRecognitionEvent.Partial
        }
        for (held in heldEvents) {
            if (held is VoiceRecognitionEvent.Partial && incomingHasCommitOrPartial) {
                continue
            }
            out.add(held)
        }
        out.addAll(incoming)
        heldEvents.clear()
        heldEpoch = -1L
        return out
    }

    private fun eventHasSpeechContent(event: VoiceRecognitionEvent): Boolean = when (event) {
        is VoiceRecognitionEvent.Commit -> event.text.isNotBlank()
        is VoiceRecognitionEvent.Partial -> event.text.isNotBlank()
        is VoiceRecognitionEvent.EndOfUtterance -> false
    }

    companion object {
        const val MICRO_DUCK_DURATION_MS = 200L
        const val TYPING_IDLE_RELEASE_MS = 600L
        const val TYPING_SILENCE_AUTO_SLEEP_MS = 19_000L
        const val SILENCE_AMPLITUDE_THRESHOLD = 0.08f
    }
}
