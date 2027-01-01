package com.sajjadamin.bikolpo.core.voice

import com.sajjadamin.bikolpo.core.nativebridge.BikolpoNativeBridge
import com.sajjadamin.bikolpo.core.nativebridge.PunctTokenSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Lazy-loaded, memory-bounded on-device auto-punctuation engine backed by
 * pure-Rust SentencePiece Unigram tokenization and pure-Rust INT8 Transformer inference.
 */
class AutoPunctuationEngine : Closeable {
    private val mutex = Mutex()

    @Volatile
    private var nativeHandle: Long = 0L
    private var loadedOnnxPath: String? = null
    private var loadedSpmPath: String? = null

    fun isLoaded(): Boolean = nativeHandle != 0L

    suspend fun unload() = withContext(Dispatchers.Default) {
        mutex.withLock {
            unloadLocked()
        }
    }

    override fun close() {
        unloadLocked()
    }

    /**
     * Restores punctuation on [text] for supported languages (`bn`, `en`, `ar`, `hi`).
     * Returns [text] unchanged on unsupported languages (`ur`), missing pack files,
     * error, or any word-integrity verification mismatch.
     */
    suspend fun punctuate(
        text: String,
        language: String,
        onnxModelFile: File,
        spmModelFile: File,
        autoEndSentence: Boolean,
        isFinalStopOrPause: Boolean,
        startsAtSentenceBoundary: Boolean = true
    ): String {
        if (!isLanguageSupported(language) || text.isBlank()) return text
        if (!onnxModelFile.isFile || onnxModelFile.length() <= 0L) return text
        if (!spmModelFile.isFile || spmModelFile.length() <= 0L) return text

        return withContext(Dispatchers.Default) {
            mutex.withLock {
                try {
                    val handle = ensureLoadedLocked(
                        onnxModelFile.absolutePath,
                        spmModelFile.absolutePath
                    )
                    if (handle == 0L) return@withLock text
                    BikolpoNativeBridge.nativePunctRun(
                        handle = handle,
                        text = text,
                        lang = language,
                        autoEndSentence = autoEndSentence,
                        isFinalStopOrPause = isFinalStopOrPause,
                        startsAtSentenceBoundary = startsAtSentenceBoundary
                    )
                } catch (_: Throwable) {
                    text
                }
            }
        }
    }

    private fun ensureLoadedLocked(onnxPath: String, spmPath: String): Long {
        if (nativeHandle != 0L && loadedOnnxPath == onnxPath && loadedSpmPath == spmPath) {
            return nativeHandle
        }
        unloadLocked()
        val handle = BikolpoNativeBridge.nativePunctLoad(onnxPath, spmPath)
        if (handle != 0L) {
            nativeHandle = handle
            loadedOnnxPath = onnxPath
            loadedSpmPath = spmPath
        }
        return handle
    }

    private fun unloadLocked() {
        val handle = nativeHandle
        nativeHandle = 0L
        loadedOnnxPath = null
        loadedSpmPath = null
        if (handle != 0L) {
            runCatching { BikolpoNativeBridge.nativePunctClose(handle) }
        }
    }

