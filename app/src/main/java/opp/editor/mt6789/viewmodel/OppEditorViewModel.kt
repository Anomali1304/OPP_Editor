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
import opp.editor.mt6789.data.FlashSource
import opp.editor.mt6789.data.RebootTarget
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.data.SafFileIo
import opp.editor.mt6789.model.BackupFileInfo
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashProgress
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
  val cpuSyncEnabled: Boolean = false,
  val gpuSyncEnabled: Boolean = false,
  val gpuAutoVsramEnabled: Boolean = true,
  val freqStepMhz: Int = 25,
  val pendingActionTab: MainTab? = null,
  val cpuUndoStackSize: Int = 0,
  val gpuUndoStackSize: Int = 0,
  val cpuRedoStackSize: Int = 0,
  val gpuRedoStackSize: Int = 0,
  val isLoading: Boolean = false,
  val isDumpingMcupm: Boolean = false,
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
  val flashPickedImageSizeBytes: Long? = null,
  val flashSelectedBackupPath: String? = null,
  val availableBackups: List<BackupFileInfo> = emptyList(),
  val isLoadingBackups: Boolean = false,
  val pendingFlashWithBackup: Boolean = true,
  val isFlashing: Boolean = false,
  val showFlashLogScreen: Boolean = false,
  val liveFlashLogs: List<String> = emptyList(),
  val flashProgress: FlashProgress? = null,
  val showFlashConfirmDialog: Boolean = false,
  val showRebootAfterFlashDialog: Boolean = false,
  val showRebootVariantsDialog: Boolean = false,
  val pendingPowerRebootTarget: RebootTarget? = null,
  val lastFlashResult: FlashExecutionResult? = null,
  val errorDialog: ErrorBannerState? = null,
  val statusMessage: String? = null,
) {
  fun documentForTab(tab: MainTab): OppDocument? =
    when (tab) {
      MainTab.HOME -> null
      MainTab.CPU -> cpuDocument
      MainTab.GPU -> gpuDocument
      MainTab.FLASHER -> null
    }

  val document: OppDocument?
    get() = documentForTab(selectedTab)

  val activeActionDocument: OppDocument?
    get() = documentForTab(pendingActionTab ?: selectedTab)

  val undoStackSize: Int
    get() =
      when (selectedTab) {
        MainTab.HOME -> 0
        MainTab.CPU -> cpuUndoStackSize
        MainTab.GPU -> gpuUndoStackSize
        MainTab.FLASHER -> 0
      }

  val redoStackSize: Int
    get() =
      when (selectedTab) {
        MainTab.HOME -> 0
        MainTab.CPU -> cpuRedoStackSize
        MainTab.GPU -> gpuRedoStackSize
        MainTab.FLASHER -> 0
      }

  val activeFlashSourceName: String?
    get() =
      when {
        flashPartition == FlashPartition.MCUPM && flashUseEditorCpuDoc && cpuDocument != null ->
          "${cpuDocument.fileName} (CPU Editor)"
        flashSelectedBackupPath != null && flashPickedImageName != null ->
          "${flashPickedImageName} (Backup)"
        else -> flashPickedImageName
      }
}

class OppEditorViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(OppEditorUiState())
  val uiState: StateFlow<OppEditorUiState> = _uiState.asStateFlow()

  private val cpuUndoStack = ArrayDeque<OppDocument.CpuMcupmDocument>()
  private val gpuUndoStack = ArrayDeque<OppDocument.GpuFreqDocument>()
  private val cpuRedoStack = ArrayDeque<OppDocument.CpuMcupmDocument>()
  private val gpuRedoStack = ArrayDeque<OppDocument.GpuFreqDocument>()
  private var pickedFlashUri: Uri? = null

  fun setCpuSyncEnabled(enabled: Boolean) {
    _uiState.update { it.copy(cpuSyncEnabled = enabled) }
  }

  fun setGpuSyncEnabled(enabled: Boolean) {
    _uiState.update { it.copy(gpuSyncEnabled = enabled) }
  }

  fun setGpuAutoVsramEnabled(enabled: Boolean) {
    _uiState.update { it.copy(gpuAutoVsramEnabled = enabled) }
  }

  fun setFreqStepMhz(stepMhz: Int) {
    if (stepMhz !in listOf(25, 50, 75, 100)) return
    _uiState.update { it.copy(freqStepMhz = stepMhz) }
  }

  fun selectTab(tab: MainTab) {
    _uiState.update { it.copy(selectedTab = tab) }
    if ((tab == MainTab.FLASHER || tab == MainTab.HOME) && !_uiState.value.deviceSlotInfo.hasProbed) {
      probeFlashDevice()
    }
    if (tab == MainTab.FLASHER && _uiState.value.deviceSlotInfo.isRootAvailable && _uiState.value.availableBackups.isEmpty()) {
      refreshBackups()
    }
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

  fun dumpMcupmFromRoot() {
    if (_uiState.value.isDumpingMcupm) return
    viewModelScope.launch {
      _uiState.update { it.copy(isDumpingMcupm = true, errorDialog = null) }
      val info =
        if (_uiState.value.deviceSlotInfo.hasProbed) {
          _uiState.value.deviceSlotInfo
        } else {
          RootFlasher.probeDevice().also { probed ->
            _uiState.update { it.copy(deviceSlotInfo = probed) }
          }
        }
      RootFlasher.dumpActiveMcupm(info).fold(
        onSuccess = { (name, bytes) ->
          when (val parsed = McupmParser.parse(name, bytes)) {
            is ParseResult.Success -> {
              _uiState.update { it.copy(isDumpingMcupm = false) }
              loadParsedDocument(parsed.document)
              _uiState.update {
                it.copy(statusMessage = "Loaded active mcupm partition ($name)")
              }
            }
            is ParseResult.Error -> {
              _uiState.update {
                it.copy(
                  isDumpingMcupm = false,
                  errorDialog = ErrorBannerState(parsed.title, parsed.detail),
                )
              }
            }
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isDumpingMcupm = false,
              errorDialog =
                ErrorBannerState(
                  title = "Root dump failed",
                  detail = err.message ?: "Unable to read mcupm partition.",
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
        cpuRedoStack.clear()
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = MainTab.CPU,
            cpuDocument = document,
            selectedCpuCluster = CpuCluster.LITTLE_CPU,
            cpuUndoStackSize = 0,
            cpuRedoStackSize = 0,
            flashUseEditorCpuDoc =
              if (it.flashPartition == FlashPartition.MCUPM &&
                pickedFlashUri == null &&
                it.flashSelectedBackupPath == null
              ) {
                true
              } else {
                it.flashUseEditorCpuDoc
              },
          )
        }
      }
      is OppDocument.GpuFreqDocument -> {
        gpuUndoStack.clear()
        gpuRedoStack.clear()
        _uiState.update {
          it.copy(
            isLoading = false,
            selectedTab = MainTab.GPU,
            gpuDocument = document,
            gpuUndoStackSize = 0,
            gpuRedoStackSize = 0,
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
    sync: Boolean = false,
  ): String? {
    val doc = _uiState.value.cpuDocument ?: return "No CPU file loaded."
    val table = doc.tables.firstOrNull { it.cluster == cluster } ?: return "Table not found."
    val hasDup = table.entries.size >= 2 && table.entries.last().isDup
    if (hasDup && index == table.entries.lastIndex) {
      return "The last row mirrors row #${table.entries.lastIndex - 1}. Edit that row instead."
    }

    val roundedVolt = OppValidator.roundVoltStep(volt)
    val oldEntry = table.entries[index]
    val freqDelta = freqMhz - oldEntry.freqMhz
    val voltDelta = roundedVolt - oldEntry.volt

    val minFreq = OppValidator.getMinFreqMhz(table)
    val maxFreq = OppValidator.getMaxFreqMhz(cluster)
    val minVolt = OppValidator.getMinVolt10uV(table)
    val maxVolt = OppValidator.MAX_CPU_VOLT_10UV

    if (!sync) {
      val validation = OppValidator.validateCpuEdit(table, index, freqMhz, roundedVolt, posdiv)
      if (!validation.isValid) {
        return validation.errorMessage ?: "Invalid OPP entry."
      }
    } else {
      if (freqMhz < minFreq) {
        return "Below lower limit: stock bottom OPP is $minFreq MHz."
      }
      if (freqMhz > maxFreq) {
        return "Exceeds upper limit: maximum is $maxFreq MHz."
      }
      if (roundedVolt < minVolt) {
        return "Below lower limit: stock bottom voltage is ${Formatters.formatMv(minVolt)}."
      }
      if (roundedVolt > maxVolt) {
        return "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(maxVolt)}."
      }
    }

    val updatedTables =
      doc.tables.map { tbl ->
        if (tbl.cluster != cluster) {
          tbl
        } else {
          val tblHasDup = tbl.entries.size >= 2 && tbl.entries.last().isDup
          val updatedEntries =
            tbl.entries.mapIndexed { idx, entry ->
              val shouldMirror = tblHasDup && (index == tbl.entries.size - 2) && (idx == tbl.entries.size - 1)
              if (idx == index || shouldMirror) {
                entry.copy(freqMhz = freqMhz, volt = roundedVolt, posdiv = posdiv)
              } else if (sync) {
                val nextFreq = (entry.freqMhz + freqDelta).coerceIn(minFreq, maxFreq)
                val nextVolt =
                  OppValidator.roundVoltStep(
                    (entry.volt + voltDelta).coerceIn(minVolt, maxVolt),
                  )
                val nextPosdiv = if (nextFreq >= 1500) 0 else if (nextFreq >= 800) 1 else 2
                entry.copy(freqMhz = nextFreq, volt = nextVolt, posdiv = nextPosdiv)
              } else {
                entry
              }
            }
          val mutableEntries = updatedEntries.toMutableList()
          if (sync) {
            for (i in 1 until mutableEntries.size) {
              if (mutableEntries[i].freqMhz > mutableEntries[i - 1].freqMhz) {
                mutableEntries[i] = mutableEntries[i].copy(freqMhz = mutableEntries[i - 1].freqMhz)
              }
            }
            if (tblHasDup && mutableEntries.size >= 2) {
              mutableEntries[mutableEntries.lastIndex] = mutableEntries[mutableEntries.lastIndex].copy(
                freqMhz = mutableEntries[mutableEntries.lastIndex - 1].freqMhz,
                volt = mutableEntries[mutableEntries.lastIndex - 1].volt,
                posdiv = mutableEntries[mutableEntries.lastIndex - 1].posdiv,
              )
            }
          }
          tbl.copy(entries = mutableEntries)
        }
      }

    if (updatedTables == doc.tables) {
      return null
    }

    pushCpuUndo(doc)
    cpuRedoStack.clear()

    _uiState.update {
      it.copy(
        cpuDocument = doc.copy(tables = updatedTables),
        cpuUndoStackSize = cpuUndoStack.size,
        cpuRedoStackSize = 0,
      )
    }
    return null
  }

  fun adjustCpuEntry(
    cluster: CpuCluster,
    index: Int,
    freqDeltaMhz: Int,
    voltDelta10uV: Int,
    sync: Boolean,
  ): String? {
    val doc = _uiState.value.cpuDocument ?: return "No CPU file loaded."
    val table = doc.tables.firstOrNull { it.cluster == cluster } ?: return "Table not found."
    val entry = table.entries.getOrNull(index) ?: return "Row not found."
    val minFreq = OppValidator.getMinFreqMhz(table)
    val maxFreq = OppValidator.getMaxFreqMhz(cluster)
    val minVolt = OppValidator.getMinVolt10uV(table)
    val newFreq = (entry.freqMhz + freqDeltaMhz).coerceIn(minFreq, maxFreq)
    val newVolt = (entry.volt + voltDelta10uV).coerceIn(minVolt, OppValidator.MAX_CPU_VOLT_10UV)
    return updateCpuEntry(cluster, index, newFreq, newVolt, entry.posdiv, sync)
  }

  fun revertCpuEntry(cluster: CpuCluster, index: Int): String? {
    val doc = _uiState.value.cpuDocument ?: return "No CPU file loaded."
    val table = doc.tables.firstOrNull { it.cluster == cluster } ?: return "Table not found."
    val target = table.entries.getOrNull(index) ?: return "Row not found."
    val orig = McupmCodec.decodeWord0(target.originalWord0)
    val validation = OppValidator.validateCpuEdit(table, index, orig.freqMhz, orig.volt, orig.posdiv)
    if (!validation.isValid) {
      val msg =
        validation.errorMessage
          ?: "Cannot revert row #$index alone while neighbor frequencies would break non-increasing order."
      _uiState.update { it.copy(statusMessage = msg) }
      return msg
    }
    return updateCpuEntry(cluster, index, orig.freqMhz, orig.volt, orig.posdiv)
  }

  fun updateGpuEntry(
    index: Int,
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long = 1L,
    vaging: Long = 1875L,
    sync: Boolean = false,
  ): String? = updateGpuEntry(
    index = index,
    freqKhz = freqKhz,
    volt = volt,
    vsram = vsram,
    posdiv = posdiv,
    vaging = vaging,
    sync = sync,
    syncVsram = true,
  )

  fun updateGpuEntry(
    index: Int,
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long = 1L,
    vaging: Long = 1875L,
    sync: Boolean = false,
    syncVsram: Boolean = true,
  ): String? {
    val doc = _uiState.value.gpuDocument ?: return "No GPU file loaded."
    val target = doc.entries.getOrNull(index) ?: return "Row index $index out of range."
    val roundedVolt = OppValidator.roundVoltStep(volt)
    val voltDelta = roundedVolt - target.volt
    val targetVsram =
      if (syncVsram && voltDelta != 0L) {
        maxOf(target.vsram + voltDelta, maxOf(roundedVolt, 75_000L))
      } else {
        OppValidator.roundVoltStep(vsram)
      }
    val roundedVsram = OppValidator.roundVoltStep(targetVsram)
    val vsramDelta = roundedVsram - target.vsram
    val freqDeltaKhz = freqKhz - target.freqKhz

    if (!sync) {
      val validation =
        OppValidator.validateGpuEdit(
          entries = doc.entries,
          index = index,
          freqKhz = freqKhz,
          volt = roundedVolt,
          vsram = roundedVsram,
          posdiv = posdiv,
          vaging = vaging,
          power = target.origPower,
        )
      if (!validation.isValid) {
        return validation.errorMessage ?: "Invalid GPU OPP entry."
      }
    } else {
      if (freqKhz < OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ) {
        return "Below lower limit: minimum is ${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ)}."
      }
      if (freqKhz > OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ) {
        return "Exceeds upper limit: maximum is ${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)}."
      }
      if (roundedVolt < OppValidator.GPU_CUSTOM_MIN_VOLT_10UV) {
        return "Below lower limit: minimum voltage is ${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}."
      }
      if (roundedVolt > OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        return "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}."
      }
      if (roundedVsram < OppValidator.GPU_CUSTOM_MIN_VOLT_10UV) {
        return "Below lower limit: minimum VSRAM is ${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}."
      }
      if (roundedVsram > OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        return "Exceeds upper limit: maximum VSRAM is ${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}."
      }
    }

    val updatedEntries =
      doc.entries.mapIndexed { idx, entry ->
        if (idx == index) {
          entry.copy(
            freqKhz = freqKhz,
            volt = roundedVolt,
            vsram = roundedVsram,
            posdiv = posdiv,
            vaging = vaging,
            power = entry.origPower,
          )
        } else if (sync) {
          val nextFreqKhz =
            (entry.freqKhz + freqDeltaKhz).coerceIn(
              OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ,
              OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ,
            )
          val nextVolt =
            OppValidator.roundVoltStep(
              (entry.volt + voltDelta).coerceIn(
                OppValidator.GPU_CUSTOM_MIN_VOLT_10UV,
                OppValidator.GPU_CUSTOM_MAX_VOLT_10UV,
              ),
            )
          val nextVsram =
            if (syncVsram && voltDelta != 0L) {
              maxOf(entry.vsram + voltDelta, maxOf(nextVolt, 75_000L))
                .coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
            } else {
              OppValidator.roundVoltStep(
                (entry.vsram + vsramDelta).coerceIn(
                  OppValidator.GPU_CUSTOM_MIN_VOLT_10UV,
                  OppValidator.GPU_CUSTOM_MAX_VOLT_10UV,
                ),
              )
            }
          entry.copy(
            freqKhz = nextFreqKhz,
            volt = nextVolt,
            vsram = nextVsram,
            posdiv = entry.posdiv,
            vaging = entry.vaging,
            power = entry.origPower,
          )
        } else {
          entry
        }
      }

    val mutableEntries = updatedEntries.toMutableList()
    if (sync) {
      for (i in 1 until mutableEntries.size) {
        if (mutableEntries[i].freqKhz > mutableEntries[i - 1].freqKhz) {
          mutableEntries[i] = mutableEntries[i].copy(freqKhz = mutableEntries[i - 1].freqKhz)
        }
      }
    }

    if (mutableEntries == doc.entries) {
      return null
    }

    pushGpuUndo(doc)
    gpuRedoStack.clear()

    _uiState.update {
      it.copy(
        gpuDocument = doc.copy(entries = mutableEntries),
        gpuUndoStackSize = gpuUndoStack.size,
        gpuRedoStackSize = 0,
      )
    }
    return null
  }

  fun adjustGpuEntry(
    index: Int,
    freqDeltaKhz: Long,
    voltDelta10uV: Long,
    vsramDelta10uV: Long,
    sync: Boolean = false,
    syncVsram: Boolean = true,
  ): String? {
    val doc = _uiState.value.gpuDocument ?: return "No GPU file loaded."
    val entry = doc.entries.getOrNull(index) ?: return "Row not found."
    val newFreq = (entry.freqKhz + freqDeltaKhz).coerceIn(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ, OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)
    val newVolt = (entry.volt + voltDelta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
    val newVsram =
      if (syncVsram && voltDelta10uV != 0L) {
        maxOf(entry.vsram + voltDelta10uV, maxOf(newVolt, 75_000L))
          .coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
      } else {
        (entry.vsram + vsramDelta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
      }
    return updateGpuEntry(
      index = index,
      freqKhz = newFreq,
      volt = newVolt,
      vsram = newVsram,
      posdiv = entry.posdiv,
      vaging = entry.vaging,
      sync = sync,
      syncVsram = syncVsram,
    )
  }

  fun revertGpuEntry(index: Int): String? {
    val doc = _uiState.value.gpuDocument ?: return "No GPU file loaded."
    val target = doc.entries.getOrNull(index) ?: return "Row not found."
    val err =
      updateGpuEntry(
        index = index,
        freqKhz = target.origFreqKhz,
        volt = target.origVolt,
        vsram = target.origVsram,
        posdiv = target.origPosdiv,
        vaging = target.origVaging,
        sync = false,
        syncVsram = false,
      )
    if (err != null) {
      _uiState.update { it.copy(statusMessage = err) }
    }
    return err
  }

  fun undo(tab: MainTab = _uiState.value.selectedTab) {
    when (tab) {
      MainTab.HOME -> Unit
      MainTab.CPU -> {
        val current = _uiState.value.cpuDocument
        var previous = cpuUndoStack.removeLastOrNull()
        while (previous != null && current != null && previous.tables == current.tables) {
          previous = cpuUndoStack.removeLastOrNull()
        }
        val targetDoc = previous ?: run {
          _uiState.update { it.copy(cpuUndoStackSize = cpuUndoStack.size) }
          return
        }
        if (current != null) {
          pushCpuRedo(current)
        }
        _uiState.update {
          it.copy(
            cpuDocument = targetDoc,
            cpuUndoStackSize = cpuUndoStack.size,
            cpuRedoStackSize = cpuRedoStack.size,
            statusMessage = "Undid last CPU edit",
          )
        }
      }
      MainTab.GPU -> {
        val current = _uiState.value.gpuDocument
        var previous = gpuUndoStack.removeLastOrNull()
        while (previous != null && current != null && previous.entries == current.entries) {
          previous = gpuUndoStack.removeLastOrNull()
        }
        val targetDoc = previous ?: run {
          _uiState.update { it.copy(gpuUndoStackSize = gpuUndoStack.size) }
          return
        }
        if (current != null) {
          pushGpuRedo(current)
        }
        _uiState.update {
          it.copy(
            gpuDocument = targetDoc,
            gpuUndoStackSize = gpuUndoStack.size,
            gpuRedoStackSize = gpuRedoStack.size,
            statusMessage = "Undid last GPU edit",
          )
        }
      }
      MainTab.FLASHER -> Unit
    }
  }

  fun redo(tab: MainTab = _uiState.value.selectedTab) {
    when (tab) {
      MainTab.HOME -> Unit
      MainTab.CPU -> {
        val current = _uiState.value.cpuDocument
        var next = cpuRedoStack.removeLastOrNull()
        while (next != null && current != null && next.tables == current.tables) {
          next = cpuRedoStack.removeLastOrNull()
        }
        val targetDoc = next ?: run {
          _uiState.update { it.copy(cpuRedoStackSize = cpuRedoStack.size) }
          return
        }
        if (current != null) {
          pushCpuUndo(current)
        }
        _uiState.update {
          it.copy(
            cpuDocument = targetDoc,
            cpuUndoStackSize = cpuUndoStack.size,
            cpuRedoStackSize = cpuRedoStack.size,
            statusMessage = "Redid CPU edit",
          )
        }
      }
      MainTab.GPU -> {
        val current = _uiState.value.gpuDocument
        var next = gpuRedoStack.removeLastOrNull()
        while (next != null && current != null && next.entries == current.entries) {
          next = gpuRedoStack.removeLastOrNull()
        }
        val targetDoc = next ?: run {
          _uiState.update { it.copy(gpuRedoStackSize = gpuRedoStack.size) }
          return
        }
        if (current != null) {
          pushGpuUndo(current)
        }
        _uiState.update {
          it.copy(
            gpuDocument = targetDoc,
            gpuUndoStackSize = gpuUndoStack.size,
            gpuRedoStackSize = gpuRedoStack.size,
            statusMessage = "Redid GPU edit",
          )
        }
      }
      MainTab.FLASHER -> Unit
    }
  }

  fun requestResetToOriginal(tab: MainTab = _uiState.value.selectedTab) {
    if ((_uiState.value.documentForTab(tab)?.modifiedCount ?: 0) > 0) {
      _uiState.update { it.copy(showResetConfirmDialog = true, pendingActionTab = tab) }
    }
  }

  fun dismissResetDialog() {
    _uiState.update { it.copy(showResetConfirmDialog = false, pendingActionTab = null) }
  }

  fun confirmResetToOriginal() {
    val targetTab = _uiState.value.pendingActionTab ?: _uiState.value.selectedTab
    val current = _uiState.value.documentForTab(targetTab) ?: return
    when (current) {
      is OppDocument.CpuMcupmDocument -> {
        val reparsed = McupmParser.parse(current.fileName, current.originalBytes)
        if (reparsed is ParseResult.Success && reparsed.document is OppDocument.CpuMcupmDocument) {
          if (reparsed.document.tables != current.tables) {
            pushCpuUndo(current)
            cpuRedoStack.clear()
          }
          _uiState.update {
            it.copy(
              cpuDocument = reparsed.document,
              cpuUndoStackSize = cpuUndoStack.size,
              cpuRedoStackSize = cpuRedoStack.size,
              showResetConfirmDialog = false,
              pendingActionTab = null,
              statusMessage = "Reset all CPU rows to original",
            )
          }
        } else {
          _uiState.update { it.copy(showResetConfirmDialog = false, pendingActionTab = null) }
        }
      }
      is OppDocument.GpuFreqDocument -> {
        val reparsed = Elf64GpuParser.parse(current.fileName, current.originalBytes)
        if (reparsed is ParseResult.Success && reparsed.document is OppDocument.GpuFreqDocument) {
          if (reparsed.document.entries != current.entries) {
            pushGpuUndo(current)
            gpuRedoStack.clear()
          }
          _uiState.update {
            it.copy(
              gpuDocument = reparsed.document,
              gpuUndoStackSize = gpuUndoStack.size,
              gpuRedoStackSize = gpuRedoStack.size,
              showResetConfirmDialog = false,
              pendingActionTab = null,
              statusMessage = "Reset all GPU rows to original",
            )
          }
        } else {
          _uiState.update { it.copy(showResetConfirmDialog = false, pendingActionTab = null) }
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
      _uiState.update { it.copy(flashUseEditorCpuDoc = true, flashSelectedBackupPath = null) }
    }
    selectTab(MainTab.FLASHER)
  }

  fun probeFlashDevice() {
    if (_uiState.value.isProbingDevice) return
    viewModelScope.launch {
      _uiState.update { it.copy(isProbingDevice = true) }
      val info = RootFlasher.probeDevice()
      _uiState.update { it.copy(isProbingDevice = false, deviceSlotInfo = info) }
      if (info.isRootAvailable && _uiState.value.selectedTab == MainTab.FLASHER) {
        refreshBackups()
      }
    }
  }

  fun refreshBackups() {
    if (_uiState.value.isLoadingBackups) return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingBackups = true) }
      RootFlasher.listBackups().fold(
        onSuccess = { backups ->
          _uiState.update { it.copy(isLoadingBackups = false, availableBackups = backups) }
        },
        onFailure = {
          _uiState.update { it.copy(isLoadingBackups = false) }
        },
      )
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
        pickedFlashUri = null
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
        flashSelectedBackupPath = if (keepPicked) state.flashSelectedBackupPath else null,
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
      pickedFlashUri = null
      _uiState.update {
        it.copy(
          flashPartition = FlashPartition.MCUPM,
          flashUseEditorCpuDoc = true,
          flashSelectedBackupPath = null,
        )
      }
    }
  }

  fun selectBackupForRestore(backup: BackupFileInfo) {
    val partition = backup.partitionHint ?: _uiState.value.flashPartition
    val slotTarget =
      if (partition.supportsBothSlots) _uiState.value.flashSlotTarget else FlashSlotTarget.ACTIVE_ONLY
    pickedFlashUri = null
    _uiState.update {
      it.copy(
        flashPartition = partition,
        flashSlotTarget = slotTarget,
        flashUseEditorCpuDoc = false,
        flashPickedImageName = backup.fileName,
        flashPickedImageSizeBytes = backup.sizeBytes,
        flashSelectedBackupPath = backup.fullPath,
        pendingFlashWithBackup = false,
        showFlashConfirmDialog = true,
      )
    }
  }

  fun pickFlashImage(context: Context, uri: Uri) {
    val partition = _uiState.value.flashPartition
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      SafFileIo.readFileMetadata(context, uri, "${partition.partitionName}.img").fold(
        onSuccess = { meta ->
          val validationError =
            FlashPartition.validateImageFilename(meta.displayName, partition)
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
            pickedFlashUri = uri
            _uiState.update {
              it.copy(
                isLoading = false,
                flashUseEditorCpuDoc = false,
                flashSelectedBackupPath = null,
                flashPickedImageName = meta.displayName,
                flashPickedImageSizeBytes = meta.sizeBytes,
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
    } else if ((pickedFlashUri == null && state.flashSelectedBackupPath == null) ||
      (state.flashPickedImageSizeBytes ?: 0L) <= 0L
    ) {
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

    val source: FlashSource =
      when {
        partition == FlashPartition.MCUPM && state.flashUseEditorCpuDoc && state.cpuDocument != null -> {
          val exportedBytes =
            runCatching { McupmParser.exportBytes(state.cpuDocument) }
              .getOrElse { err ->
                _uiState.update {
                  it.copy(
                    showFlashConfirmDialog = false,
                    errorDialog =
                      ErrorBannerState(
                        title = "Export verification failed",
                        detail = err.message ?: "Unable to verify patched mcupm image before flashing.",
                      ),
                  )
                }
                return
              }
          FlashSource.Bytes(
            fileName = state.cpuDocument.fileName,
            bytes = exportedBytes,
          )
        }
        state.flashSelectedBackupPath != null && state.flashPickedImageName != null ->
          FlashSource.DeviceFile(
            fileName = state.flashPickedImageName,
            path = state.flashSelectedBackupPath,
            sizeBytes = state.flashPickedImageSizeBytes ?: 0L,
          )
        pickedFlashUri != null ->
          FlashSource.SafUri(
            fileName = state.flashPickedImageName ?: "${partition.partitionName}.img",
            uri = pickedFlashUri!!,
            sizeBytes = state.flashPickedImageSizeBytes ?: 0L,
          )
        else -> return
      }

    viewModelScope.launch {
      val headerLogs =
        listOf(
          "- Preparing ${partition.partitionName}: ${source.fileName} (${Formatters.formatFileSize(source.sizeBytes)})",
          "- Target: ${slotTarget.label}",
        )
      _uiState.update {
        it.copy(
          showFlashConfirmDialog = false,
          showFlashLogScreen = true,
          isFlashing = true,
          liveFlashLogs = headerLogs,
          flashProgress = FlashProgress(stage = "Initializing...", detail = source.fileName),
          lastFlashResult = null,
        )
      }
      val probedInfo = RootFlasher.probeDevice()
      val result =
        RootFlasher.backupAndFlash(
          context = context,
          partition = partition,
          slotTarget = slotTarget,
          source = source,
          createBackup = createBackup,
          deviceInfo = probedInfo,
          onProgress = { progress ->
            _uiState.update { current -> current.copy(flashProgress = progress) }
          },
          onLog = { line ->
            _uiState.update { current ->
              current.copy(liveFlashLogs = current.liveFlashLogs + line)
            }
          },
        )
      _uiState.update { current ->
        current.copy(
          isFlashing = false,
          flashProgress = null,
          deviceSlotInfo = probedInfo,
          lastFlashResult = result,
          showRebootAfterFlashDialog = false,
          statusMessage = null,
          errorDialog = null,
        )
      }
      if (createBackup && result.success) {
        refreshBackups()
      }
    }
  }

  fun closeFlashLogScreen() {
    if (!_uiState.value.isFlashing) {
      _uiState.update { it.copy(showFlashLogScreen = false) }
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

  fun openPowerOptions() {
    _uiState.update { it.copy(showRebootVariantsDialog = true) }
  }

  fun dismissPowerOptions() {
    _uiState.update { it.copy(showRebootVariantsDialog = false) }
  }

  fun requestPowerReboot(target: RebootTarget) {
    _uiState.update {
      it.copy(
        showRebootVariantsDialog = false,
        pendingPowerRebootTarget = target,
      )
    }
  }

  fun dismissPowerRebootDialog() {
    _uiState.update {
      it.copy(
        pendingPowerRebootTarget = null,
        showRebootVariantsDialog = true,
      )
    }
  }

  fun confirmPowerReboot() {
    val target = _uiState.value.pendingPowerRebootTarget ?: return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          pendingPowerRebootTarget = null,
          showRebootVariantsDialog = false,
        )
      }
      RootFlasher.rebootDevice(target).fold(
        onSuccess = {
          _uiState.update { it.copy(statusMessage = "Rebooting (${target.buttonLabel})...") }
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

  fun rebootDeviceNow() {
    viewModelScope.launch {
      _uiState.update { it.copy(showRebootAfterFlashDialog = false) }
      RootFlasher.rebootDevice(RebootTarget.SYSTEM).fold(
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

  fun requestExport(tab: MainTab = _uiState.value.selectedTab) {
    val doc = _uiState.value.documentForTab(tab) ?: return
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
        pendingActionTab = tab,
        exportWarnings = validation.warnings,
      )
    }
  }

  fun dismissExportWarning() {
    _uiState.update {
      it.copy(
        showExportWarningDialog = false,
        pendingActionTab = null,
        exportWarnings = emptyList(),
      )
    }
  }

  fun beginDocumentExport() {
    _uiState.update {
      it.copy(
        showExportWarningDialog = false,
        exportWarnings = emptyList(),
      )
    }
  }

  fun suggestedExportFilename(tab: MainTab? = null): String {
    val resolvedTab = tab ?: _uiState.value.pendingActionTab ?: _uiState.value.selectedTab
    val doc = _uiState.value.documentForTab(resolvedTab) ?: return "opp_mod.bin"
    return Formatters.buildFreqExportFilename(doc)
  }

  fun exportToUri(context: Context, uri: Uri) {
    val resolvedTab = _uiState.value.pendingActionTab ?: _uiState.value.selectedTab
    val doc = _uiState.value.documentForTab(resolvedTab) ?: return
    val validation = OppValidator.validateDocument(doc)
    if (!validation.isValid) {
      _uiState.update {
        it.copy(
          pendingActionTab = null,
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
        runCatching {
          when (doc) {
            is OppDocument.CpuMcupmDocument -> McupmParser.exportBytes(doc)
            is OppDocument.GpuFreqDocument -> Elf64GpuParser.exportBytes(doc)
          }
        }.getOrElse { err ->
          _uiState.update {
            it.copy(
              isExporting = false,
              pendingActionTab = null,
              errorDialog =
                ErrorBannerState(
                  title = "Export verification failed",
                  detail = err.message ?: "Exported binary did not pass verification.",
                ),
            )
          }
          return@launch
        }
      SafFileIo.writeUri(context, uri, bytesToWrite).fold(
        onSuccess = { exportedName ->
          _uiState.update {
            it.copy(
              isExporting = false,
              pendingActionTab = null,
              statusMessage =
                "Exported $exportedName (${Formatters.formatFileSize(bytesToWrite.size.toLong())}, ${doc.modifiedCount} rows patched)",
            )
          }
        },
        onFailure = { throwable ->
          _uiState.update {
            it.copy(
              isExporting = false,
              pendingActionTab = null,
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
    if (cpuUndoStack.lastOrNull()?.tables == doc.tables) return
    if (cpuUndoStack.size >= 50) cpuUndoStack.removeFirst()
    cpuUndoStack.addLast(doc)
  }

  private fun pushGpuUndo(doc: OppDocument.GpuFreqDocument) {
    if (gpuUndoStack.lastOrNull()?.entries == doc.entries) return
    if (gpuUndoStack.size >= 50) gpuUndoStack.removeFirst()
    gpuUndoStack.addLast(doc)
  }

  private fun pushCpuRedo(doc: OppDocument.CpuMcupmDocument) {
    if (cpuRedoStack.lastOrNull()?.tables == doc.tables) return
    if (cpuRedoStack.size >= 50) cpuRedoStack.removeFirst()
    cpuRedoStack.addLast(doc)
  }

  private fun pushGpuRedo(doc: OppDocument.GpuFreqDocument) {
    if (gpuRedoStack.lastOrNull()?.entries == doc.entries) return
    if (gpuRedoStack.size >= 50) gpuRedoStack.removeFirst()
    gpuRedoStack.addLast(doc)
  }
}
