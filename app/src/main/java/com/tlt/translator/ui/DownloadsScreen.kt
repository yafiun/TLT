@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.tlt.translator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tlt.translator.util.formatFileSize

/** Chrome-style Downloads page listing every file saved from the canvas tool. */
@Composable
fun DownloadsScreen(
    controller: DownloadController,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme

    BackHandler(enabled = isActive) {
        onBack()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            Surface(
                color = colors.background,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (controller.downloads.isNotEmpty()) {
                        Surface(
                            color = colors.surfaceContainerLow,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = controller.downloads.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (controller.downloads.isEmpty()) {
            EmptyDownloads(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(controller.downloads, key = { it.id }) { record ->
                    DownloadRow(
                        record = record,
                        onOpen = { controller.open(record) },
                        onShare = { controller.share(record) },
                        onDelete = { controller.delete(record) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDownloads(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "No downloads yet",
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )
        Spacer(Modifier.size(4.dp))
        Text(
            text = "Files you download from the canvas will appear here.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val canOpen = record.uriString != null

    Surface(
        onClick = onOpen,
        enabled = canOpen,
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileTypeTile(mimeType = record.mimeType, fileName = record.name)
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val size = formatFileSize(record.sizeBytes)
                val statusLabel = if (record.status == DownloadController.STATUS_DOWNLOADING) {
                    "Downloading"
                } else {
                    "Completed"
                }
                Text(
                    text = listOfNotNull(size.takeIf { it.isNotEmpty() }, statusLabel)
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = record.displayPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Open") },
                        enabled = canOpen,
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                        },
                        onClick = {
                            menuOpen = false
                            onOpen()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        enabled = canOpen,
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = {
                            menuOpen = false
                            onShare()
                        },
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Remove") },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileTypeTile(
    mimeType: String,
    fileName: String,
) {
    val colors = MaterialTheme.colorScheme
    val kind = fileKind(mimeType, fileName)
    val (icon, container, tint) = when (kind) {
        FileKind.TEXT -> Triple(Icons.Rounded.Description, colors.primaryContainer, colors.onPrimaryContainer)
        FileKind.IMAGE -> Triple(Icons.Rounded.Image, colors.secondaryContainer, colors.onSecondaryContainer)
        FileKind.PDF -> Triple(Icons.Rounded.PictureAsPdf, colors.tertiaryContainer, colors.onTertiaryContainer)
        FileKind.ARCHIVE -> Triple(Icons.Rounded.FolderZip, colors.primaryContainer, colors.onPrimaryContainer)
        FileKind.OTHER -> Triple(Icons.AutoMirrored.Rounded.InsertDriveFile, colors.surfaceContainerHighest, colors.onSurfaceVariant)
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

private enum class FileKind {
    TEXT,
    IMAGE,
    PDF,
    ARCHIVE,
    OTHER,
}

private fun fileKind(mimeType: String, fileName: String): FileKind {
    val mime = mimeType.lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("text/") || ext in setOf("txt", "md", "csv", "json", "log") -> FileKind.TEXT
        mime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic") -> FileKind.IMAGE
        mime == "application/pdf" || ext == "pdf" -> FileKind.PDF
        mime.contains("zip") || ext in setOf("zip", "rar", "7z") -> FileKind.ARCHIVE
        else -> FileKind.OTHER
    }
}

internal fun fileTypeLabel(mimeType: String, fileName: String): String = when (fileKind(mimeType, fileName)) {
    FileKind.TEXT -> "Text file"
    FileKind.IMAGE -> "Image"
    FileKind.PDF -> "PDF"
    FileKind.ARCHIVE -> "Archive"
    FileKind.OTHER -> "File"
}
