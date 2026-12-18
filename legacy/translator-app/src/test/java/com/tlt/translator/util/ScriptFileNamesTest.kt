package com.tlt.translator.util

import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ScriptMode
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptFileNamesTest {

    private val date = LocalDate.of(2026, 12, 18)

    @Test
    fun manhuaSideBySideNameMatchesHtml() {
        assertEquals(
            "Manhua_Bangla_Script_2026-12-18.txt",
            ScriptFileNames.scriptFileName(ComicType.MANHUA, ScriptMode.SIDE_BY_SIDE, date),
        )
    }

    @Test
    fun mangaOcrNameMatchesHtml() {
        assertEquals(
            "Manga_OCR_Only_2026-12-18.txt",
            ScriptFileNames.scriptFileName(ComicType.MANGA, ScriptMode.OCR_ONLY, date),
        )
    }

    @Test
    fun remainingCombinationsUseSamePrefixesAndSuffixes() {
        assertEquals(
            "Manga_Bangla_Script_2026-12-18.txt",
            ScriptFileNames.scriptFileName(ComicType.MANGA, ScriptMode.SIDE_BY_SIDE, date),
        )
        assertEquals(
            "Manhua_OCR_Only_2026-12-18.txt",
            ScriptFileNames.scriptFileName(ComicType.MANHUA, ScriptMode.OCR_ONLY, date),
        )
    }
}
