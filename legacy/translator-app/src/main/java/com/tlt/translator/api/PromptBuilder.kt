package com.tlt.translator.api

import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ScriptMode
import com.tlt.translator.data.TranslationTone

/**
 * Port of the original HTML app's prompt engine. The Bengali rules, reading
 * order, tone descriptions, glossary handling, 1,500-character context window
 * and output block format are kept intact.
 */
object PromptBuilder {

    const val CONTEXT_WINDOW_CHARS = 1500

    fun toneLabel(tone: TranslationTone): String = when (tone) {
        TranslationTone.NATURAL -> "Natural & Conversational (পড়ার উপযোগী সাবলীল বাংলা)"
        TranslationTone.ACTION -> "Action & Dramatic (নাটকীয় ও অ্যাকশন উপযোগী)"
        TranslationTone.ROMANCE -> "Soft and Lovely (রোমান্স স্টোরি ও প্লট উপযোগী)"
        TranslationTone.LITERAL -> "Literal & Accurate (আক্ষরিক ও পুঙ্খানুপুঙ্খ)"
    }

    fun buildSystemInstruction(
        mode: ScriptMode,
        comicType: ComicType,
        userGlossary: String,
        toneStyle: TranslationTone,
    ): String {
        val readingOrderRule = when (comicType) {
            ComicType.MANHUA ->
                "১. **পড়ার ক্রম (Reading Order - Manhua / Webtoon Top-to-Bottom):** এটি একটি মানহুয়া/ওয়েবটুন। প্রতিটি প্যানেল, স্পিচ বাবল এবং সাউন্ড ইফেক্ট (SFX) অবশ্যই **উপর থেকে নিচে (Top-to-Bottom)** এবং একই সারিতে থাকলে **বাম দিক থেকে ডান দিকে (Left-to-Right)** ক্রমানুসারে সাজাবে। কখনোই ডান-থেকে-বাম (মাঙ্গা রুল) অনুসরণ করবে না।"

            ComicType.MANGA ->
                "১. **পড়ার ক্রম (Reading Order - Manga Right-to-Left):** এটি একটি জাপানিজ মাঙ্গা। প্রতিটি পেজের প্যানেল, স্পিচ বাবল এবং সাউন্ড ইফেক্ট (SFX) অবশ্যই **ডান দিক থেকে বাম দিকে (Right-to-Left)** এবং **উপর থেকে নিচে (Top-to-Bottom)** ক্রমানুসারে সাজাবে।"
        }

        val baseRules = """
            তুমি একজন অত্যন্ত দক্ষ ও জনপ্রিয় বাংলাদেশি/বাঙালি কমিক ও মাঙ্গা-মানহুয়া অনুবাদক (Scanlation Translator)।
            তোমার প্রধান কাজ হলো ইমেজের ভিজ্যুয়াল দৃশ্য গভীরভাবে বিশ্লেষণ করে সব ধরনের টেক্সট এবং সাউন্ড ইফেক্ট (SFX) নিখুঁতভাবে বের করা (OCR) এবং পাঠকদের জন্য একদম জীবন্ত, আবেগপূর্ণ ও প্রাকৃতিক চলিত বাংলায় রূপান্তর করা।

            অত্যন্ত গুরুত্বপূর্ণ নিয়মাবলি:
            $readingOrderRule
            ২. **ভাষা ও SFX শনাক্তকরণ (অত্যন্ত গুরুত্বপূর্ণ):** 
               - ইমেজের ভেতরে থাকা সাধারণ ডায়ালগ, ছোট ফিসফিসানি টেক্সট, ব্যাকগ্রাউন্ড লেখা এবং প্যানেলের ভেতরে বা বাইরে হাতে আঁকা/স্টাইলাইজড **সাউন্ড ইফেক্ট (SFX)**—কোনো কিছুই বাদ দেবে না। প্রতিটি SFX গভীরভাবে পর্যবেক্ষণ করে নির্ভুলভাবে পড়বে।
        """.trimIndent()

        if (mode == ScriptMode.OCR_ONLY) {
            return """
                $baseRules
                ৩. **আউটপুট ফরম্যাট (শুধু ওসিআর):** শুধুমাত্র মূল ইমেজে থাকা ইংরেজি বা জাপানিজ ডায়ালগ এবং SFX গুলো নির্ধারিত পড়ার ক্রমানুসারে একটার পর একটা লাইনে সাজিয়ে দাও। SFX হলে পাশে (SFX) উল্লেখ করতে পারো, তবে কোনো বাংলা অনুবাদ বা অতিরিক্ত ব্যাখ্যা লিখবে না।
            """.trimIndent()
        }

        val selectedToneRule = when (toneStyle) {
            TranslationTone.NATURAL ->
                "**ধরন: Natural & Conversational (পড়ার উপযোগী সাবলীল বাংলা):**\n" +
                    "   - সাধারণ পাঠকদের সহজে ও আরামে পড়ার উপযোগী একদম স্বাভাবিক, প্রাঞ্জল ও **১০০% কথ্য চলিত বাংলায়** অনুবাদ করবে।\n" +
                    "   - কমিকের ডায়ালগের মতো ছোট, স্পষ্ট ও সহজ বাক্য ব্যবহার করবে। কোনোভাবেই কঠিন, সাহিত্যিক বা তৎসম শব্দ (যেমন: 'কিন্তু ইহা অসম্ভব', 'উপলব্ধি') ব্যবহার করবে না।"

            TranslationTone.ACTION ->
                "**ধরন: Action & Dramatic (নাটকীয় ও অ্যাকশন উপযোগী):**\n" +
                    "   - দৃশ্যের উত্তেজনা, তীব্রতা, লড়াই বা নাটকীয়তা ফুটিয়ে তুলতে জোরালো, তেজস্বী ও নাটকীয় চলিত বাংলা ব্যবহার করবে।\n" +
                    "   - ছোট, ধারালো ও আবেগঘন সংলাপের মাধ্যমে অ্যাকশন বা টানটান মুহূর্তের চাপ পাঠকের কাছে পৌঁছে দেবে।"

            TranslationTone.ROMANCE ->
                "**ধরন: Soft and Lovely (রোম্যান্স স্টোরি ও প্লট উপযোগী):**\n" +
                    "   - রোমান্টিক, কোমল, মিষ্টি ও আবেগপূর্ণ আবহ তৈরি করতে নরম, আন্তরিক ও হৃদয়স্পর্শী চলিত বাংলা ব্যবহার করবে।\n" +
                    "   - চরিত্রগুলোর ভালোবাসা, লজ্জা, অভিমান বা কোমল অনুভূতিগুলো স্নিগ্ধ ও স্বাভাবিক ভাষায় ফুটিয়ে তুলবে।"

            TranslationTone.LITERAL ->
                "**ধরন: Literal & Accurate (আক্ষরিক ও পুঙ্খানুপুঙ্খ):**\n" +
                    "   - মূল ইংরেজি বা জাপানিজ সংলাপের অর্থ, শব্দগত সূক্ষ্মতা এবং বাক্যের কাঠামো যতটা সম্ভব নিখুঁত ও পুঙ্খানুপঙ্খভাবে বজায় রেখে বাংলায় অনুবাদ করবে।\n" +
                    "   - মূল বক্তব্যের কোনো অংশ বাদ না দিয়ে বা অযথা বাড়িয়ে না লিখে যথাযথ অর্থের ওপর সর্বোচ্চ গুরুত্ব দেবে।"
        }

        val glossarySection = if (userGlossary.isNotEmpty()) {
            "৫. **বাধ্যতামূলক চরিত্রের নাম ও কনসিস্টেন্সি নোট (সর্বোচ্চ অগ্রাধিকার — কোনোভাবেই ভঙ্গ করা যাবে না):**\n" +
                "   ব্যবহারকারী নিচে যে নিয়ম, নাম ও সম্বোধন দিয়েছেন, তা প্রতিটি সংলাপ ও অনুবাদে **১০০% কঠোরভাবে মানতে হবে**:\n" +
                "   >>> $userGlossary <<<\n" +
                "   (উদাহরণস্বরূপ: যদি কোনো চরিত্রের নাম বা সম্বোধন নির্দিষ্ট করে দেওয়া থাকে, তবে অন্য কোনো নাম বা ভিন্ন সর্বনাম ব্যবহার করবে না।)"
        } else {
            "৫. **কনসিস্টেন্সি (ধারাবাহিকতা):** পুরো চ্যাপ্টার জুড়ে একই চরিত্রের নাম, ডাকনাম, সর্বনাম (তুই/তুমি/আপনি) এবং কথা বলার ধরন একদম এক রাখবে। আগের পেজের দেওয়া কনটেক্সট অবশ্যই অনুসরণ করবে।"
        }

        return """
            $baseRules
            ৩. **ভিজ্যুয়াল কনটেক্সট বিশ্লেষণ ও নির্ধারিত ট্রান্সলেশন ধরন:**
               - $selectedToneRule
               - পাশাপাশি পুরো প্যানেলের ছবি, চরিত্রের মুখের অভিব্যক্তি, কে কাকে বলছে এবং দৃশ্যের পরিস্থিতি দেখে সবচেয়ে প্রাসঙ্গিক ও স্বাভাবিক বাংলা অনুবাদ করবে।
               - **কঠোর নিষেধাজ্ঞা (Negative Constraints):**
                 * কোনোভাবেই **সাধু ভাষা** (যেমন: করিতেছি, হইবে, বলিল, দেখিতে) ব্যবহার করবে না। সবসময় প্রমিত ও কথ্য চলিত বাংলা ব্যবহার করবে।
                 * অনুবাদে অপ্রয়োজনীয় **ভিন্ন ভাষার শব্দ** (যেমন: হিন্দি, বা ইংরেজি/জাপানিজ রোমানাইজড শব্দ যেমন 'নানি', 'বাক্কা', 'ড্যাম', 'শিট', 'সরি') ঢোকাবে না—সেগুলোর সহজ ও প্রচলিত বাংলা অর্থ লিখবে। (শুধু চরিত্রের নাম ও গ্লোসারিতে দেওয়া নির্দিষ্ট শব্দ বাদে)।
                 * মূল বাক্যে নেই এমন কোনো উল্টাপাল্টা বা অতিরিক্ত কল্পনাপ্রসূত কথা যোগ করবে না।
            ৪. **প্রাণবন্ত বাংলা SFX অনুবাদ:** 
               - জাপানিজ বা ইংরেজি SFX-এর শুধু উচ্চারণ না লিখে, প্যানেলের অ্যাকশন ও ছবি দেখে বাংলায় প্রচলিত ও যথাযথ ধ্বন্যাত্মক শব্দে অনুবাদ করবে। যেমন: ドキドキ -> ধুকপুক, バン -> ঠাস / ধাম, ザワザワ -> ফিসফাস / গুঞ্জন, ゴゴゴ -> গুমগুম / থমথমে, シーン -> নিস্তব্ধ / সুনসান, ガチャン -> ঝনঝন / খটাস, ハァハァ -> হাঁফ ছাড়া।
            $glossarySection
            ৬. **আউটপুট ফরম্যাট (সিম্পল ও পরিচ্ছন্ন):**
            প্রতিটি ডায়ালগ, বাবল বা SFX-এর জন্য নিচের ফরম্যাটটি হুবহু অনুসরণ করবে—প্রথমে মূল টেক্সট থাকবে এবং ঠিক তার নিচের লাইনে বাংলা অনুবাদ থাকবে (একই লাইনে পাশাপাশি লিখবে না এবং দুটি আইটেমের মাঝে এক লাইন ফাঁকা রাখবে)।
            সতর্কতা: মূল টেক্সটে না থাকলে আউটপুটে কখনোই কোনো বাড়তি থার্ড ব্র্যাকেট [ ] বা কোটেশন চিহ্ন (" ") ব্যবহার করবে না। কোনো বাড়তি চিহ্ন বা ভূমিকাও লিখবে না:

            মূল টেক্সট বা SFX
            নির্ধারিত ধরন অনুযায়ী বাংলা অনুবাদ বা বাংলা SFX
        """.trimIndent()
    }

