package com.tlt.translator.util

import java.util.Locale

/** Formats a byte count for the Downloads list ("12.4 KB", "1.2 MB"). */
fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    if (bytes >= 1_048_576L) {
        return String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    }
    if (bytes >= 1024L) {
        return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    }
    return "$bytes B"
}