    companion object {
        const val IDLE_UNLOAD_TIMEOUT_MS = 75_000L

        val SUPPORTED_LANGUAGES = setOf("bn", "en", "ar", "hi")

        // Matches punct_47lang/config.yaml post_labels exact indices.
        val POST_LABELS = arrayOf(
            "",     // 0: <NULL>
            ".",    // 1
            ",",    // 2
            "?",    // 3
            "？",   // 4
            "，",   // 5
            "。",   // 6
            "、",   // 7
            "・",   // 8
            "।",    // 9
            "؟",    // 10
            "،",    // 11
            ";",    // 12
            "።",    // 13
            "፣",    // 14
            "፧"     // 15
        )

        private val TRAILING_SENTENCE_END_MARKS = setOf(".", "।", "۔", "。")
        private val SENTENCE_END_MARKS = setOf(".", "।", "۔", "!", "?", "؟", "。", "？", "፧")
        private val WHITESPACE_RX = Regex("\\s+")
        private val PUNCT_STRIP_RX = Regex("[.,;:!?।॥…\\-—\"'“”‘’()؟،]+")
        private val EXISTING_MARKS_RX = Regex("[.,;:!?।॥…\\-—\"'“”‘’؟،]+")
        private val ASR_PUNCT_NORM_RULES = listOf(
            "।." to "।",
            ".।" to "।",
            "।।" to "।"
        )

        fun isLanguageSupported(langCode: String): Boolean =
            langCode.trim().lowercase() in SUPPORTED_LANGUAGES

        data class PunctuationWindowSlice(
            val targetSegment: String,
            val leadingWhitespace: String,
            val coreText: String,
            val trailingWhitespace: String,
            val startsAtSentenceBoundary: Boolean
        )

        /**
         * Extracts up to [maxWords] (within the last [maxChars]) from the current voice session's
         * committed tail before the cursor without cutting across a leading word or paragraph break.
         */
        fun extractWindowForPunctuation(
            beforeCursor: String,
            sessionCommittedChars: Int,
            maxChars: Int = 180,
            maxWords: Int = 45
        ): PunctuationWindowSlice? {
            if (beforeCursor.isEmpty() || sessionCommittedChars <= 0) return null
            val avail = minOf(beforeCursor.length, sessionCommittedChars, maxChars)
            if (avail <= 0) return null

            var start = beforeCursor.length - avail
            val lastNewline = beforeCursor.lastIndexOf('\n')
            if (lastNewline >= start) {
                start = lastNewline + 1
            }

            // Sentence-boundary locking: never strip or re-punctuate settled terminal marks
            // (।, ?, !, ., ؟, ۔, etc.) except decimal dots inside numbers (e.g. 3.5).
            var scanIdx = beforeCursor.length - 1
            while (scanIdx >= start) {
                val ch = beforeCursor[scanIdx]
                val isDecimalDot = ch == '.' &&
                    scanIdx > 0 &&
                    scanIdx + 1 < beforeCursor.length &&
                    beforeCursor[scanIdx - 1].isDigit() &&
                    beforeCursor[scanIdx + 1].isDigit()
                if (!isDecimalDot && ch.toString() in SENTENCE_END_MARKS) {
                    start = scanIdx + 1
                    break
                }
                scanIdx--
            }
            if (start >= beforeCursor.length) return null

            if (start > 0 && !beforeCursor[start - 1].isWhitespace() &&
                beforeCursor[start - 1].toString() !in SENTENCE_END_MARKS
            ) {
                while (start < beforeCursor.length && !beforeCursor[start].isWhitespace()) {
                    start++
                }
            }
            if (start >= beforeCursor.length) return null

            var targetSegment = beforeCursor.substring(start)
            val rawWords = targetSegment.trim().split(WHITESPACE_RX).filter { it.isNotEmpty() }
            if (rawWords.size > maxWords) {
                val dropCount = rawWords.size - maxWords
                var wordsSeen = 0
                var idx = 0
                while (idx < targetSegment.length && wordsSeen < dropCount) {
                    while (idx < targetSegment.length && targetSegment[idx].isWhitespace()) idx++
                    while (idx < targetSegment.length && !targetSegment[idx].isWhitespace()) idx++
                    wordsSeen++
                }
                start += idx
                if (start >= beforeCursor.length) return null
                targetSegment = beforeCursor.substring(start)
            }

            if (targetSegment.isBlank()) return null

            var leadLen = 0
            while (leadLen < targetSegment.length && targetSegment[leadLen].isWhitespace()) leadLen++
            var trailLen = 0
            while (trailLen < targetSegment.length - leadLen &&
                targetSegment[targetSegment.length - 1 - trailLen].isWhitespace()
            ) {
                trailLen++
            }
            val leadingWs = targetSegment.substring(0, leadLen)
            val trailingWs = targetSegment.substring(targetSegment.length - trailLen)
            val core = targetSegment.substring(leadLen, targetSegment.length - trailLen)
            if (core.isEmpty()) return null

            val contextBeforeSlice = beforeCursor.substring(0, start)
                .trimEnd { it == ' ' || it == '\t' || it == '\u00A0' }
            val startsAtSentenceBoundary = contextBeforeSlice.isEmpty() ||
                contextBeforeSlice.last() == '\n' ||
                contextBeforeSlice.last().toString() in SENTENCE_END_MARKS

            return PunctuationWindowSlice(
                targetSegment = targetSegment,
                leadingWhitespace = leadingWs,
                coreText = core,
                trailingWhitespace = trailingWs,
                startsAtSentenceBoundary = startsAtSentenceBoundary
            )
        }

        /**
         * Preserves lightweight ASR punctuation normalization even when experimental
         * Auto-Punctuation is turned OFF.
         */
        fun normalizeBasicAsrPunctuation(text: String): String {
            if (text.isEmpty()) return text
            var out = text
            for ((src, dst) in ASR_PUNCT_NORM_RULES) {
                while (out.contains(src)) {
                    out = out.replace(src, dst)
                }
            }
            return out
        }

        fun stripPunctuationPreservingNumbers(text: String): String {
            if (text.isBlank()) return ""
            val replaced = EXISTING_MARKS_RX.replace(text) { match ->
                val value = match.value
                val start = match.range.first
                val endExclusive = match.range.last + 1
                if ((value == "." || value == "," || value == ":") &&
                    start > 0 &&
                    endExclusive < text.length &&
                    text[start - 1].isDigit() &&
                    text[endExclusive].isDigit()
                ) {
                    value
                } else {
                    " "
                }
            }
            return WHITESPACE_RX.replace(replaced, " ").trim()
        }

        fun normalizedWordSequence(text: String): List<String> {
            if (text.isBlank()) return emptyList()
            val stripped = PUNCT_STRIP_RX.replace(text, " ")
            return WHITESPACE_RX.replace(stripped, " ")
                .trim()
                .split(' ')
                .filter { it.isNotEmpty() }
        }

        fun verifyWordIntegrity(sourceText: String, punctuatedText: String, language: String): Boolean {
            val srcWords = normalizedWordSequence(sourceText)
            val dstWords = normalizedWordSequence(punctuatedText)
            if (srcWords.size != dstWords.size) return false
            val allowAsciiCase = language.trim().lowercase() == "en"
            for (i in srcWords.indices) {
                val src = srcWords[i]
                val dst = dstWords[i]
                if (src == dst) continue
                if (!allowAsciiCase) return false
                val srcHasUpper = src.any { it in 'A'..'Z' }
                if (srcHasUpper || !src.equals(dst, ignoreCase = true)) {
                    return false
                }
            }
            return true
        }

        /**
         * Maps token-level model predictions onto exact [originalWords] while honoring
         * casing rules and [allowTrailingSentenceEnd] / [isFinalStopOrPause].
         */
        fun applyPunctuationPredictions(
            originalWords: List<String>,
            wordSpans: List<PunctTokenSpan>,
            postPredIds: IntArray,
            capPreds: Array<BooleanArray>?,
            language: String,
            allowTrailingSentenceEnd: Boolean,
            isFinalStopOrPause: Boolean,
            startsAtSentenceBoundary: Boolean = true
        ): String {
            if (originalWords.isEmpty() || originalWords.size != wordSpans.size) {
                return originalWords.joinToString(" ")
            }

            val lang = language.trim().lowercase()
            val sb = StringBuilder(originalWords.sumOf { it.length + 3 })
            var previousMarkWasSentenceEnd = false

            for (i in originalWords.indices) {
                if (i > 0) sb.append(' ')
                val orig = originalWords[i]
                val span = wordSpans[i]

                val renderedWord = if (lang == "en" && orig.all { it in 'a'..'z' }) {
                    val capRow = capPreds?.getOrNull(span.firstSeqIdx)
                    val modelWantsCap = capRow != null &&
                        ((capRow.getOrNull(0) == true) || (capRow.getOrNull(1) == true))
                    val allowedByPosition = i > 0 || startsAtSentenceBoundary
                    val shouldCap = orig == "i" || previousMarkWasSentenceEnd || (allowedByPosition && modelWantsCap)
                    if (shouldCap) {
                        orig.replaceFirstChar { it.uppercaseChar() }
                    } else {
                        orig
                    }
                } else {
                    orig
                }
                sb.append(renderedWord)

                val rawLabelId = postPredIds.getOrNull(span.lastSeqIdx) ?: 0
                val rawMark = normalizeLabelForLanguage(
                    rawLabel = POST_LABELS.getOrElse(rawLabelId) { "" },
                    language = lang
                )

                val finalMark = if (i == originalWords.lastIndex &&
                    rawMark in TRAILING_SENTENCE_END_MARKS &&
                    !(allowTrailingSentenceEnd && isFinalStopOrPause)
                ) {
                    ""
                } else {
                    rawMark
                }

                if (finalMark.isNotEmpty()) {
                    sb.append(finalMark)
                }
                previousMarkWasSentenceEnd = finalMark in SENTENCE_END_MARKS
            }
            return sb.toString()
        }

        private fun normalizeLabelForLanguage(rawLabel: String, language: String): String {
            if (rawLabel.isEmpty()) return ""
            return when (rawLabel) {
                ".", "。" -> if (language == "bn" || language == "hi") "।" else "."
                "।" -> if (language == "en") "." else "।"
                ",", "،", "、" -> if (language == "ar") "،" else ","
                "?", "؟", "？" -> if (language == "ar") "؟" else "?"
                ";", "؛" -> ";"
                else -> ""
            }
        }
    }
}
