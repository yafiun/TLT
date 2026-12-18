@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tlt.translator.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ProgressPhase
import com.tlt.translator.data.ScriptMode
import com.tlt.translator.ui.RunResult
import com.tlt.translator.ui.TltUiState

/** Step 2 of 2: generation status, result actions and the generated script preview. */
@Composable
fun ScriptPage(
    state: TltUiState,
    onCopy: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDismissProgress: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.hasOutput) {
        if (state.hasOutput) {
            listState.animateScrollToItem(1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "script-status") {
            Column {
                ConsoleSubsectionHeader("Script")
                ConsoleGroup {
                    ScriptStatusCard(
                        state = state,
                        onCancel = onCancel,
                        onDismissProgress = onDismissProgress,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        if (state.hasOutput) {
            item(key = "results-header") {
                ResultsHeader(state = state, onDownload = onDownload)
            }
            item(key = "result-card") {
                ResultCard(state = state, onCopy = onCopy)
            }
        }
    }
}

@Composable
private fun ScriptStatusCard(
    state: TltUiState,
    onCancel: () -> Unit,
    onDismissProgress: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val progress = state.progress

    ConsoleCard {
        when {
            progress != null && progress.phase == ProgressPhase.RUNNING -> {
                LinearWavyProgressIndicator(
                    progress = { progress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(22.dp),
                        color = colors.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Generating script", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = progress.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${progress.percent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                FilledTonalButton(
                    onClick = onCancel,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    Icon(Icons.Rounded.Close, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
            }

            progress != null && progress.phase == ProgressPhase.SUCCESS -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = progress.label,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = state.statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            progress != null && progress.phase == ProgressPhase.ERROR -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Could not generate script",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.error,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = progress.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        if (progress.completedPages > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${progress.completedPages} of ${progress.totalPages} pages completed. Partial script kept.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = onDismissProgress) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.lastRunResult == RunResult.SUCCESS &&
                        state.hasOutput &&
                        !state.isProcessing
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.lastRunResult == RunResult.ERROR) {
                            colors.error
                        } else {
                            colors.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (progress == null) {
            if (state.pages.isEmpty()) {
                Text(
                    text = "Add pages on step 1 to enable generation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else if (!state.isProcessing) {
                Text(
                    text = "${pagesLabel(state.pages.size)} ready · ${state.comicType.displayLabel} · ${state.scriptMode.shortLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ResultsHeader(
    state: TltUiState,
    onDownload: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ConsoleSubsectionHeader("Result")
        Button(
            onClick = onDownload,
            enabled = state.canUseOutput,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            contentPadding = PaddingValues(horizontal = 28.dp),
        ) {
            Icon(Icons.Rounded.Download, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Download .txt", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Save the full script as a text file.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ResultCard(
    state: TltUiState,
    onCopy: () -> Unit,
) {
    val scrollState = rememberScrollState()

    LaunchedEffect(state.scriptOutput, state.isProcessing) {
        if (state.isProcessing && state.scriptOutput.isNotEmpty()) {
            scrollState.animateScrollTo(Int.MAX_VALUE)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 420.dp)
                        .verticalScroll(scrollState)
                        .padding(16.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = state.scriptOutput,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Generated script", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${state.scriptOutput.length} characters",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onCopy,
                    enabled = state.canUseOutput,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy script", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private val ComicType.displayLabel: String
    get() = when (this) {
        ComicType.MANHUA -> "Manhua"
        ComicType.MANGA -> "Manga"
    }

private val ScriptMode.shortLabel: String
    get() = when (this) {
        ScriptMode.SIDE_BY_SIDE -> "Full script"
        ScriptMode.OCR_ONLY -> "OCR only"
    }

private fun pagesLabel(count: Int): String = if (count == 1) "1 page" else "$count pages"
