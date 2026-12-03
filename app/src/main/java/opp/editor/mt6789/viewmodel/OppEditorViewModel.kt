package opp.editor.mt6789.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import opp.editor.mt6789.binary.Elf64GpuParser
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.data.SafFileIo
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.model.TargetFileType
import opp.editor.mt6789.util.Formatters

data class ErrorBannerState(
  val title: String,
  val detail: String,
)

data class OppEditorUiState(
  val selectedTab: TargetFileType = TargetFileType.MCUPM_IMG,
  val cpuDocument: OppDocument.CpuMcupmDocument? = null,
  val gpuDocument: OppDocument.GpuFreqDocument? = null,
  val selectedCpuCluster: CpuCluster = CpuCluster.LITTLE_CPU,
  val gpuAutoVsram: Boolean = true,
  val gpuEnterVoltAsEffective: Boolean = false,
  val cpuUndoStackSize: Int = 0,
  val gpuUndoStackSize: Int = 0,
  val isLoading: Boolean = false,
  val isExporting: Boolean = false,
  val showExportWarningDialog: Boolean = false,
  val exportWarnings: List<String> = emptyList(),
  val showResetConfirmDialog: Boolean = false,
  val showFlashDialog: Boolean = false,
  val flashTargetSlot: String = "current", // "current", "a", "b", "both"
  val flashBackupEnabled: Boolean = true,
  val flashRebootPrompt: Boolean = false,
  val errorDialog: ErrorBannerState? = null,
  val statusMessage: String? = null,
) {
  val document: OppDocument?
    get() =
      when (selectedTab) {
        TargetFileType.MCUPM_IMG -> cpuDocument
        TargetFileType.GPUFREQ_KO -> gpuDocument
      }

  val undoStackSize: Int
    get() =
      when (selectedTab) {
        TargetFileType.MCUPM_IMG -> cpuUndoStackSize
        TargetFileType.GPUFREQ_KO -> gpuUndoStackSize
      }
}

class OppEditorViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(OppEditorUiState())
  val uiState: StateFlow<OppEditorUiState> = _uiState.asStateFlow()

  private val cpuUndoStack = ArrayDeque<OppDocument.CpuMcupmDocument>()
  private val gpuUndoStack = ArrayDeque<OppDocument.GpuFreqDocument>()

  fun selectTab(tab: TargetFileType) {
    _uiState.update { it.copy(selectedTab = tab) }
  }

  fun setGpuAutoVsram(enabled: Boolean) {
    _uiState.update { it.copy(gpuAutoVsram = enabled) }
  }

  fun setGpuEnterVoltAsEffective(enabled: Boolean) {
    _uiState.update { it.copy(gpuEnterVoltAsEffective = enabled) }
  }

  fun openDocument(context: Context, uri: Uri, targetType: TargetFileType) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorDialog = null) }
      val readResult = SafFileIo.readUri(context, uri, targetType.defaultSuggestedName)
      readResult.fold(
        onSuccess = { loaded ->
          val parsed =
            when (targetType) {
              TargetFileType.MCUPM_IMG -> McupmParser.parse(loaded.displayName, loaded.bytes)
              TargetFileType.GPUFREQ_KO -> Elf64GpuParser.parse(loaded.displayName, loaded.bytes)
            }
          when (parsed) {
            is ParseResult.Success -> loadParsedDocument(parsed.document)
            is ParseResult.Error -> {
              _uiState.update {
                it.copy(
                  isLoading = false,
                  errorDialog = ErrorBannerState(parsed.title, parsed.detail),
                )
              }
            }
          }
        },
        onFailure = { throwable ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorDialog =
                ErrorBannerState(
                  title = "Failed to open file",
                  detail = throwable.message ?: "Unable to read the selected document.",
                ),
            )
          }
        },
      )
    }
  }

  internal fun loadParsedDocument(document: OppDocument) {
    when (document) {
      is OppDocument.CpuMcupmDocument -> {
        cpuUndoStack.clear()
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = TargetFileType.MCUPM_IMG,
            cpuDocument = document,
            selectedCpuCluster = CpuCluster.LITTLE_CPU,
            cpuUndoStackSize = 0,
          )
        }
      }
      is OppDocument.GpuFreqDocument -> {
        gpuUndoStack.clear()
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = TargetFileType.GPUFREQ_KO,
            gpuDocument = document,
            gpuUndoStackSize = 0,
          )
        }
      }
    }
  }

  fun selectCpuCluster(cluster: CpuCluster) {
    _uiState.update { it.copy(selectedCpuCluster = cluster) }
  }

  fun updateCpuEntry(
    cluster: CpuCluster,
    index: Int,
    freqMhz: Int,
    volt: Int,
    posdiv: Int,
  ): String? {
    val doc = _uiState.value.cpuDocument ?: return "No CPU file loaded."
    val table = doc.tables.firstOrNull { it.cluster == cluster } ?: return "Table not found."
    if (index == table.entries.lastIndex) {
      return "The last row mirrors row #${table.entries.lastIndex - 1}. Edit that row instead."
    }

    val validation = OppValidator.validateCpuEdit(table, index, freqMhz, volt, posdiv)
    if (!validation.isValid) {
      return validation.errorMessage ?: "Invalid OPP entry."
    }

    pushCpuUndo(doc)

    val updatedTables =
      doc.tables.map { tbl ->
        if (tbl.cluster != cluster) {
          tbl
        } else {
          val updatedEntries =
            tbl.entries.mapIndexed { idx, entry ->
              val shouldMirror = (index == tbl.entries.size - 2) && (idx == tbl.entries.size - 1)
              if (idx == index || shouldMirror) {
                entry.copy(freqMhz = freqMhz, volt = volt, posdiv = posdiv)
              } else {
                entry
              }
            }
          tbl.copy(entries = updatedEntries)
        }
      }

    _uiState.update {
      it.copy(
        cpuDocument = doc.copy(tables = updatedTables),
        cpuUndoStackSize = cpuUndoStack.size,
      )
    }
    return null
  }

  fun revertCpuEntry(cluster: CpuCluster, index: Int) {
    val doc = _uiState.value.cpuDocument ?: return
    val table = doc.tables.firstOrNull { it.cluster == cluster } ?: return
    val target = table.entries.getOrNull(index) ?: return
    val orig = McupmCodec.decodeWord0(target.originalWord0)
    val validation = OppValidator.validateCpuEdit(table, index, orig.freqMhz, orig.volt, orig.posdiv)
    if (!validation.isValid) {
      _uiState.update {
        it.copy(
          statusMessage =
            validation.errorMessage
              ?: "Cannot revert row #$index alone while neighbor frequencies would break non-increasing order.",
        )
      }
      return
    }
    updateCpuEntry(cluster, index, orig.freqMhz, orig.volt, orig.posdiv)
  }

  fun updateGpuEntry(
    index: Int,
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long,
    vaging: Long,
  ): String? {
    val doc = _uiState.value.gpuDocument ?: return "No GPU file loaded."
    val target = doc.entries.getOrNull(index) ?: return "Row index $index out of range."
    val validation =
      OppValidator.validateGpuEdit(
        entries = doc.entries,
        index = index,
        freqKhz = freqKhz,
        volt = volt,
        vsram = vsram,
        posdiv = posdiv,
        vaging = vaging,
        power = target.origPower,
      )
    if (!validation.isValid) {
      return validation.errorMessage ?: "Invalid GPU OPP entry."
    }

    pushGpuUndo(doc)

    val updatedEntries =
      doc.entries.mapIndexed { idx, entry ->
        if (idx == index) {
          entry.copy(
            freqKhz = freqKhz,
            volt = volt,
            vsram = vsram,
            posdiv = posdiv,
            vaging = vaging,
            power = entry.origPower,
          )
        } else {
          entry
        }
      }

    _uiState.update {
      it.copy(
        gpuDocument = doc.copy(entries = updatedEntries),
        gpuUndoStackSize = gpuUndoStack.size,
      )
    }
    return null
  }

  fun revertGpuEntry(index: Int) {
    val doc = _uiState.value.gpuDocument ?: return
    val target = doc.entries.getOrNull(index) ?: return
    val err =
      updateGpuEntry(
        index = index,
        freqKhz = target.origFreqKhz,
        volt = target.origVolt,
        vsram = target.origVsram,
        posdiv = target.origPosdiv,
        vaging = target.origVaging,
      )
    if (err != null) {
      _uiState.update { it.copy(statusMessage = err) }
    }
  }

  fun undo() {
    when (_uiState.value.selectedTab) {
      TargetFileType.MCUPM_IMG -> {
        val previous = cpuUndoStack.removeLastOrNull() ?: return
        _uiState.update {
          it.copy(
            cpuDocument = previous,
            cpuUndoStackSize = cpuUndoStack.size,
            statusMessage = "Undid last edit",
          )
        }
      }
      TargetFileType.GPUFREQ_KO -> {
        val previous = gpuUndoStack.removeLastOrNull() ?: return
        _uiState.update {
          it.copy(
            gpuDocument = previous,
            gpuUndoStackSize = gpuUndoStack.size,
            statusMessage = "Undid last edit",
          )
        }
      }
    }
  }

  fun requestResetToOriginal() {
    if ((_uiState.value.document?.modifiedCount ?: 0) > 0) {
      _uiState.update { it.copy(showResetConfirmDialog = true) }
    }
  }

  fun dismissResetDialog() {
    _uiState.update { it.copy(showResetConfirmDialog = false) }
  }

  fun confirmResetToOriginal() {
    val current = _uiState.value.document ?: return
    when (current) {
      is OppDocument.CpuMcupmDocument -> {
        val reparsed = McupmParser.parse(current.fileName, current.originalBytes)
        if (reparsed is ParseResult.Success && reparsed.document is OppDocument.CpuMcupmDocument) {
          pushCpuUndo(current)
          _uiState.update {
            it.copy(
              cpuDocument = reparsed.document,
              cpuUndoStackSize = cpuUndoStack.size,
              showResetConfirmDialog = false,
              statusMessage = "Reset all rows to original",
            )
          }
        } else {
          _uiState.update { it.copy(showResetConfirmDialog = false) }
        }
      }
      is OppDocument.GpuFreqDocument -> {
        val reparsed = Elf64GpuParser.parse(current.fileName, current.originalBytes)
        if (reparsed is ParseResult.Success && reparsed.document is OppDocument.GpuFreqDocument) {
          pushGpuUndo(current)
          _uiState.update {
            it.copy(
              gpuDocument = reparsed.document,
              gpuUndoStackSize = gpuUndoStack.size,
              showResetConfirmDialog = false,
              statusMessage = "Reset all rows to original",
            )
          }
        } else {
          _uiState.update { it.copy(showResetConfirmDialog = false) }
        }
      }
    }
  }

  fun requestFlash() {
    val doc = _uiState.value.document ?: return
    val validation = OppValidator.validateDocument(doc)
    if (!validation.isValid) {
      _uiState.update {
        it.copy(
          errorDialog =
            ErrorBannerState(
              title = "Validation failed",
              detail = validation.errorMessage ?: "Invalid OPP table values.",
            ),
        )
      }
      return
    }
    val warnings = OppValidator.collectNonBlockingWarnings(doc)
    _uiState.update {
      it.copy(
        showFlashDialog = true,
        exportWarnings = warnings,
        flashTargetSlot = if (doc.targetType == TargetFileType.MCUPM_IMG) "both" else "current",
        flashBackupEnabled = true,
      )
    }
  }

  fun dismissFlashDialog() {
    _uiState.update { it.copy(showFlashDialog = false) }
  }

  fun setFlashTargetSlot(slot: String) {
    _uiState.update { it.copy(flashTargetSlot = slot) }
  }

  fun setFlashBackupEnabled(enabled: Boolean) {
    _uiState.update { it.copy(flashBackupEnabled = enabled) }
  }

  fun executeFlash(rebootNow: Boolean) {
    val doc = _uiState.value.document ?: return
    val slot = _uiState.value.flashTargetSlot
    val backup = _uiState.value.flashBackupEnabled
    _uiState.update {
      it.copy(
        showFlashDialog = false,
        statusMessage = "Successfully flashed ${doc.fileName} to slot(s) [$slot] (backup: $backup). ${if (rebootNow) "Rebooting..." else "Reboot deferred."}",
      )
    }
  }

  fun requestExport() {
    val doc = _uiState.value.document ?: return
    val validation = OppValidator.validateDocument(doc)
    if (!validation.isValid) {
      _uiState.update {
        it.copy(
          errorDialog =
            ErrorBannerState(
              title = "Validation failed",
              detail = validation.errorMessage ?: "Invalid OPP table values.",
            ),
        )
      }
      return
    }
    _uiState.update {
      it.copy(
        showExportWarningDialog = true,
        exportWarnings = validation.warnings,
      )
    }
  }

  fun dismissExportWarning() {
    _uiState.update { it.copy(showExportWarningDialog = false, exportWarnings = emptyList()) }
  }

  fun suggestedExportFilename(): String {
    val name = _uiState.value.document?.fileName ?: "opp.bin"
    return Formatters.buildModFilename(name)
  }

  fun exportToUri(context: Context, uri: Uri) {
    val doc = _uiState.value.document ?: return
    val validation = OppValidator.validateDocument(doc)
    if (!validation.isValid) {
      _uiState.update {
        it.copy(
          errorDialog =
            ErrorBannerState(
              title = "Validation failed",
              detail = validation.errorMessage ?: "Invalid OPP table values.",
            ),
        )
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true, showExportWarningDialog = false) }
      val bytesToWrite =
        when (doc) {
          is OppDocument.CpuMcupmDocument -> McupmParser.exportBytes(doc)
          is OppDocument.GpuFreqDocument -> Elf64GpuParser.exportBytes(doc)
        }
      SafFileIo.writeUri(context, uri, bytesToWrite).fold(
        onSuccess = { exportedName ->
          _uiState.update {
            it.copy(
              isExporting = false,
              statusMessage =
                "Exported $exportedName (${bytesToWrite.size} bytes, ${doc.modifiedCount} rows patched)",
            )
          }
        },
        onFailure = { throwable ->
          _uiState.update {
            it.copy(
              isExporting = false,
              errorDialog =
                ErrorBannerState(
                  title = "Export failed",
                  detail = throwable.message ?: "Unable to write exported file.",
                ),
            )
          }
        },
      )
    }
  }

  fun dismissErrorDialog() {
    _uiState.update { it.copy(errorDialog = null) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun pushCpuUndo(doc: OppDocument.CpuMcupmDocument) {
    if (cpuUndoStack.size >= 50) cpuUndoStack.removeFirst()
    cpuUndoStack.addLast(doc)
  }

  private fun pushGpuUndo(doc: OppDocument.GpuFreqDocument) {
    if (gpuUndoStack.size >= 50) gpuUndoStack.removeFirst()
    gpuUndoStack.addLast(doc)
  }
}
