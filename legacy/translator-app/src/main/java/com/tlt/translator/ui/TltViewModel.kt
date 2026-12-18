package com.tlt.translator.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tlt.translator.api.GeminiClient
import com.tlt.translator.api.PromptBuilder
import com.tlt.translator.api.friendlyGeminiError
import com.tlt.translator.data.AppPreferences
import com.tlt.translator.data.ComicType
import com.tlt.translator.data.ImagePreparer
import com.tlt.translator.data.PageImage
import com.tlt.translator.data.PageRepository
import com.tlt.translator.data.ProgressPhase
import com.tlt.translator.data.ScriptMode
import com.tlt.translator.data.ThemeMode
import com.tlt.translator.data.TranslationProgress
import com.tlt.translator.data.TranslationTone
import com.tlt.translator.util.NaturalOrder
import com.tlt.translator.util.ScriptFileNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Outcome of the most recent generation run, used for the Script step status card. */
enum class RunResult {
    NONE,
    SUCCESS,
    ERROR,
    CANCELLED,
}

data class TltUiState(
    val pages: List<PageImage> = emptyList(),
    val comicType: ComicType = ComicType.MANHUA,
    val scriptMode: ScriptMode = ScriptMode.SIDE_BY_SIDE,
    val tone: TranslationTone = TranslationTone.NATURAL,
    val glossary: String = "",
    val apiKey: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val scriptOutput: String = "",
    val statusText: String = STATUS_INITIAL,
    val isProcessing: Boolean = false,
    val isAddingPages: Boolean = false,
    val progress: TranslationProgress? = null,
    val lastRunResult: RunResult = RunResult.NONE,
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val canStart: Boolean get() = pages.isNotEmpty() && !isProcessing && !isAddingPages
    val hasOutput: Boolean get() = scriptOutput.isNotBlank()
    val canUseOutput: Boolean get() = hasOutput && !isProcessing
    val inputsEnabled: Boolean get() = !isProcessing && !isAddingPages

    companion object {
        const val STATUS_INITIAL = "Add pages and generate a script."
        const val STATUS_RESTORED = "Last generated script."
        const val STATUS_PREPARING = "Preparing..."
        const val STATUS_ERROR = "Processing failed. Try again."
        const val STATUS_CANCELLED = "Processing cancelled."
    }
}

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data object OpenApiSettings : UiEvent
}

/**
 * Owns page selection, persisted settings, the sequential translation run and
 * clipboard/file output. Business rules mirror the original HTML app while
 * adding cancellation, progress recovery and state persistence.
 */
class TltViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val repository = PageRepository(application)
    private val imagePreparer = ImagePreparer(application.contentResolver)
    private val geminiClient = GeminiClient()

    private val _uiState = MutableStateFlow(TltUiState())
    val uiState = _uiState.asStateFlow()

    // Buffered so one-off messages emitted before the UI collects are not lost.
    private val _events = Channel<UiEvent>(capacity = Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var translationJob: Job? = null
    private var successDismissJob: Job? = null

    init {
        val saved = prefs.load()
        val retained = repository.retainedPages(saved.pages)
        val restoredOutput = saved.scriptOutput
        val hasRestoredOutput = restoredOutput.isNotBlank()
        _uiState.value = TltUiState(
            pages = retained,
            comicType = saved.comicType,
            scriptMode = saved.scriptMode,
            tone = saved.tone,
            glossary = saved.glossary,
            apiKey = saved.apiKey,
            themeMode = saved.themeMode,
            scriptOutput = restoredOutput,
            statusText = if (hasRestoredOutput) {
                TltUiState.STATUS_RESTORED
            } else {
                TltUiState.STATUS_INITIAL
            },
            lastRunResult = if (hasRestoredOutput) RunResult.SUCCESS else RunResult.NONE,
        )
        if (retained.size < saved.pages.size) {
            _events.trySend(
                UiEvent.Message("Some pages lost access and were removed. Add them again."),
            )
        }
    }

    // ---------------------------------------------------------------------
    // Page selection
    // ---------------------------------------------------------------------

    fun addPages(uris: List<Uri>) {
        val current = _uiState.value
        if (uris.isEmpty() || !current.inputsEnabled) return

        _uiState.update { it.copy(isAddingPages = true) }
        viewModelScope.launch {
            try {
                val result = repository.addPages(uris)
                if (result.added.isEmpty()) {
                    _events.trySend(
                        UiEvent.Message("Select valid image files (JPG, PNG, WEBP)."),
                    )
                    return@launch
                }

                val merged = (_uiState.value.pages + result.added)
                    .sortedWith(compareBy(NaturalOrder) { it.name })
                _uiState.update { it.copy(pages = merged) }
                prefs.savePages(merged)
                _events.trySend(
                    UiEvent.Message("${pagesLabel(result.added.size)} added."),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _events.trySend(UiEvent.Message("Could not add pages. Try again."))
            } finally {
                _uiState.update { it.copy(isAddingPages = false) }
            }
        }
    }

    fun sortPages() {
        val current = _uiState.value
        if (!current.inputsEnabled || current.pages.isEmpty()) return
        val sorted = current.pages.sortedWith(compareBy(NaturalOrder) { it.name })
        _uiState.update { it.copy(pages = sorted) }
        prefs.savePages(sorted)
        _events.trySend(UiEvent.Message("Pages sorted by name."))
    }

    fun removePage(id: String) {
        val current = _uiState.value
        if (!current.inputsEnabled) return
        val removed = current.pages.firstOrNull { it.id == id } ?: return
        val remaining = current.pages.filterNot { it.id == id }
        _uiState.update { it.copy(pages = remaining) }
        prefs.savePages(remaining)

        if (remaining.none { it.uri == removed.uri }) {
            viewModelScope.launch { repository.releasePermissions(listOf(removed.uri)) }
        }
    }

    fun clearPages() {
        val current = _uiState.value
        if (!current.inputsEnabled || current.pages.isEmpty()) return
        val oldUris = current.pages.map { it.uri }
        _uiState.update { it.copy(pages = emptyList()) }
        prefs.savePages(emptyList())
        viewModelScope.launch { repository.releasePermissions(oldUris) }
        _events.trySend(UiEvent.Message("All pages cleared."))
    }

    // ---------------------------------------------------------------------
    // Settings
    // ---------------------------------------------------------------------

    fun setComicType(comicType: ComicType) {
        val current = _uiState.value
        if (!current.inputsEnabled || current.comicType == comicType) return
        _uiState.update { it.copy(comicType = comicType) }
        prefs.saveComicType(comicType)
    }

    fun setScriptMode(scriptMode: ScriptMode) {
        val current = _uiState.value
        if (!current.inputsEnabled || current.scriptMode == scriptMode) return
        _uiState.update { it.copy(scriptMode = scriptMode) }
        prefs.saveScriptMode(scriptMode)
    }

    fun setTone(tone: TranslationTone) {
        val current = _uiState.value
        if (!current.inputsEnabled || current.tone == tone) return
        _uiState.update { it.copy(tone = tone) }
        prefs.saveTone(tone)
    }

    fun setGlossary(text: String) {
        val current = _uiState.value
        if (!current.inputsEnabled || current.glossary == text) return
        _uiState.update { it.copy(glossary = text) }
        prefs.saveGlossary(text)
    }

    fun resetScriptSettings() {
        val current = _uiState.value
        if (!current.inputsEnabled) return
        _uiState.update {
            it.copy(
                comicType = ComicType.MANHUA,
                scriptMode = ScriptMode.SIDE_BY_SIDE,
                tone = TranslationTone.NATURAL,
                glossary = "",
            )
        }
        prefs.saveComicType(ComicType.MANHUA)
        prefs.saveScriptMode(ScriptMode.SIDE_BY_SIDE)
        prefs.saveTone(TranslationTone.NATURAL)
        prefs.saveGlossary("")
    }

    fun setThemeMode(themeMode: ThemeMode) {
        if (_uiState.value.themeMode == themeMode) return
        _uiState.update { it.copy(themeMode = themeMode) }
        prefs.saveThemeMode(themeMode)
    }

    fun saveApiKey(rawKey: String) {
        val current = _uiState.value
        if (current.isProcessing) return
        val key = rawKey.trim()
        if (key.isEmpty()) return
        _uiState.update { it.copy(apiKey = key) }
        prefs.saveApiKey(key)
        _events.trySend(UiEvent.Message("API key saved."))
    }

    fun clearApiKey() {
        val current = _uiState.value
        if (current.isProcessing || current.apiKey.isEmpty()) return
        _uiState.update { it.copy(apiKey = "") }
        prefs.saveApiKey("")
        _events.trySend(UiEvent.Message("API key removed."))
    }

    fun dismissProgress() {
        if (_uiState.value.isProcessing) return
        _uiState.update { it.copy(progress = null) }
    }

    // ---------------------------------------------------------------------
    // Translation
    // ---------------------------------------------------------------------

    fun startTranslation() {
        val state = _uiState.value
        if (!state.canStart) return

        val apiKey = state.apiKey.trim()
        if (apiKey.isEmpty()) {
            _events.trySend(UiEvent.OpenApiSettings)
            _events.trySend(UiEvent.Message("Add a Gemini API key first."))
            return
        }

        successDismissJob?.cancel()
        successDismissJob = null
        translationJob?.cancel()

        // Freeze the configuration for this run so controls cannot drift mid-run.
        val snapshot = state
        val systemInstruction = PromptBuilder.buildSystemInstruction(
            mode = snapshot.scriptMode,
            comicType = snapshot.comicType,
            userGlossary = snapshot.glossary.trim(),
            toneStyle = snapshot.tone,
        )

        translationJob = viewModelScope.launch {
            val total = snapshot.pages.size
            var completedPages = 0
            var previousPagesContext = ""

            _uiState.update {
                it.copy(
                    isProcessing = true,
                    scriptOutput = "",
                    statusText = TltUiState.STATUS_PREPARING,
                    lastRunResult = RunResult.NONE,
                    progress = TranslationProgress(
                        completedPages = 0,
                        totalPages = total,
                        label = TltUiState.STATUS_PREPARING,
                        phase = ProgressPhase.RUNNING,
                    ),
                )
            }
            prefs.saveOutput("")

            try {
                for ((index, page) in snapshot.pages.withIndex()) {
                    ensureActive()
                    val pageNumber = index + 1

                    _uiState.update {
                        it.copy(
                            statusText = "Analyzing and translating page $pageNumber...",
                            progress = TranslationProgress(
                                completedPages = index,
                                totalPages = total,
                                label = "Page $pageNumber of $total (${page.name}) is processing...",
                                phase = ProgressPhase.RUNNING,
                            ),
                        )
                    }

                    val preparedImage = imagePreparer.prepare(page)
                    val userPrompt = PromptBuilder.buildUserPrompt(
                        mode = snapshot.scriptMode,
                        comicType = snapshot.comicType,
                        tone = snapshot.tone,
                        pageNumber = pageNumber,
                        fileName = page.name,
                        userGlossary = snapshot.glossary.trim(),
                        previousPagesContext = previousPagesContext,
                    )

                    val pageResult = geminiClient.generate(
                        apiKey = apiKey,
                        systemInstruction = systemInstruction,
                        userPrompt = userPrompt,
                        image = preparedImage,
                    )
                    ensureActive()

                    previousPagesContext = PromptBuilder.appendPageContext(
                        previousPagesContext = previousPagesContext,
                        pageNumber = pageNumber,
                        pageResult = pageResult,
                    )
                    completedPages = pageNumber
                    val updatedOutput = _uiState.value.scriptOutput +
                        PromptBuilder.formatPageBlock(pageNumber, page.name, pageResult)

                    _uiState.update {
                        it.copy(
                            scriptOutput = updatedOutput,
                            progress = TranslationProgress(
                                completedPages = completedPages,
                                totalPages = total,
                                label = "Page $pageNumber of $total complete",
                                phase = ProgressPhase.RUNNING,
                            ),
                        )
                    }
                    prefs.saveOutput(updatedOutput)
                }

                val doneLabel = "All pages completed successfully!"
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastRunResult = RunResult.SUCCESS,
                        statusText = "Script generated for ${pagesLabel(total)}.",
                        progress = TranslationProgress(
                            completedPages = total,
                            totalPages = total,
                            label = doneLabel,
                            phase = ProgressPhase.SUCCESS,
                        ),
                    )
                }
                _events.trySend(UiEvent.Message("All pages completed successfully!"))
                scheduleSuccessProgressDismiss()
            } catch (cancelled: CancellationException) {
                val status = if (_uiState.value.scriptOutput.isNotBlank()) {
                    TltUiState.STATUS_CANCELLED
                } else {
                    TltUiState.STATUS_INITIAL
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastRunResult = RunResult.CANCELLED,
                        statusText = status,
                        progress = null,
                    )
                }
                _events.trySend(UiEvent.Message("Processing was cancelled."))
                throw cancelled
            } catch (error: Exception) {
                val detail = friendlyGeminiError(error)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastRunResult = RunResult.ERROR,
                        statusText = TltUiState.STATUS_ERROR,
                        progress = TranslationProgress(
                            completedPages = completedPages,
                            totalPages = total,
                            label = detail,
                            phase = ProgressPhase.ERROR,
                        ),
                    )
                }
                _events.trySend(
                    UiEvent.Message("One of the pages could not be processed."),
                )
            } finally {
                translationJob = null
            }
        }
    }

    fun cancelTranslation() {
        successDismissJob?.cancel()
        successDismissJob = null
        translationJob?.cancel()
    }

    private fun scheduleSuccessProgressDismiss() {
        successDismissJob?.cancel()
        successDismissJob = viewModelScope.launch {
            delay(SUCCESS_PROGRESS_VISIBLE_MS)
            if (!_uiState.value.isProcessing && _uiState.value.progress?.phase == ProgressPhase.SUCCESS) {
                _uiState.update { it.copy(progress = null) }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Output
    // ---------------------------------------------------------------------

    fun copyScriptToClipboard() {
        val current = _uiState.value
        if (!current.canUseOutput) return
        val clipboard = getApplication<Application>().getSystemService(ClipboardManager::class.java)
        val copied = runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText("TLT Script", current.scriptOutput))
        }.isSuccess
        _events.trySend(
            UiEvent.Message(
                if (copied) {
                    "Script copied to clipboard."
                } else {
                    "Could not copy automatically. Copy the text manually."
                },
            ),
        )
    }

    fun suggestedFileName(): String = ScriptFileNames.scriptFileName(
        comicType = _uiState.value.comicType,
        scriptMode = _uiState.value.scriptMode,
    )

    fun saveScriptTo(uri: Uri) {
        val text = _uiState.value.scriptOutput
        if (text.isBlank()) return

        viewModelScope.launch {
            val saved = runCatching {
                withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?: error("Cannot open output stream")
                    stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(text) }
                }
            }.isSuccess

            _events.trySend(
                UiEvent.Message(
                    if (saved) {
                        "Script saved as a text file."
                    } else {
                        "Could not save the file. Try again."
                    },
                ),
            )
        }
    }

    private companion object {
        const val SUCCESS_PROGRESS_VISIBLE_MS = 3_000L
    }
}

private fun pagesLabel(count: Int): String = if (count == 1) "1 page" else "$count pages"
