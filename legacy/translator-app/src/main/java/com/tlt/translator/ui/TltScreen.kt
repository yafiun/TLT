@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.tlt.translator.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tlt.translator.data.ThemeMode
import com.tlt.translator.ui.components.ApiSettingsSheet
import com.tlt.translator.ui.components.ScriptPage
import com.tlt.translator.ui.components.ScriptSettingsSheet
import com.tlt.translator.ui.components.SetupPage
import kotlinx.coroutines.launch

/**
 * StitchX-style two-step workflow:
 * Step 1 Setup (pages, script settings, API) → Step 2 Script (generate, copy,
 * download, preview). The shell mirrors StitchXApp's top bar, pager, Continue
 * FAB and bottom workflow bar.
 */
@Composable
fun TltRoute(
    state: TltUiState,
    viewModel: TltViewModel,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()

    var showApiSheet by rememberSaveable { mutableStateOf(false) }
    var showScriptSheet by rememberSaveable { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.addPages(uris) }

    val scriptSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.saveScriptTo(uri) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch { snackbarHostState.showSnackbar(event.text) }
                }

                UiEvent.OpenApiSettings -> showApiSheet = true
            }
        }
    }

    val currentPage = pagerState.currentPage
    val showContinueFab = currentPage == 0 &&
        state.pages.isNotEmpty() &&
        state.inputsEnabled

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            WorkflowTopBar(
                page = currentPage,
                themeMode = state.themeMode,
                onThemeMode = viewModel::setThemeMode,
            )
        },
        floatingActionButton = {
            if (showContinueFab) {
                ExtendedFloatingActionButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(1)
                        }
                    },
                    icon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) },
                    text = { Text("Continue", style = MaterialTheme.typography.titleMedium) },
                    expanded = true,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                beyondViewportPageCount = 1,
                verticalAlignment = Alignment.Top,
            ) { page ->
                when (page) {
                    0 -> SetupPage(
                        state = state,
                        onAddImages = {
                            imagePicker.launch(arrayOf("image/*", "application/octet-stream"))
                        },
                        onClearAll = viewModel::clearPages,
                        onRemove = viewModel::removePage,
                        onOpenScriptSettings = { showScriptSheet = true },
                        onOpenApiSettings = { showApiSheet = true },
                        bottomPadding = if (showContinueFab) 96.dp else 16.dp,
                    )

                    else -> ScriptPage(
                        state = state,
                        onCopy = viewModel::copyScriptToClipboard,
                        onDownload = {
                            if (state.canUseOutput) {
                                scriptSaver.launch(viewModel.suggestedFileName())
                            }
                        },
                        onCancel = viewModel::cancelTranslation,
                        onDismissProgress = viewModel::dismissProgress,
                    )
                }
            }
            if (currentPage > 0) {
                WorkflowNavBar(
                    state = state,
                    onBack = {
                        scope.launch {
                            pagerState.animateScrollToPage(0)
                        }
                    },
                    onRun = viewModel::startTranslation,
                )
            }
        }
    }

    if (showScriptSheet) {
        ScriptSettingsSheet(
            state = state,
            onComicTypeChange = viewModel::setComicType,
            onScriptModeChange = viewModel::setScriptMode,
            onToneChange = viewModel::setTone,
            onGlossaryChange = viewModel::setGlossary,
            onReset = viewModel::resetScriptSettings,
            onDismiss = { showScriptSheet = false },
        )
    }

    if (showApiSheet) {
        ApiSettingsSheet(
            state = state,
            onDismiss = { showApiSheet = false },
            onSaveApiKey = viewModel::saveApiKey,
            onClearApiKey = viewModel::clearApiKey,
        )
    }
}

@Composable
private fun WorkflowTopBar(
    page: Int,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
) {
    val stepTitle = listOf("Setup", "Script")[page]
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = "Step ${page + 1} of 2 · $stepTitle",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            VerticalDivider(
                modifier = Modifier.height(48.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(Modifier.width(12.dp))
            Box {
                FilledIconButton(
                    onClick = { menuOpen = true },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Rounded.Palette, "Appearance and theme")
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    Text(
                        text = "Appearance",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ThemeMode.entries.forEach { mode ->
                        val icon = when (mode) {
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            leadingIcon = { Icon(icon, null) },
                            trailingIcon = {
                                RadioButton(
                                    selected = themeMode == mode,
                                    onClick = null,
                                )
                            },
                            onClick = {
                                onThemeMode(mode)
                                menuOpen = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowNavBar(
    state: TltUiState,
    onBack: () -> Unit,
    onRun: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(56.dp),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onRun,
                enabled = state.canStart,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.height(56.dp),
                contentPadding = PaddingValues(horizontal = 28.dp),
            ) {
                if (state.isProcessing) {
                    LoadingIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Working…", style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.hasOutput) "Generate again" else "Generate script",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
