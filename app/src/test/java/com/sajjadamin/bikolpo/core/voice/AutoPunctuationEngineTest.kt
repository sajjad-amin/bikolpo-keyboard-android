package com.sajjadamin.bikolpo.core.voice

import com.sajjadamin.bikolpo.core.nativebridge.PunctTokenSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPunctuationEngineTest {

    @Test
    fun supportsBnEnArHiAndNoOpsForUrdu() {
        assertTrue(AutoPunctuationEngine.isLanguageSupported("bn"))
        assertTrue(AutoPunctuationEngine.isLanguageSupported("en"))
        assertTrue(AutoPunctuationEngine.isLanguageSupported("ar"))
        assertTrue(AutoPunctuationEngine.isLanguageSupported("hi"))
        assertFalse(AutoPunctuationEngine.isLanguageSupported("ur"))
        assertFalse(AutoPunctuationEngine.isLanguageSupported("fr"))
    }

    @Test
    fun basicAsrNormalizationHandlesStackedPeriodsAndDandas() {
        assertEquals("আমি যাব। তুমি?", AutoPunctuationEngine.normalizeBasicAsrPunctuation("আমি যাব।. তুমি?"))
        assertEquals("ভালো।", AutoPunctuationEngine.normalizeBasicAsrPunctuation("ভালো.।"))
        assertEquals("ঠিক আছে।", AutoPunctuationEngine.normalizeBasicAsrPunctuation("ঠিক আছে।।।"))
    }

    @Test
    fun autoEndSentenceFalseSuppressesTrailingPeriodOrDandaWhilePreservingMidTextAndQuestions() {
        // 5 words, tokens [1..5] after BOS (0)
        val words = listOf("আমি", "যাব", "তুমি", "সাথে", "আসবে")
        val spans = listOf(
            PunctTokenSpan(1, 1),
            PunctTokenSpan(2, 2),
            PunctTokenSpan(3, 3),
            PunctTokenSpan(4, 4),
            PunctTokenSpan(5, 5)
        )
        // postPredIds: index 2 = "।" (9), index 5 = "।" (9) at trailing word
        val postIdsDandaEnd = intArrayOf(0, 0, 9, 0, 0, 9)

        val midOnly = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postIdsDandaEnd,
            capPreds = null,
            language = "bn",
            allowTrailingSentenceEnd = false,
            isFinalStopOrPause = true
        )
        assertEquals("আমি যাব। তুমি সাথে আসবে", midOnly)

        // When allowTrailingSentenceEnd == true & final stop/pause == false -> still suppressed
        val pauseFalse = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postIdsDandaEnd,
            capPreds = null,
            language = "bn",
            allowTrailingSentenceEnd = true,
            isFinalStopOrPause = false
        )
        assertEquals("আমি যাব। তুমি সাথে আসবে", pauseFalse)

        // When allowTrailingSentenceEnd == true & final stop/pause == true -> appends trailing danda
        val finalDanda = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postIdsDandaEnd,
            capPreds = null,
            language = "bn",
            allowTrailingSentenceEnd = true,
            isFinalStopOrPause = true
        )
        assertEquals("আমি যাব। তুমি সাথে আসবে।", finalDanda)

        // Question marks are kept on final words even when autoEndSentence == false
        val postIdsQuestionEnd = intArrayOf(0, 0, 2, 0, 0, 3) // "," at word 1, "?" at last word
        val questionOut = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postIdsQuestionEnd,
            capPreds = null,
            language = "bn",
            allowTrailingSentenceEnd = false,
            isFinalStopOrPause = false
        )
        assertEquals("আমি যাব, তুমি সাথে আসবে?", questionOut)
    }

    @Test
    fun wordIntegrityGuardPreservesMixedCaseAcronymsAndRejectsAlteredWords() {
        // Bangla code-mixing with "API" and "deadline": disables cap_preds for Bangla and preserves API casing.
        val words = listOf("আজকে", "আমরা", "API", "deadline", "নিয়ে", "কথা", "বলব")
        val spans = words.indices.map { i -> PunctTokenSpan(i + 1, i + 1) }
        val postIds = intArrayOf(0, 0, 0, 0, 0, 0, 0, 9)
        val caps = Array(8) { BooleanArray(16) { true } }

        val bnMixed = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postIds,
            capPreds = caps,
            language = "bn",
            allowTrailingSentenceEnd = true,
            isFinalStopOrPause = true
        )
        assertEquals("আজকে আমরা API deadline নিয়ে কথা বলব।", bnMixed)
        assertTrue(AutoPunctuationEngine.verifyWordIntegrity("আজকে আমরা API deadline নিয়ে কথা বলব", bnMixed, "bn"))

        // English preserves "API" while allowing sentence-initial lowercase capitalization
        val enWords = listOf("check", "the", "API", "today")
        val enSpans = enWords.indices.map { i -> PunctTokenSpan(i + 1, i + 1) }
        val enPost = intArrayOf(0, 0, 0, 0, 1)
        val enCaps = Array(5) { idx ->
            BooleanArray(16).also { arr ->
                if (idx == 1) arr[1] = true
            }
        }
        val enOut = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = enWords,
            wordSpans = enSpans,
            postPredIds = enPost,
            capPreds = enCaps,
            language = "en",
            allowTrailingSentenceEnd = true,
            isFinalStopOrPause = true,
            startsAtSentenceBoundary = true
        )
        assertEquals("Check the API today.", enOut)
        assertTrue(AutoPunctuationEngine.verifyWordIntegrity("check the API today", enOut, "en"))

        // Integrity check rejects altered spelling, dropped words, or unwanted BN/EN casing corruption
        assertFalse(AutoPunctuationEngine.verifyWordIntegrity("আমি যাব", "আমি যামু।", "bn"))
        assertFalse(AutoPunctuationEngine.verifyWordIntegrity("use API key", "use api key.", "en"))
        assertFalse(AutoPunctuationEngine.verifyWordIntegrity("one two three", "one three", "en"))

        // Decimal/time dots stay intact during punctuation stripping
        assertEquals("price is 3.14 at 10:30 now", AutoPunctuationEngine.stripPunctuationPreservingNumbers("price is 3.14, at 10:30 now."))
    }

    @Test
    fun slidingWindowRespectsParagraphBreaksWordBoundariesAndLimits() {
        val text = "First paragraph.\nআমি আজকে ঢাকা যাব আর তুমি"
        val slice = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = text,
            sessionCommittedChars = text.length,
            maxChars = 180,
            maxWords = 45
        )
        assertNotNull(slice)
        assertEquals("আমি আজকে ঢাকা যাব আর তুমি", slice!!.coreText)
        assertTrue(slice.startsAtSentenceBoundary)

        // Caps at maxWords while trimming clean whole words and detecting mid-sentence start
        val longSentence = "one two three four five six"
        val shortSlice = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = longSentence,
            sessionCommittedChars = longSentence.length,
            maxChars = 180,
            maxWords = 3
        )
        assertNotNull(shortSlice)
        assertEquals("four five six", shortSlice!!.coreText)
        assertFalse(shortSlice.startsAtSentenceBoundary)

        assertNull(AutoPunctuationEngine.extractWindowForPunctuation("hello", sessionCommittedChars = 0))
    }

    @Test
    fun expandedBanglaOpenTailWindowAndPunctuationStrippingWorkTogether() {
        val openTail = "আমি আজকে সকালে অফিসে গিয়েছিলাম, রাস্তায় অনেক যানজট ছিল তাই পৌঁছাতে একটু দেরি হয়েছে তুমি কখন আসবে"
        val slice = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = openTail,
            sessionCommittedChars = openTail.length,
            maxChars = 450,
            maxWords = 55
        )
        assertNotNull(slice)
        assertEquals(openTail, slice!!.coreText)

        // Stripping stale non-terminal marks prepares clean words for re-punctuation.
        val stripped = AutoPunctuationEngine.stripPunctuationPreservingNumbers(slice.coreText)
        assertFalse(stripped.contains(","))
        assertEquals(openTail.replace(",", ""), stripped)

        // Mid-paragraph । and trailing ? are preserved even when allowTrailingSentenceEnd == false.
        val words = listOf("আমি", "যাব", "তুমি", "কখন", "আসবে")
        val spans = listOf(
            PunctTokenSpan(1, 1),
            PunctTokenSpan(2, 2),
            PunctTokenSpan(3, 3),
            PunctTokenSpan(4, 4),
            PunctTokenSpan(5, 5)
        )
        val postPreds = intArrayOf(0, 0, 9, 0, 0, 3)
        val out = AutoPunctuationEngine.applyPunctuationPredictions(
            originalWords = words,
            wordSpans = spans,
            postPredIds = postPreds,
            capPreds = null,
            language = "bn",
            allowTrailingSentenceEnd = false,
            isFinalStopOrPause = false
        )
        assertEquals("আমি যাব। তুমি কখন আসবে?", out)
    }

    @Test
    fun sentenceBoundaryLockingPreservesSettledTerminalMarksAndIgnoresDecimalDots() {
        // Case 1: Settled question stays locked — nothing new after '?' returns null.
        val settled = "কি অবস্থা তোমাদের?"
        assertNull(
            AutoPunctuationEngine.extractWindowForPunctuation(
                beforeCursor = settled,
                sessionCommittedChars = settled.length,
                maxChars = 450,
                maxWords = 55
            )
        )

        // Case 2: Subsequent utterance after '?' ONLY extracts the open tail ("সবকিছু ঠিকঠাক").
        val nextUtterance = "কি অবস্থা তোমাদের? সবকিছু ঠিকঠাক"
        val tailSlice = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = nextUtterance,
            sessionCommittedChars = nextUtterance.length,
            maxChars = 450,
            maxWords = 55
        )
        assertNotNull(tailSlice)
        assertEquals(" ", tailSlice!!.leadingWhitespace)
        assertEquals("সবকিছু ঠিকঠাক", tailSlice.coreText)
        assertTrue(tailSlice.startsAtSentenceBoundary)

        // Case 3: Decimal dot inside "3.5" does NOT act as a terminal sentence lock.
        val withDecimal = "The rating is 3.5 today"
        val decimalSlice = AutoPunctuationEngine.extractWindowForPunctuation(
            beforeCursor = withDecimal,
            sessionCommittedChars = withDecimal.length,
            maxChars = 450,
            maxWords = 55
        )
        assertNotNull(decimalSlice)
        assertEquals("The rating is 3.5 today", decimalSlice!!.coreText)
    }
}
