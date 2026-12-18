package com.tlt.translator.api

import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ScriptMode
import com.tlt.translator.data.TranslationTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBuilderTest {

    @Test
    fun manhuaSideBySideSystemPromptKeepsHtmlRules() {
        val prompt = PromptBuilder.buildSystemInstruction(
            mode = ScriptMode.SIDE_BY_SIDE,
            comicType = ComicType.MANHUA,
            userGlossary = "",
            toneStyle = TranslationTone.NATURAL,
        )

        assertTrue(prompt.contains("Scanlation Translator"))
        assertTrue(prompt.contains("Reading Order - Manhua / Webtoon Top-to-Bottom"))
        assertTrue(prompt.contains("উপর থেকে নিচে (Top-to-Bottom)"))
        assertTrue(prompt.contains("বাম দিক থেকে ডান দিকে (Left-to-Right)"))
        assertTrue(prompt.contains("কখনোই ডান-থেকে-বাম (মাঙ্গা রুল) অনুসরণ করবে না।"))
        assertTrue(prompt.contains("২. **ভাষা ও SFX শনাক্তকরণ"))
        assertTrue(prompt.contains("Natural & Conversational"))
        assertTrue(prompt.contains("১০০% কথ্য চলিত বাংলায়"))
        assertTrue(prompt.contains("সাধু ভাষা"))
        assertTrue(prompt.contains("প্রাণবন্ত বাংলা SFX অনুবাদ"))
        assertTrue(prompt.contains("ドキドキ -> ধুকপুক"))
        assertTrue(prompt.contains("কনসিস্টেন্সি (ধারাবাহিকতা)"))
        assertTrue(prompt.contains("৬. **আউটপুট ফরম্যাট"))
        assertTrue(prompt.contains("মূল টেক্সট বা SFX"))
        assertTrue(prompt.contains("বাংলা অনুবাদ বা বাংলা SFX"))
        assertFalse(prompt.contains(">>>"))
        assertFalse(prompt.contains("শুধু ওসিআর"))
    }

    @Test
    fun mangaActionWithGlossaryUsesRightToLeftAndStrictGlossary() {
        val prompt = PromptBuilder.buildSystemInstruction(
            mode = ScriptMode.SIDE_BY_SIDE,
            comicType = ComicType.MANGA,
            userGlossary = "MC = তুই; Luffy = লুফি",
            toneStyle = TranslationTone.ACTION,
        )

        assertTrue(prompt.contains("Reading Order - Manga Right-to-Left"))
        assertTrue(prompt.contains("ডান দিক থেকে বাম দিকে (Right-to-Left)"))
        assertTrue(prompt.contains("Action & Dramatic"))
        assertTrue(prompt.contains("নাটকীয় চলিত বাংলা"))
        assertTrue(prompt.contains("বাধ্যতামূলক চরিত্রের নাম ও কনসিস্টেন্সি নোট"))
        assertTrue(prompt.contains(">>> MC = তুই; Luffy = লুফি <<<"))
        assertFalse(prompt.contains("Manhua / Webtoon"))
        assertFalse(prompt.contains("Natural & Conversational"))
        assertFalse(prompt.contains("Soft and Lovely"))
    }

    @Test
    fun romanceAndLiteralTonesArePresent() {
        val romance = PromptBuilder.buildSystemInstruction(
            ScriptMode.SIDE_BY_SIDE, ComicType.MANHUA, "", TranslationTone.ROMANCE,
        )
        val literal = PromptBuilder.buildSystemInstruction(
            ScriptMode.SIDE_BY_SIDE, ComicType.MANGA, "", TranslationTone.LITERAL,
        )

        assertTrue(romance.contains("Soft and Lovely"))
        assertTrue(romance.contains("রোমান্টিক, কোমল, মিষ্টি"))
        assertTrue(literal.contains("Literal & Accurate"))
        assertTrue(literal.contains("আক্ষরিক ও পুঙ্খানুপুঙ্খ"))
    }

    @Test
    fun ocrOnlyIgnoresToneAndGlossary() {
        val prompt = PromptBuilder.buildSystemInstruction(
            mode = ScriptMode.OCR_ONLY,
            comicType = ComicType.MANHUA,
            userGlossary = "গ্লোসারি শব্দ",
            toneStyle = TranslationTone.ROMANCE,
        )

        assertTrue(prompt.contains("Reading Order - Manhua / Webtoon Top-to-Bottom"))
        assertTrue(prompt.contains("৩. **আউটপুট ফরম্যাট (শুধু ওসিআর):**"))
        assertTrue(prompt.contains("কোনো বাংলা অনুবাদ বা অতিরিক্ত ব্যাখ্যা লিখবে না"))
        assertFalse(prompt.contains("গ্লোসারি শব্দ"))
        assertFalse(prompt.contains("রোমান্স"))
        assertFalse(prompt.contains("ট্রান্সলেশন ধরন"))
        assertFalse(prompt.contains("৬. **আউটপুট ফরম্যাট"))
    }

    @Test
    fun toneLabelsMatchHtmlOptions() {
        assertEquals(
            "Natural & Conversational (পড়ার উপযোগী সাবলীল বাংলা)",
            PromptBuilder.toneLabel(TranslationTone.NATURAL),
        )
        assertEquals(
            "Action & Dramatic (নাটকীয় ও অ্যাকশন উপযোগী)",
            PromptBuilder.toneLabel(TranslationTone.ACTION),
        )
        assertEquals(
            "Soft and Lovely (রোমান্স স্টোরি ও প্লট উপযোগী)",
            PromptBuilder.toneLabel(TranslationTone.ROMANCE),
        )
        assertEquals(
            "Literal & Accurate (আক্ষরিক ও পুঙ্খানুপুঙ্খ)",
            PromptBuilder.toneLabel(TranslationTone.LITERAL),
        )
    }

    @Test
    fun userPromptCarriesPageGlossaryAndOrderInstruction() {
        val prompt = PromptBuilder.buildUserPrompt(
            mode = ScriptMode.SIDE_BY_SIDE,
            comicType = ComicType.MANHUA,
            tone = TranslationTone.NATURAL,
            pageNumber = 2,
            fileName = "Page 2.png",
            userGlossary = "সেনপাই = ভাইয়া",
            previousPagesContext = "",
        )

        assertTrue(prompt.startsWith("এটি চ্যাপ্টারের পেজ নম্বর 2 (ফাইল: Page 2.png)।"))
        assertTrue(prompt.contains("\"Natural & Conversational (পড়ার উপযোগী সাবলীল বাংলা)\""))
        assertTrue(prompt.contains("উপর থেকে নিচে (Top-to-Bottom) এবং বাম থেকে ডানে"))
        assertTrue(prompt.contains("[অবশ্যই পালনীয় চরিত্রের নাম ও কনসিস্টেন্সি নোট — এটি ভঙ্গ করা যাবে না]:"))
        assertTrue(prompt.contains("সেনপাই = ভাইয়া"))
        assertFalse(prompt.contains("আগের পেজগুলোর অনুবাদের রেফারেন্স"))
    }

    @Test
    fun userPromptUsesOnlyLast1500CharsOfPreviousContext() {
        val previousContext = "OLD-" + "ক".repeat(2_000) + "-TAIL"
        val prompt = PromptBuilder.buildUserPrompt(
            mode = ScriptMode.SIDE_BY_SIDE,
            comicType = ComicType.MANGA,
            tone = TranslationTone.LITERAL,
            pageNumber = 3,
            fileName = "Page 3.jpg",
            userGlossary = "",
            previousPagesContext = previousContext,
        )

        val marker = "আগের পেজগুলোর অনুবাদের রেফারেন্স"
        assertTrue(prompt.contains(marker))
        assertTrue(prompt.contains("ডান থেকে বাম (Right-to-Left) এবং উপর থেকে নিচে"))
        assertFalse(prompt.contains("OLD-"))
        assertTrue(prompt.endsWith(previousContext.takeLast(PromptBuilder.CONTEXT_WINDOW_CHARS)))
        assertTrue(prompt.substringAfter(marker).length > 1_500)
    }

    @Test
    fun ocrOnlyUserPromptSkipsPreviousContext() {
        val prompt = PromptBuilder.buildUserPrompt(
            mode = ScriptMode.OCR_ONLY,
            comicType = ComicType.MANGA,
            tone = TranslationTone.ACTION,
            pageNumber = 1,
            fileName = "001.jpg",
            userGlossary = "Luffy = লুফি",
            previousPagesContext = "PREVIOUS-PAGE-CONTEXT",
        )

        assertTrue(prompt.contains("Luffy = লুফি"))
        assertFalse(prompt.contains("PREVIOUS-PAGE-CONTEXT"))
        assertFalse(prompt.contains("আগের পেজগুলোর অনুবাদের রেফারেন্স"))
    }

    @Test
    fun pageBlocksAndContextUseEnglishHeaders() {
        assertEquals(
            "--- Page 1 (Page 1.jpg) ---\n\nHello\n\n\n",
            PromptBuilder.formatPageBlock(1, "Page 1.jpg", "Hello"),
        )
        val context = PromptBuilder.appendPageContext("", 1, "Hello")
        assertEquals("\n--- Page 1 ---\nHello", context)
        val extended = PromptBuilder.appendPageContext(context, 2, "World")
        assertEquals("\n--- Page 1 ---\nHello\n--- Page 2 ---\nWorld", extended)
    }
}
