@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.tlt.translator.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ScriptMode
import com.tlt.translator.data.TranslationTone
import com.tlt.translator.ui.TltUiState

/** StitchX-style bottom sheet for reading order, output format, tone and glossary. */
@Composable
fun ScriptSettingsSheet(
    state: TltUiState,
    onComicTypeChange: (ComicType) -> Unit,
    onScriptModeChange: (ScriptMode) -> Unit,
    onToneChange: (TranslationTone) -> Unit,
    onGlossaryChange: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val enabled = state.inputsEnabled
    val toneEnabled = enabled && state.scriptMode == ScriptMode.SIDE_BY_SIDE

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Script settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            )
            ConsoleGroup {
                ConsoleCard {
                    Text("Comic type", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (state.comicType == ComicType.MANHUA) {
                            "Manhua / Webtoon. Read top to bottom, left to right."
                        } else {
                            "Manga. Read right to left, top to bottom."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConsoleChoiceGroup(
                        options = ComicType.entries.map { it to it.label },
                        selected = state.comicType,
                        onSelect = onComicTypeChange,
                        enabled = enabled,
                    )
                }
                ConsoleCard {
                    Text("Output format", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (state.scriptMode == ScriptMode.SIDE_BY_SIDE) {
                            "Original text with Bangla translation beneath each line."
                        } else {
                            "OCR text only, without Bangla translation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConsoleChoiceGroup(
                        options = ScriptMode.entries.map { it to it.label },
                        selected = state.scriptMode,
                        onSelect = onScriptModeChange,
                        enabled = enabled,
                    )
                }
                ConsoleCard {
                    Text("Translation tone", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (!toneEnabled && state.scriptMode == ScriptMode.OCR_ONLY) {
                            "Available with Full script output."
                        } else {
                            state.tone.description
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConsoleChoiceGroup(
                        options = TranslationTone.entries.map { it to it.label },
                        selected = state.tone,
                        onSelect = onToneChange,
                        enabled = toneEnabled,
                        compact = true,
                    )
                }
                ConsoleCard {
                    Text("Glossary", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Character names and consistency notes (optional).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = state.glossary,
                        onValueChange = onGlossaryChange,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text("e.g. MC speaks informally, Luffy = Luffy")
                        },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        shape = RoundedCornerShape(10.dp),
                        minLines = 2,
                        maxLines = 4,
                    )
                }
                ResetScriptSettingsCard(onClick = onReset, enabled = enabled)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ResetScriptSettingsCard(
    onClick: () -> Unit,
    enabled: Boolean,
) {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val red = if (darkTheme) Color(0xFFFF6B6B) else Color(0xFFD32F2F)
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = red.copy(alpha = 0.12f),
        contentColor = red,
        shape = ConsoleCardShape,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = red,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Reset settings",
                style = MaterialTheme.typography.titleMedium,
                color = red,
            )
        }
    }
}

private val ComicType.label: String
    get() = when (this) {
        ComicType.MANHUA -> "Manhua"
        ComicType.MANGA -> "Manga"
    }

private val ScriptMode.label: String
    get() = when (this) {
        ScriptMode.SIDE_BY_SIDE -> "Full script"
        ScriptMode.OCR_ONLY -> "OCR only"
    }

private val TranslationTone.label: String
    get() = when (this) {
        TranslationTone.NATURAL -> "Natural"
        TranslationTone.ACTION -> "Action"
        TranslationTone.ROMANCE -> "Romance"
        TranslationTone.LITERAL -> "Literal"
    }

private val TranslationTone.description: String
    get() = when (this) {
        TranslationTone.NATURAL -> "Smooth, conversational Bangla for easy reading."
        TranslationTone.ACTION -> "Punchy, dramatic Bangla for intense scenes."
        TranslationTone.ROMANCE -> "Soft, warm Bangla for romantic moments."
        TranslationTone.LITERAL -> "Close, literal translation that keeps the original wording."
    }
