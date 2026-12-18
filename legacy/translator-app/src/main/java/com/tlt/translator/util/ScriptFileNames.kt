package com.tlt.translator.util

import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ScriptMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Builds the same `.txt` file names as the original HTML download button. */
object ScriptFileNames {

    fun scriptFileName(
        comicType: ComicType,
        scriptMode: ScriptMode,
        date: LocalDate = LocalDate.now(),
    ): String {
        val typePrefix = if (comicType == ComicType.MANHUA) "Manhua" else "Manga"
        val modeSuffix = if (scriptMode == ScriptMode.SIDE_BY_SIDE) "Bangla_Script" else "OCR_Only"
        return "${typePrefix}_${modeSuffix}_${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}.txt"
    }
}
