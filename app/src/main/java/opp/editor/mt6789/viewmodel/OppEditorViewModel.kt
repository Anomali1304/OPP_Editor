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
import opp.editor.mt6789.data.DeviceSlotInfo
import opp.editor.mt6789.data.FlashExecutionResult
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.data.SafFileIo
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.model.TargetFileType
import opp.editor.mt6789.util.Formatters

data class ErrorBannerState(
  val title: String,
  val detail: String,
)

data class OppEditorUiState(
  val selectedTab: MainTab = MainTab.HOME,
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
  val deviceSlotInfo: DeviceSlotInfo = DeviceSlotInfo(),
  val isProbingDevice: Boolean = false,
  val flashPartition: FlashPartition = FlashPartition.MCUPM,
  val flashSlotTarget: FlashSlotTarget = FlashSlotTarget.ACTIVE_ONLY,
  val flashUseEditorCpuDoc: Boolean = false,
  val flashPickedImageName: String? = null,
  val flashPickedImageSizeBytes: Int? = null,
  val pendingFlashWithBackup: Boolean = true,
  val isFlashing: Boolean = false,
  val showFlashConfirmDialog: Boolean = false,
  val showRebootAfterFlashDialog: Boolean = false,
  val lastFlashResult: FlashExecutionResult? = null,
  val errorDialog: ErrorBannerState? = null,
  val statusMessage: String? = null,
) {
  val document: OppDocument?
    get() =
      when (selectedTab) {
        MainTab.HOME -> null
        MainTab.CPU -> cpuDocument
        MainTab.GPU -> gpuDocument
        MainTab.FLASHER -> null
      }

  val undoStackSize: Int
    get() =
      when (selectedTab) {
        MainTab.HOME -> 0
        MainTab.CPU -> cpuUndoStackSize
        MainTab.GPU -> gpuUndoStackSize
        MainTab.FLASHER -> 0
      }

  val activeFlashSourceName: String?
    get() =
      if (flashPartition == FlashPartition.MCUPM && flashUseEditorCpuDoc && cpuDocument != null) {
        "${cpuDocument.fileName} (CPU Editor)"
      } else {
        flashPickedImageName
      }
}

class OppEditorViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(OppEditorUiState())
  val uiState: StateFlow<OppEditorUiState> = _uiState.asStateFlow()

  private val cpuUndoStack = ArrayDeque<OppDocument.CpuMcupmDocument>()
  private val gpuUndoStack = ArrayDeque<OppDocument.GpuFreqDocument>()
  private var lastCpuEditTarget: Pair<CpuCluster, Int>? = null
  private var lastGpuEditTarget: Int? = null
  private var pickedFlashBytes: ByteArray? = null

  fun selectTab(tab: MainTab) {
    lastCpuEditTarget = null
    lastGpuEditTarget = null
    _uiState.update { it.copy(selectedTab = tab) }
    if ((tab == MainTab.FLASHER || tab == MainTab.HOME) && !_uiState.value.deviceSlotInfo.hasProbed) {
      probeFlashDevice()
    }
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
        lastCpuEditTarget = null
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = MainTab.CPU,
            cpuDocument = document,
            selectedCpuCluster = CpuCluster.LITTLE_CPU,
            cpuUndoStackSize = 0,
            flashUseEditorCpuDoc =
              if (it.flashPartition == FlashPartition.MCUPM && pickedFlashBytes == null) {
                true
              } else {
                it.flashUseEditorCpuDoc
              },
          )
        }
      }
      is OppDocument.GpuFreqDocument -> {
        gpuUndoStack.clear()
        lastGpuEditTarget = null
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = MainTab.GPU,
            gpuDocument = document,
            gpuUndoStackSize = 0,
          )
        }
      }
    }
  }

  fun selectCpuCluster(cluster: CpuCluster) {
    lastCpuEditTarget = null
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

    val targetKey = cluster to index
    if (lastCpuEditTarget != targetKey) {
      pushCpuUndo(doc)
      lastCpuEditTarget = targetKey
    }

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
    lastCpuEditTarget = null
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

    if (lastGpuEditTarget != index) {
      pushGpuUndo(doc)
      lastGpuEditTarget = index
    }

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
    lastGpuEditTarget = null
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
      MainTab.HOME -> Unit
      MainTab.CPU -> {
        val previous = cpuUndoStack.removeLastOrNull() ?: return
        lastCpuEditTarget = null
        _uiState.update {
          it.copy(
            cpuDocument = previous,
            cpuUndoStackSize = cpuUndoStack.size,
            statusMessage = "Undid last edit",
          )
        }
      }
      MainTab.GPU -> {
        val previous = gpuUndoStack.removeLastOrNull() ?: return
        lastGpuEditTarget = null
        _uiState.update {
          it.copy(
            gpuDocument = previous,
            gpuUndoStackSize = gpuUndoStack.size,
            statusMessage = "Undid last edit",
          )
        }
      }
      MainTab.FLASHER -> Unit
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
    lastCpuEditTarget = null
    lastGpuEditTarget = null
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

  fun openFlasherFromActiveEditor() {
    val currentTab = _uiState.value.selectedTab
    val partition =
      if (currentTab == MainTab.GPU) FlashPartition.VENDOR_DLKM else FlashPartition.MCUPM
    setFlashPartition(partition)
    if (partition == FlashPartition.MCUPM && _uiState.value.cpuDocument != null) {
      _uiState.update { it.copy(flashUseEditorCpuDoc = true) }
    }
    selectTab(MainTab.FLASHER)
  }

  fun probeFlashDevice() {
    if (_uiState.value.isProbingDevice) return
    viewModelScope.launch {
      _uiState.update { it.copy(isProbingDevice = true) }
      val info = RootFlasher.probeDevice()
      _uiState.update { it.copy(isProbingDevice = false, deviceSlotInfo = info) }
    }
  }

  fun setFlashPartition(partition: FlashPartition) {
    _uiState.update { state ->
      val enforcedSlot =
        if (partition.supportsBothSlots) state.flashSlotTarget else FlashSlotTarget.ACTIVE_ONLY
      val keepPicked =
        state.flashPickedImageName?.let {
          FlashPartition.validateImageFilename(it, partition) == null
        } ?: false
      if (!keepPicked) {
        pickedFlashBytes = null
      }
      val useEditorCpu =
        partition == FlashPartition.MCUPM &&
          state.cpuDocument != null &&
          (!keepPicked || state.flashUseEditorCpuDoc)
      state.copy(
        flashPartition = partition,
        flashSlotTarget = enforcedSlot,
        flashUseEditorCpuDoc = useEditorCpu,
        flashPickedImageName = if (keepPicked) state.flashPickedImageName else null,
        flashPickedImageSizeBytes = if (keepPicked) state.flashPickedImageSizeBytes else null,
      )
    }
  }

  fun setFlashSlotTarget(target: FlashSlotTarget) {
    val partition = _uiState.value.flashPartition
    val effectiveTarget =
      if (partition.supportsBothSlots) target else FlashSlotTarget.ACTIVE_ONLY
    _uiState.update { it.copy(flashSlotTarget = effectiveTarget) }
  }

  fun useEditorCpuImageForFlash() {
    if (_uiState.value.cpuDocument != null) {
      _uiState.update {
        it.copy(
          flashPartition = FlashPartition.MCUPM,
          flashUseEditorCpuDoc = true,
        )
      }
    }
  }

  fun pickFlashImage(context: Context, uri: Uri) {
    val partition = _uiState.value.flashPartition
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      SafFileIo.readUri(context, uri, "${partition.partitionName}.img").fold(
        onSuccess = { loaded ->
          val validationError =
            FlashPartition.validateImageFilename(loaded.displayName, partition)
          if (validationError != null) {
            _uiState.update {
              it.copy(
                isLoading = false,
                errorDialog =
                  ErrorBannerState(
                    title = "Unsupported partition file",
                    detail = validationError,
                  ),
              )
            }
          } else {
            pickedFlashBytes = loaded.bytes
            _uiState.update {
              it.copy(
                isLoading = false,
                flashUseEditorCpuDoc = false,
                flashPickedImageName = loaded.displayName,
                flashPickedImageSizeBytes = loaded.bytes.size,
              )
            }
          }
        },
        onFailure = { throwable ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorDialog =
                ErrorBannerState(
                  title = "Failed to read file",
                  detail = throwable.message ?: "Unable to open the selected image file.",
                ),
            )
          }
        },
      )
    }
  }

  fun requestFlashConfirm(withBackup: Boolean) {
    val state = _uiState.value
    if (state.flashPartition == FlashPartition.MCUPM && state.flashUseEditorCpuDoc) {
      val cpuDoc = state.cpuDocument ?: return
      val validation = OppValidator.validateDocument(cpuDoc)
      if (!validation.isValid) {
        _uiState.update {
          it.copy(
            errorDialog =
              ErrorBannerState(
                title = "Validation failed",
                detail = validation.errorMessage ?: "Invalid CPU OPP table values.",
              ),
          )
        }
        return
      }
    } else if (pickedFlashBytes == null || (state.flashPickedImageSizeBytes ?: 0) <= 0) {
      _uiState.update {
        it.copy(
          errorDialog =
            ErrorBannerState(
              title = "No image selected",
              detail = "Please select a ${state.flashPartition.partitionName} image file first.",
            ),
        )
      }
      return
    }
    _uiState.update {
      it.copy(
        pendingFlashWithBackup = withBackup,
        showFlashConfirmDialog = true,
      )
    }
  }

  fun dismissFlashConfirmDialog() {
    _uiState.update { it.copy(showFlashConfirmDialog = false) }
  }

  fun executeFlash(context: Context) {
    val state = _uiState.value
    val partition = state.flashPartition
    val slotTarget =
      if (partition.supportsBothSlots) state.flashSlotTarget else FlashSlotTarget.ACTIVE_ONLY
    val createBackup = state.pendingFlashWithBackup

    val sourceName: String
    val imageBytes: ByteArray
    if (partition == FlashPartition.MCUPM && state.flashUseEditorCpuDoc && state.cpuDocument != null) {
      sourceName = state.cpuDocument.fileName
      imageBytes = McupmParser.exportBytes(state.cpuDocument)
    } else {
      val bytes = pickedFlashBytes ?: return
      sourceName = state.flashPickedImageName ?: "${partition.partitionName}.img"
      imageBytes = bytes
    }

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          showFlashConfirmDialog = false,
          isFlashing = true,
          lastFlashResult = null,
        )
      }
      val probedInfo = RootFlasher.probeDevice()
      val result =
        RootFlasher.backupAndFlash(
          context = context,
          partition = partition,
          slotTarget = slotTarget,
          imageBytes = imageBytes,
          sourceFileName = sourceName,
          createBackup = createBackup,
          deviceInfo = probedInfo,
        )
      _uiState.update { current ->
        current.copy(
          isFlashing = false,
          deviceSlotInfo = probedInfo,
          lastFlashResult = result,
          showRebootAfterFlashDialog = result.success,
          statusMessage = null,
          errorDialog =
            if (!result.success) {
              ErrorBannerState(
                title = result.errorTitle ?: "Flash failed",
                detail = result.errorDetail ?: "Failed to write to partition.",
              )
            } else {
              null
            },
        )
      }
    }
  }

  fun requestManualRebootDialog() {
    if (_uiState.value.lastFlashResult?.success == true) {
      _uiState.update { it.copy(showRebootAfterFlashDialog = true) }
    }
  }

  fun dismissRebootAfterFlashDialog() {
    _uiState.update {
      it.copy(
        showRebootAfterFlashDialog = false,
        statusMessage = "Reboot postponed",
      )
    }
  }

  fun rebootDeviceNow() {
    viewModelScope.launch {
      _uiState.update { it.copy(showRebootAfterFlashDialog = false) }
      RootFlasher.rebootDevice().fold(
        onSuccess = {
          _uiState.update { it.copy(statusMessage = "Rebooting device...") }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              errorDialog =
                ErrorBannerState(
                  title = "Reboot failed",
                  detail = err.message ?: "Unable to run reboot command via root.",
                ),
            )
          }
        },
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
