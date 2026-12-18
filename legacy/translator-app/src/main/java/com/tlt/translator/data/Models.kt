package com.tlt.translator.data

import android.net.Uri
import java.util.Locale

/** Comic reading direction. Wire values match the original HTML app. */
enum class ComicType(val wireValue: String) {
    MANHUA("manhua"),
    MANGA("manga");

    companion object {
        fun fromWire(value: String?): ComicType =
            entries.firstOrNull { it.wireValue == value } ?: MANHUA
    }
}

/** Output format. Wire values match the original HTML app. */
enum class ScriptMode(val wireValue: String) {
    SIDE_BY_SIDE("side_by_side"),
    OCR_ONLY("ocr_only");

    companion object {
        fun fromWire(value: String?): ScriptMode =
            entries.firstOrNull { it.wireValue == value } ?: SIDE_BY_SIDE
    }
}

/** Translation style. Wire values match the original HTML app. */
enum class TranslationTone(val wireValue: String) {
    NATURAL("natural"),
    ACTION("action"),
    ROMANCE("romance"),
    LITERAL("literal");

    companion object {
        fun fromWire(value: String?): TranslationTone =
            entries.firstOrNull { it.wireValue == value } ?: NATURAL
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/** One selected page image. */
data class PageImage(
    val id: String,
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String?,
) {
    /** Matches the HTML app's "(size / 1024).toFixed(1) + ' KB'" display. */
    val formattedSize: String
        get() = formatPageSize(sizeBytes)
}

/** Formats a byte count the same way as the original HTML page list. */
fun formatPageSize(sizeBytes: Long): String =
    String.format(Locale.US, "%.1f KB", sizeBytes.coerceAtLeast(0L) / 1024.0)

enum class ProgressPhase {
    RUNNING,
    SUCCESS,
    ERROR,
}

/** Progress snapshot for one translation run. */
data class TranslationProgress(
    val completedPages: Int,
    val totalPages: Int,
    val label: String,
    val phase: ProgressPhase = ProgressPhase.RUNNING,
) {
    val fraction: Float
        get() = if (totalPages <= 0) 0f else (completedPages.toFloat() / totalPages).coerceIn(0f, 1f)

    val percent: Int
        get() = (fraction * 100f + 0.5f).toInt().coerceIn(0, 100)
}