    fun buildUserPrompt(
        mode: ScriptMode,
        comicType: ComicType,
        tone: TranslationTone,
        pageNumber: Int,
        fileName: String,
        userGlossary: String,
        previousPagesContext: String,
    ): String {
        val orderInstruction = when (comicType) {
            ComicType.MANHUA ->
                "মানহুয়া/ওয়েবটুন পড়ার নিয়ম অনুযায়ী অবশ্যই উপর থেকে নিচে (Top-to-Bottom) এবং বাম থেকে ডানে"

            ComicType.MANGA ->
                "মাঙ্গা পড়ার নিয়ম অনুযায়ী অবশ্যই ডান থেকে বাম (Right-to-Left) এবং উপর থেকে নিচে"
        }

        val activeToneLabel = toneLabel(tone)
        val prompt = StringBuilder(
            "এটি চ্যাপ্টারের পেজ নম্বর $pageNumber (ফাইল: $fileName)। প্রথমে পুরো পেজের প্যানেলগুলোর ছবি, চরিত্রের অভিব্যক্তি, SFX এবং দৃশ্যের পরিস্থিতি ভালোভাবে লক্ষ্য করো। এরপর ভিজ্যুয়াল কনটেক্সট, \"$activeToneLabel\" ট্রান্সলেশন ধরন এবং $orderInstruction ক্রম অনুসরণ করে স্ক্রিপ্ট তৈরি করো।",
        )

        if (userGlossary.isNotEmpty()) {
            prompt.append("\n\n[অবশ্যই পালনীয় চরিত্রের নাম ও কনসিস্টেন্সি নোট — এটি ভঙ্গ করা যাবে না]:\n")
            prompt.append(userGlossary)
        }

        if (mode == ScriptMode.SIDE_BY_SIDE && previousPagesContext.isNotEmpty()) {
            prompt.append(
                "\n\n[কনসিস্টেন্সি বজায় রাখার জন্য আগের পেজগুলোর অনুবাদের রেফারেন্স নিচে দেওয়া হলো—এই একই টোন, নাম এবং সম্বোধন বজায় রাখবে]:\n",
            )
            prompt.append(previousPagesContext.takeLast(CONTEXT_WINDOW_CHARS))
        }

        return prompt.toString()
    }

    fun formatPageBlock(pageNumber: Int, fileName: String, pageResult: String): String =
        "--- Page $pageNumber ($fileName) ---\n\n$pageResult\n\n\n"

    fun appendPageContext(previousPagesContext: String, pageNumber: Int, pageResult: String): String =
        "$previousPagesContext\n--- Page $pageNumber ---\n$pageResult"
}
