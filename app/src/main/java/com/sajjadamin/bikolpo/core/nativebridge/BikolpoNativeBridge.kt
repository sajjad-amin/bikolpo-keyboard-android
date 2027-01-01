package com.sajjadamin.bikolpo.core.nativebridge

object BikolpoNativeBridge {
    init {
        System.loadLibrary("bikolpo_jni")
    }

    // --- Voice Engine ---

    @JvmStatic
    external fun nativeVoiceLoad(voicePackPath: String, vadPath: String, threads: Int): Long

    @JvmStatic
    external fun nativeVoiceFree(handle: Long)

    @JvmStatic
    external fun nativeVoiceSetIsolationMode(handle: Long, mode: Int)

    @JvmStatic
    external fun nativeVoiceSessionNew(handle: Long, language: String, beamSize: Int): Long

    @JvmStatic
    external fun nativeVoiceSessionPush(sessionHandle: Long, pcm: FloatArray, len: Int): String

    @JvmStatic
    external fun nativeVoiceSessionFinish(sessionHandle: Long): String

    @JvmStatic
    external fun nativeVoiceSessionFree(sessionHandle: Long)

    // --- Bangla Typing Engine ---

    @JvmStatic
    external fun nativeTypingCreate(dataDir: String): Long

    @JvmStatic
    external fun nativeTypingSuggest(handle: Long, asciiInput: String): String

    @JvmStatic
    external fun nativeTypingPredictBangla(handle: Long, banglaPrefix: String): String

    @JvmStatic
    external fun nativeTypingPredictNext(
        handle: Long,
        prev3: String,
        prev2: String,
        prev1: String,
        language: String
    ): String

    @JvmStatic
    external fun nativeTypingLearnSequence(
        handle: Long,
        prev3: String,
        prev2: String,
        prev1: String,
        nextWord: String,
        language: String
    )

    @JvmStatic
    external fun nativeTypingFlush(handle: Long)

    @JvmStatic
    external fun nativeTypingExportProfile(handle: Long): String

    @JvmStatic
    external fun nativeTypingImportProfile(handle: Long, payload: String, merge: Boolean): String

    @JvmStatic
    external fun nativeTypingReloadLearned(handle: Long)

    @JvmStatic
    external fun nativeTypingClearLearned(handle: Long)

    @JvmStatic
    external fun nativeTypingLearn(handle: Long, asciiInput: String, chosenWord: String)

    @JvmStatic
    external fun nativeTypingSuggestHindi(handle: Long, asciiInput: String): String

    @JvmStatic
    external fun nativeTypingLearnHindi(handle: Long, asciiInput: String, chosenWord: String)

    @JvmStatic
    external fun nativeTypingSuggestUrdu(handle: Long, asciiInput: String): String

    @JvmStatic
    external fun nativeTypingLearnUrdu(handle: Long, asciiInput: String, chosenWord: String)

    @JvmStatic
    external fun nativeTypingSuggestEnglish(
        handle: Long,
        currentWord: String,
        prevWordsJson: String
    ): String

    @JvmStatic
    external fun nativeTypingCorrectWord(
        handle: Long,
        word: String,
        prev3: String,
        prev2: String,
        prev1: String,
        language: String
    ): String

    @JvmStatic
    external fun nativeTypingLearnCorrection(
        handle: Long,
        originalWord: String,
        chosenWord: String,
        prev3: String,
        prev2: String,
        prev1: String,
        language: String
    )

    @JvmStatic
    external fun nativeTypingFree(handle: Long)

    // --- Pure-Rust Auto-Punctuation Engine ---

    @JvmStatic
    external fun nativePunctLoad(modelPath: String, spmPath: String): Long

    @JvmStatic
    external fun nativePunctRun(
        handle: Long,
        text: String,
        lang: String,
        autoEndSentence: Boolean,
        isFinalStopOrPause: Boolean,
        startsAtSentenceBoundary: Boolean
    ): String

    @JvmStatic
    external fun nativePunctClose(handle: Long)
}

data class PunctTokenSpan(
    val firstSeqIdx: Int,
    val lastSeqIdx: Int
)
