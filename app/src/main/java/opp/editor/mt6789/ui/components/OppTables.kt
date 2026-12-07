package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.ui.theme.AppMonoFont
import opp.editor.mt6789.util.Formatters

private enum class CpuField { FREQ, VOLT }
private data class CpuQuickEditTarget(
  val index: Int,
  val field: CpuField,
  val initialValue: String,
)

private enum class GpuField { FREQ, VOLT, VSRAM }
private data class GpuQuickEditTarget(
  val index: Int,
  val field: GpuField,
  val initialValue: String,
)

private val FREQ_STEP_OPTIONS = listOf(25, 50, 75, 100)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuOppTabContent(
  document: OppDocument.CpuMcupmDocument,
  selectedCpuCluster: CpuCluster,
  syncMode: Boolean,
  onSyncModeChange: (Boolean) -> Unit,
  freqStepMhz: Int,
  onFreqStepChange: (Int) -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int, Boolean) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> String?,
) {
  val activeTable =
    document.tables.firstOrNull { it.cluster == selectedCpuCluster } ?: document.tables.first()
  val selectedIndex =
    document.tables.indexOfFirst { it.cluster == selectedCpuCluster }.coerceAtLeast(0)
  var quickEditTarget by remember { mutableStateOf<CpuQuickEditTarget?>(null) }
  val listState = rememberLazyListState()

  var limitWarning by remember { mutableStateOf<String?>(null) }
  var limitWarningTick by remember { mutableIntStateOf(0) }
  fun showLimitWarning(message: String) {
    limitWarning = message
    limitWarningTick++
  }
  LaunchedEffect(limitWarningTick) {
    if (limitWarningTick > 0) {
      delay(2200)
      limitWarning = null
    }
  }

  val minFreq = OppValidator.getMinFreqMhz(activeTable)
  val maxFreq = OppValidator.getMaxFreqMhz(activeTable.cluster)
  val minVolt = OppValidator.getMinVolt10uV(activeTable)
  val maxVolt = OppValidator.MAX_CPU_VOLT_10UV

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
      PrimaryTabRow(
        selectedTabIndex = selectedIndex,
      ) {
        document.tables.forEachIndexed { idx, table ->
          val modCount = table.visibleModifiedCount
          val countSuffix = if (modCount > 0) " ($modCount)" else ""
          Tab(
            selected = selectedIndex == idx,
            onClick = { onSelectCpuCluster(table.cluster) },
            text = {
              Text(
                text = "${table.cluster.shortTitle}$countSuffix",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("cluster_chip_${table.cluster.name.lowercase()}"),
          )
        }
      }

      val visibleRows = activeTable.visibleEntries

      Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SingleSyncModeCard(
          title = "Sync OPPs",
          subtitle = if (syncMode) "Shift other OPPs proportionally" else "Edit a single OPP only",
          checked = syncMode,
          onToggle = onSyncModeChange,
          icon = Icons.Rounded.Sync,
          testTag = "cpu_inline_sync_switch_${activeTable.cluster.name.lowercase()}",
        )

        FreqStepSelectorBar(
          selectedStepMhz = freqStepMhz,
          onSelectStepMhz = onFreqStepChange,
        )

        OppListSummaryBar(
          oppCount = visibleRows.size,
          modifiedCount = activeTable.visibleModifiedCount,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 156.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(
            items = visibleRows,
            key = { it.index },
          ) { entry ->
            val origDecoded = remember(entry.originalWord0) { McupmCodec.decodeWord0(entry.originalWord0) }
            CpuOppCard(
              index = entry.index,
              freqMhz = entry.freqMhz,
              volt10uV = entry.volt,
              origFreqMhz = origDecoded.freqMhz,
              origVolt10uV = origDecoded.volt,
              freqStepMhz = freqStepMhz,
              isModified = entry.isModified,
              testTag = "cpu_row_${entry.index}",
              onRevert = {
                val err = onRevertCpuEntry(activeTable.cluster, entry.index)
                if (err != null) showLimitWarning(err)
              },
              onFreqTap = {
                quickEditTarget =
                  CpuQuickEditTarget(
                    index = entry.index,
                    field = CpuField.FREQ,
                    initialValue = entry.freqMhz.toString(),
                  )
              },
              onVoltTap = {
                quickEditTarget =
                  CpuQuickEditTarget(
                    index = entry.index,
                    field = CpuField.VOLT,
                    initialValue = Formatters.formatMvValue(entry.volt),
                  )
              },
              onFreqDelta = { deltaMhz ->
                val rawTarget = entry.freqMhz + deltaMhz
                when {
                  rawTarget < minFreq -> {
                    if (entry.freqMhz > minFreq) {
                      val err =
                        onUpdateCpuEntry(
                          activeTable.cluster,
                          entry.index,
                          minFreq,
                          entry.volt,
                          entry.posdiv,
                          syncMode,
                        )
                      showLimitWarning(err ?: "Reached lower limit: stock bottom OPP is $minFreq MHz.")
                    } else {
                      showLimitWarning("Lower limit: stock bottom OPP is $minFreq MHz.")
                    }
                  }
                  rawTarget > maxFreq -> {
                    if (entry.freqMhz < maxFreq) {
                      val err =
                        onUpdateCpuEntry(
                          activeTable.cluster,
                          entry.index,
                          maxFreq,
                          entry.volt,
                          entry.posdiv,
                          syncMode,
                        )
                      showLimitWarning(err ?: "Reached upper limit: maximum is $maxFreq MHz.")
                    } else {
                      showLimitWarning("Upper limit: maximum is $maxFreq MHz.")
                    }
                  }
                  else -> {
                    val err =
                      onUpdateCpuEntry(
                        activeTable.cluster,
                        entry.index,
                        rawTarget,
                        entry.volt,
                        entry.posdiv,
                        syncMode,
                      )
                    if (err != null) showLimitWarning(err)
                  }
                }
              },
              onVoltDelta = { delta10uV ->
                val rawTarget = entry.volt + delta10uV
                when {
                  rawTarget < minVolt -> {
                    if (entry.volt > minVolt) {
                      val err =
                        onUpdateCpuEntry(
                          activeTable.cluster,
                          entry.index,
                          entry.freqMhz,
                          minVolt,
                          entry.posdiv,
                          syncMode,
                        )
                      showLimitWarning(
                        err ?: "Reached lower limit: stock bottom voltage is ${Formatters.formatMv(minVolt)}.",
                      )
                    } else {
                      showLimitWarning(
                        "Lower limit: stock bottom voltage is ${Formatters.formatMv(minVolt)}.",
                      )
                    }
                  }
                  rawTarget > maxVolt -> {
                    if (entry.volt < maxVolt) {
                      val err =
                        onUpdateCpuEntry(
                          activeTable.cluster,
                          entry.index,
                          entry.freqMhz,
                          maxVolt,
                          entry.posdiv,
                          syncMode,
                        )
                      showLimitWarning(err ?: "Reached upper limit: maximum voltage is ${Formatters.formatMv(maxVolt)}.")
                    } else {
                      showLimitWarning("Upper limit: maximum voltage is ${Formatters.formatMv(maxVolt)}.")
                    }
                  }
                  else -> {
                    val err =
                      onUpdateCpuEntry(
                        activeTable.cluster,
                        entry.index,
                        entry.freqMhz,
                        rawTarget,
                        entry.posdiv,
                        syncMode,
                      )
                    if (err != null) showLimitWarning(err)
                  }
                }
              },
            )
          }
        }

        LimitWarningBanner(
          message = limitWarning,
          modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }
  }

  quickEditTarget?.let { target ->
    val entry = activeTable.visibleEntries.firstOrNull { it.index == target.index }
    if (entry != null) {
      val origDecoded = remember(entry.originalWord0) { McupmCodec.decodeWord0(entry.originalWord0) }
      when (target.field) {
        CpuField.FREQ -> {
          val freqChanged = entry.freqMhz != origDecoded.freqMhz
          val hasReset = freqChanged || entry.isModified
          val doubleStep = freqStepMhz * 2
          QuickValueEditDialog(
            title = "Edit Frequency",
            subtitle = "${activeTable.cluster.shortTitle} OPP #${target.index.toString().padStart(2, '0')} · $minFreq–$maxFreq MHz",
            initialValue = target.initialValue,
            unit = "MHz",
            quickDeltas = listOf(
              -freqStepMhz.toDouble() to "-$freqStepMhz",
              freqStepMhz.toDouble() to "+$freqStepMhz",
              -doubleStep.toDouble() to "-$doubleStep",
              doubleStep.toDouble() to "+$doubleStep",
            ),
            originalValueLabel =
              if (freqChanged) "${origDecoded.freqMhz} MHz"
              else "${origDecoded.freqMhz} MHz · ${Formatters.formatMv(origDecoded.volt)}",
            resetLabel = if (freqChanged) "Reset" else "Reset OPP",
            onReset =
              if (hasReset) {
                {
                  if (freqChanged) {
                    onUpdateCpuEntry(
                      activeTable.cluster,
                      target.index,
                      origDecoded.freqMhz,
                      entry.volt,
                      entry.posdiv,
                      false,
                    )
                  } else {
                    onRevertCpuEntry(activeTable.cluster, target.index)
                  }
                }
              } else {
                null
              },
            validateInput = { typed ->
              val parsed = typed.toIntOrNull() ?: return@QuickValueEditDialog "Enter a valid frequency in MHz."
              when {
                parsed < minFreq -> "Below lower limit: stock bottom OPP is $minFreq MHz."
                parsed > maxFreq -> "Exceeds upper limit: maximum is $maxFreq MHz."
                !syncMode ->
                  OppValidator.validateCpuEdit(
                    activeTable,
                    target.index,
                    parsed,
                    entry.volt,
                    entry.posdiv,
                  ).errorMessage
                else -> null
              }
            },
            onConfirm = { typed ->
              val parsedMhz = typed.toIntOrNull() ?: return@QuickValueEditDialog "Enter a valid frequency in MHz."
              onUpdateCpuEntry(
                activeTable.cluster,
                target.index,
                parsedMhz,
                entry.volt,
                entry.posdiv,
                syncMode,
              )
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        CpuField.VOLT -> {
          val voltChanged = entry.volt != origDecoded.volt
          val hasReset = voltChanged || entry.isModified
          QuickValueEditDialog(
            title = "Edit Voltage",
            subtitle = "${activeTable.cluster.shortTitle} OPP #${target.index.toString().padStart(2, '0')} · ${Formatters.formatMv(minVolt)}–${Formatters.formatMv(maxVolt)}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = "Voltage will be rounded to the nearest 6.25 mV step.",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            originalValueLabel =
              if (voltChanged) Formatters.formatMv(origDecoded.volt)
              else "${origDecoded.freqMhz} MHz · ${Formatters.formatMv(origDecoded.volt)}",
            resetLabel = if (voltChanged) "Reset" else "Reset OPP",
            onReset =
              if (hasReset) {
                {
                  if (voltChanged) {
                    onUpdateCpuEntry(
                      activeTable.cluster,
                      target.index,
                      entry.freqMhz,
                      origDecoded.volt,
                      entry.posdiv,
                      false,
                    )
                  } else {
                    onRevertCpuEntry(activeTable.cluster, target.index)
                  }
                }
              } else {
                null
              },
            validateInput = { typed ->
              val raw10uV = Formatters.parseMvTo10uV(typed)?.toInt()
                ?: return@QuickValueEditDialog "Enter a valid voltage in mV."
              val rounded = OppValidator.roundVoltStep(raw10uV)
              when {
                rounded < minVolt -> "Below lower limit: stock bottom voltage is ${Formatters.formatMv(minVolt)}."
                rounded > maxVolt -> "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(maxVolt)}."
                else -> null
              }
            },
            onConfirm = { typed ->
              val parsedMv = typed.toDoubleOrNull() ?: return@QuickValueEditDialog "Enter a valid voltage in mV."
              val volt10uV = (parsedMv * 100.0).roundToInt()
              onUpdateCpuEntry(
                activeTable.cluster,
                target.index,
                entry.freqMhz,
                volt10uV,
                entry.posdiv,
                syncMode,
              )
            },
            onDismiss = { quickEditTarget = null },
          )
        }
      }
    } else {
      quickEditTarget = null
    }
  }
}

@Composable
fun GpuOppTabContent(
  document: OppDocument.GpuFreqDocument,
  syncAll: Boolean,
  onSyncAllChange: (Boolean) -> Unit,
  autoVsram: Boolean,
  onAutoVsramChange: (Boolean) -> Unit,
  freqStepMhz: Int,
  onFreqStepChange: (Int) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long, Boolean, Boolean) -> String?,
  onRevertGpuEntry: (Int) -> String?,
) {
  val listState = rememberLazyListState()
  var quickEditTarget by remember { mutableStateOf<GpuQuickEditTarget?>(null) }

  var limitWarning by remember { mutableStateOf<String?>(null) }
  var limitWarningTick by remember { mutableIntStateOf(0) }
  fun showLimitWarning(message: String) {
    limitWarning = message
    limitWarningTick++
  }
  LaunchedEffect(limitWarningTick) {
    if (limitWarningTick > 0) {
      delay(2200)
      limitWarning = null
    }
  }

  val minFreqKhz = OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ
  val maxFreqKhz = OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ
  val minVolt10uV = OppValidator.GPU_CUSTOM_MIN_VOLT_10UV
  val maxVolt10uV = OppValidator.GPU_CUSTOM_MAX_VOLT_10UV

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CompactSyncToggleCard(
            title = "Sync OPPs",
            icon = Icons.Rounded.Sync,
            checked = syncAll,
            onToggle = onSyncAllChange,
            testTag = "gpu_sync_freq_switch",
            modifier = Modifier.weight(1f),
          )
          CompactSyncToggleCard(
            title = "Auto VSRAM",
            icon = Icons.Rounded.FlashOn,
            checked = autoVsram,
            onToggle = onAutoVsramChange,
            testTag = "gpu_sync_vsram_switch",
            modifier = Modifier.weight(1f),
          )
        }

        FreqStepSelectorBar(
          selectedStepMhz = freqStepMhz,
          onSelectStepMhz = onFreqStepChange,
        )

        OppListSummaryBar(
          oppCount = document.entries.size,
          modifiedCount = document.modifiedCount,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 156.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          itemsIndexed(
            items = document.entries,
            key = { _, item -> "gpu_${item.index}" },
          ) { idx, entry ->
            val nextRowVolt = document.entries.getOrNull(idx + 1)?.volt
            val warnings =
              remember(entry, nextRowVolt) {
                OppValidator.collectGpuEntryWarnings(entry, nextRowVolt)
              }
            val showWarning = warnings.isNotEmpty() && (entry.isModified || entry.vsram < entry.volt)

            GpuOppCard(
              index = entry.index,
              freqKhz = entry.freqKhz,
              volt10uV = entry.volt,
              vsram10uV = entry.vsram,
              origFreqKhz = entry.origFreqKhz,
              origVolt10uV = entry.origVolt,
              origVsram10uV = entry.origVsram,
              freqStepMhz = freqStepMhz,
              isModified = entry.isModified,
              hasWarning = showWarning,
              testTag = "gpu_row_${entry.index}",
              onRevert = {
                val err = onRevertGpuEntry(entry.index)
                if (err != null) showLimitWarning(err)
              },
              onFreqTap = {
                quickEditTarget =
                  GpuQuickEditTarget(
                    index = entry.index,
                    field = GpuField.FREQ,
                    initialValue = Formatters.formatMhzValueFromKhz(entry.freqKhz),
                  )
              },
              onVoltTap = {
                quickEditTarget =
                  GpuQuickEditTarget(
                    index = entry.index,
                    field = GpuField.VOLT,
                    initialValue = Formatters.formatMvValue(entry.volt),
                  )
              },
              onVsramTap = {
                quickEditTarget =
                  GpuQuickEditTarget(
                    index = entry.index,
                    field = GpuField.VSRAM,
                    initialValue = Formatters.formatMvValue(entry.vsram),
                  )
              },
              onFreqDelta = { deltaKhz ->
                val rawTarget = entry.freqKhz + deltaKhz
                when {
                  rawTarget < minFreqKhz -> {
                    if (entry.freqKhz > minFreqKhz) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          minFreqKhz,
                          entry.volt,
                          entry.vsram,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          autoVsram,
                        )
                      showLimitWarning(err ?: "Reached lower limit: minimum is ${Formatters.formatKhzToMhz(minFreqKhz)}.")
                    } else {
                      showLimitWarning("Lower limit: minimum is ${Formatters.formatKhzToMhz(minFreqKhz)}.")
                    }
                  }
                  rawTarget > maxFreqKhz -> {
                    if (entry.freqKhz < maxFreqKhz) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          maxFreqKhz,
                          entry.volt,
                          entry.vsram,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          autoVsram,
                        )
                      showLimitWarning(err ?: "Reached upper limit: maximum is ${Formatters.formatKhzToMhz(maxFreqKhz)}.")
                    } else {
                      showLimitWarning("Upper limit: maximum is ${Formatters.formatKhzToMhz(maxFreqKhz)}.")
                    }
                  }
                  else -> {
                    val err =
                      onUpdateGpuEntry(
                        entry.index,
                        rawTarget,
                        entry.volt,
                        entry.vsram,
                        entry.posdiv,
                        entry.vaging,
                        syncAll,
                        autoVsram,
                      )
                    if (err != null) showLimitWarning(err)
                  }
                }
              },
              onVoltDelta = { delta10uV ->
                val rawTarget = entry.volt + delta10uV
                val targetVolt = rawTarget.coerceIn(minVolt10uV, maxVolt10uV)
                val newVsram =
                  if (autoVsram) {
                    maxOf(entry.vsram + (targetVolt - entry.volt), maxOf(targetVolt, 75_000L))
                      .coerceIn(minVolt10uV, maxVolt10uV)
                  } else {
                    entry.vsram
                  }
                when {
                  rawTarget < minVolt10uV -> {
                    if (entry.volt > minVolt10uV) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          entry.freqKhz,
                          minVolt10uV,
                          newVsram,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          autoVsram,
                        )
                      showLimitWarning(err ?: "Reached lower limit: minimum voltage is ${Formatters.formatMv(minVolt10uV)}.")
                    } else {
                      showLimitWarning("Lower limit: minimum voltage is ${Formatters.formatMv(minVolt10uV)}.")
                    }
                  }
                  rawTarget > maxVolt10uV -> {
                    if (entry.volt < maxVolt10uV) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          entry.freqKhz,
                          maxVolt10uV,
                          newVsram,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          autoVsram,
                        )
                      showLimitWarning(err ?: "Reached upper limit: maximum voltage is ${Formatters.formatMv(maxVolt10uV)}.")
                    } else {
                      showLimitWarning("Upper limit: maximum voltage is ${Formatters.formatMv(maxVolt10uV)}.")
                    }
                  }
                  else -> {
                    val err =
                      onUpdateGpuEntry(
                        entry.index,
                        entry.freqKhz,
                        targetVolt,
                        newVsram,
                        entry.posdiv,
                        entry.vaging,
                        syncAll,
                        autoVsram,
                      )
                    if (err != null) showLimitWarning(err)
                  }
                }
              },
              onVsramDelta = { delta10uV ->
                val rawTarget = entry.vsram + delta10uV
                when {
                  rawTarget < minVolt10uV -> {
                    if (entry.vsram > minVolt10uV) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          entry.freqKhz,
                          entry.volt,
                          minVolt10uV,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          false,
                        )
                      showLimitWarning(err ?: "Reached lower limit: minimum VSRAM is ${Formatters.formatMv(minVolt10uV)}.")
                    } else {
                      showLimitWarning("Lower limit: minimum VSRAM is ${Formatters.formatMv(minVolt10uV)}.")
                    }
                  }
                  rawTarget > maxVolt10uV -> {
                    if (entry.vsram < maxVolt10uV) {
                      val err =
                        onUpdateGpuEntry(
                          entry.index,
                          entry.freqKhz,
                          entry.volt,
                          maxVolt10uV,
                          entry.posdiv,
                          entry.vaging,
                          syncAll,
                          false,
                        )
                      showLimitWarning(err ?: "Reached upper limit: maximum VSRAM is ${Formatters.formatMv(maxVolt10uV)}.")
                    } else {
                      showLimitWarning("Upper limit: maximum VSRAM is ${Formatters.formatMv(maxVolt10uV)}.")
                    }
                  }
                  else -> {
                    val err =
                      onUpdateGpuEntry(
                        entry.index,
                        entry.freqKhz,
                        entry.volt,
                        rawTarget,
                        entry.posdiv,
                        entry.vaging,
                        syncAll,
                        false,
                      )
                    if (err != null) showLimitWarning(err)
                  }
                }
              },
            )
          }
        }

        LimitWarningBanner(
          message = limitWarning,
          modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }
  }

  quickEditTarget?.let { target ->
    val entry = document.entries.getOrNull(target.index)
    if (entry != null) {
      when (target.field) {
        GpuField.FREQ -> {
          val freqChanged = entry.freqKhz != entry.origFreqKhz
          val hasReset = freqChanged || entry.isModified
          val doubleStep = freqStepMhz * 2
          QuickValueEditDialog(
            title = "Edit GPU Frequency",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')} · ${Formatters.formatMhzValueFromKhz(minFreqKhz)}–${Formatters.formatMhzValueFromKhz(maxFreqKhz)} MHz",
            initialValue = target.initialValue,
            unit = "MHz",
            isDecimal = true,
            quickDeltas = listOf(
              -freqStepMhz.toDouble() to "-$freqStepMhz",
              freqStepMhz.toDouble() to "+$freqStepMhz",
              -doubleStep.toDouble() to "-$doubleStep",
              doubleStep.toDouble() to "+$doubleStep",
            ),
            originalValueLabel =
              if (freqChanged) Formatters.formatKhzToMhz(entry.origFreqKhz)
              else "${Formatters.formatKhzToMhz(entry.origFreqKhz)} · ${Formatters.formatMv(entry.origVolt)}",
            resetLabel = if (freqChanged) "Reset" else "Reset OPP",
            onReset =
              if (hasReset) {
                {
                  if (freqChanged) {
                    onUpdateGpuEntry(
                      target.index,
                      entry.origFreqKhz,
                      entry.volt,
                      entry.vsram,
                      entry.posdiv,
                      entry.vaging,
                      false,
                      false,
                    )
                  } else {
                    onRevertGpuEntry(target.index)
                  }
                }
              } else {
                null
              },
            validateInput = { typed ->
              val newKhz = Formatters.parseMhzToKhz(typed)
                ?: return@QuickValueEditDialog "Enter a valid frequency in MHz."
              when {
                newKhz < minFreqKhz -> "Below lower limit: minimum is ${Formatters.formatKhzToMhz(minFreqKhz)}."
                newKhz > maxFreqKhz -> "Exceeds upper limit: maximum is ${Formatters.formatKhzToMhz(maxFreqKhz)}."
                !syncAll ->
                  OppValidator.validateGpuEdit(
                    entries = document.entries,
                    index = target.index,
                    freqKhz = newKhz,
                    volt = entry.volt,
                    vsram = entry.vsram,
                    posdiv = entry.posdiv,
                    vaging = entry.vaging,
                    power = entry.origPower,
                  ).errorMessage
                else -> null
              }
            },
            onConfirm = { typed ->
              val newKhz = Formatters.parseMhzToKhz(typed)
                ?: return@QuickValueEditDialog "Enter a valid frequency in MHz."
              onUpdateGpuEntry(
                target.index,
                newKhz,
                entry.volt,
                entry.vsram,
                entry.posdiv,
                entry.vaging,
                syncAll,
                autoVsram,
              )
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        GpuField.VOLT -> {
          val voltChanged = entry.volt != entry.origVolt
          val hasReset = voltChanged || entry.isModified
          QuickValueEditDialog(
            title = "Edit GPU Voltage",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')} · ${Formatters.formatMv(minVolt10uV)}–${Formatters.formatMv(maxVolt10uV)}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = if (autoVsram) "Rounds to 6.25 mV. Auto VSRAM is active (VSRAM will follow)." else "Rounds to 6.25 mV steps.",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            originalValueLabel =
              if (voltChanged) Formatters.formatMv(entry.origVolt)
              else "${Formatters.formatKhzToMhz(entry.origFreqKhz)} · ${Formatters.formatMv(entry.origVolt)}",
            resetLabel = if (voltChanged) "Reset" else "Reset OPP",
            onReset =
              if (hasReset) {
                {
                  if (voltChanged) {
                    val resetVsram =
                      if (autoVsram) {
                        maxOf(entry.origVolt, 75_000L).coerceIn(minVolt10uV, maxVolt10uV)
                      } else {
                        entry.vsram
                      }
                    onUpdateGpuEntry(
                      target.index,
                      entry.freqKhz,
                      entry.origVolt,
                      resetVsram,
                      entry.posdiv,
                      entry.vaging,
                      false,
                      autoVsram,
                    )
                  } else {
                    onRevertGpuEntry(target.index)
                  }
                }
              } else {
                null
              },
            validateInput = { typed ->
              val rawVolt = Formatters.parseMvTo10uV(typed)
                ?: return@QuickValueEditDialog "Enter a valid voltage in mV."
              val rounded = OppValidator.roundVoltStep(rawVolt)
              when {
                rounded < minVolt10uV -> "Below lower limit: minimum voltage is ${Formatters.formatMv(minVolt10uV)}."
                rounded > maxVolt10uV -> "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(maxVolt10uV)}."
                else -> null
              }
            },
            onConfirm = { typed ->
              val newVolt = Formatters.parseMvTo10uV(typed)
                ?: return@QuickValueEditDialog "Enter a valid voltage in mV."
              val voltDelta = newVolt - entry.volt
              val newVsram =
                if (autoVsram) {
                  maxOf(entry.vsram + voltDelta, maxOf(newVolt, 75_000L))
                    .coerceIn(minVolt10uV, maxVolt10uV)
                } else {
                  entry.vsram
                }
              onUpdateGpuEntry(
                target.index,
                entry.freqKhz,
                newVolt,
                newVsram,
                entry.posdiv,
                entry.vaging,
                syncAll,
                autoVsram,
              )
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        GpuField.VSRAM -> {
          val vsramChanged = entry.vsram != entry.origVsram
          val hasReset = vsramChanged || entry.isModified
          QuickValueEditDialog(
            title = "Edit VSRAM",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')} · ${Formatters.formatMv(minVolt10uV)}–${Formatters.formatMv(maxVolt10uV)}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = "Rounds to 6.25 mV. Driver rule requires VSRAM ≥ Volt (min 750 mV).",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            originalValueLabel =
              if (vsramChanged) Formatters.formatMv(entry.origVsram)
              else "VSRAM ${Formatters.formatMv(entry.origVsram)}",
            resetLabel = if (vsramChanged) "Reset" else "Reset OPP",
            onReset =
              if (hasReset) {
                {
                  if (vsramChanged) {
                    onUpdateGpuEntry(
                      target.index,
                      entry.freqKhz,
                      entry.volt,
                      entry.origVsram,
                      entry.posdiv,
                      entry.vaging,
                      false,
                      false,
                    )
                  } else {
                    onRevertGpuEntry(target.index)
                  }
                }
              } else {
                null
              },
            validateInput = { typed ->
              val rawVsram = Formatters.parseMvTo10uV(typed)
                ?: return@QuickValueEditDialog "Enter a valid VSRAM voltage in mV."
              val rounded = OppValidator.roundVoltStep(rawVsram)
              when {
                rounded < minVolt10uV -> "Below lower limit: minimum VSRAM is ${Formatters.formatMv(minVolt10uV)}."
                rounded > maxVolt10uV -> "Exceeds upper limit: maximum VSRAM is ${Formatters.formatMv(maxVolt10uV)}."
                else -> null
              }
            },
            onConfirm = { typed ->
              val newVsram = Formatters.parseMvTo10uV(typed)
                ?: return@QuickValueEditDialog "Enter a valid VSRAM voltage in mV."
              onUpdateGpuEntry(
                target.index,
                entry.freqKhz,
                entry.volt,
                newVsram,
                entry.posdiv,
                entry.vaging,
                syncAll,
                false,
              )
            },
            onDismiss = { quickEditTarget = null },
          )
        }
      }
    } else {
      quickEditTarget = null
    }
  }
}

@Composable
private fun LimitWarningBanner(
  message: String?,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = message != null,
    enter = fadeIn() + slideInVertically { -it / 2 },
    exit = fadeOut() + slideOutVertically { -it / 2 },
    modifier = modifier,
  ) {
    if (message != null) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = CircleShape,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier.testTag("opp_limit_warning_banner"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun FreqStepSelectorBar(
  selectedStepMhz: Int,
  onSelectStepMhz: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Tune,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = "Step",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FREQ_STEP_OPTIONS.forEach { step ->
          val selected = selectedStepMhz == step
          Surface(
            onClick = { onSelectStepMhz(step) },
            shape = CircleShape,
            color =
              if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
              },
            border =
              if (selected) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
              } else {
                null
              },
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 36.dp)
                .testTag("freq_step_$step"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
              Text(
                text = "$step",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontFamily = AppMonoFont,
                  fontFeatureSettings = "tnum",
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color =
                  if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }
      Text(
        text = "MHz",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun SingleSyncModeCard(
  title: String,
  subtitle: String,
  checked: Boolean,
  onToggle: (Boolean) -> Unit,
  icon: ImageVector,
  testTag: String,
) {
  Surface(
    onClick = { onToggle(!checked) },
    color =
      if (checked) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint =
          if (checked) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color =
            if (checked) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color =
            if (checked) {
              MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}

@Composable
private fun CompactSyncToggleCard(
  title: String,
  icon: ImageVector,
  checked: Boolean,
  onToggle: (Boolean) -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = { onToggle(!checked) },
    color =
      if (checked) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    shape = MaterialTheme.shapes.medium,
    modifier = modifier.heightIn(min = 56.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint =
          if (checked) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color =
          if (checked) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Switch(
        checked = checked,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}

@Composable
private fun CpuOppCard(
  index: Int,
  freqMhz: Int,
  volt10uV: Int,
  origFreqMhz: Int,
  origVolt10uV: Int,
  freqStepMhz: Int,
  isModified: Boolean,
  testTag: String,
  onRevert: () -> Unit,
  onFreqTap: () -> Unit,
  onVoltTap: () -> Unit,
  onFreqDelta: (Int) -> Unit,
  onVoltDelta: (Int) -> Unit,
) {
  val containerColor =
    if (isModified) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    }

  val border =
    if (isModified) {
      BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    } else {
      BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    }

  Surface(
    color = containerColor,
    shape = MaterialTheme.shapes.medium,
    border = border,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color =
            if (isModified) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.surfaceContainerHighest
            },
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = "OPP #${index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.labelSmall.copy(
              fontFamily = AppMonoFont,
              fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color =
              if (isModified) {
                MaterialTheme.colorScheme.onPrimary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
          )
        }

        if (isModified) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = "Edited",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
            TextButton(
              onClick = onRevert,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.height(28.dp),
            ) {
              Icon(Icons.Rounded.Restore, contentDescription = "Reset this row", modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(3.dp))
              Text("Reset", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        TwoColumnMetricStepper(
          title = "FREQUENCY",
          badgeText = "±$freqStepMhz MHz",
          valueText = "$freqMhz",
          unitText = "MHz",
          origText = if (freqMhz != origFreqMhz) "$origFreqMhz MHz" else null,
          onTapValue = onFreqTap,
          onDecrease = { onFreqDelta(-freqStepMhz) },
          onIncrease = { onFreqDelta(freqStepMhz) },
          decreaseDescription = "Decrease frequency by $freqStepMhz MHz",
          increaseDescription = "Increase frequency by $freqStepMhz MHz",
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )

        TwoColumnMetricStepper(
          title = "VOLTAGE",
          valueText = Formatters.formatMvValue(volt10uV),
          unitText = "mV",
          origText = if (volt10uV != origVolt10uV) "${Formatters.formatMvValue(origVolt10uV)} mV" else null,
          onTapValue = onVoltTap,
          onDecrease = { onVoltDelta(-625) },
          onIncrease = { onVoltDelta(625) },
          decreaseDescription = "Decrease voltage by 6.25 mV",
          increaseDescription = "Increase voltage by 6.25 mV",
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    }
  }
}

@Composable
private fun GpuOppCard(
  index: Int,
  freqKhz: Long,
  volt10uV: Long,
  vsram10uV: Long,
  origFreqKhz: Long,
  origVolt10uV: Long,
  origVsram10uV: Long,
  freqStepMhz: Int,
  isModified: Boolean,
  hasWarning: Boolean,
  testTag: String,
  onRevert: () -> Unit,
  onFreqTap: () -> Unit,
  onVoltTap: () -> Unit,
  onVsramTap: () -> Unit,
  onFreqDelta: (Long) -> Unit,
  onVoltDelta: (Long) -> Unit,
  onVsramDelta: (Long) -> Unit,
) {
  val containerColor =
    if (isModified) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerLow
    }

  val border =
    if (isModified) {
      BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    } else {
      BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
    }

  Surface(
    color = containerColor,
    shape = MaterialTheme.shapes.medium,
    border = border,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color =
              if (isModified) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
              },
            shape = RoundedCornerShape(10.dp),
          ) {
            Text(
              text = "OPP #${index.toString().padStart(2, '0')}",
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = AppMonoFont,
                fontFeatureSettings = "tnum",
              ),
              fontWeight = FontWeight.Bold,
              color =
                if (isModified) {
                  MaterialTheme.colorScheme.onPrimary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
          }

          if (hasWarning) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = if (vsram10uV < volt10uV) "VSRAM < Volt" else "Warning",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
          }
        }

        if (isModified) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = "Edited",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
            TextButton(
              onClick = onRevert,
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
              modifier = Modifier.height(28.dp),
            ) {
              Icon(Icons.Rounded.Restore, contentDescription = "Reset this row", modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(3.dp))
              Text("Reset", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }

      // 3 parallel columns: Freq | Volt | VSRAM
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val freqStepKhz = freqStepMhz * 1000L
        ThreeColumnMetricStepper(
          title = "FREQ",
          badgeText = "±$freqStepMhz",
          valueText = Formatters.formatMhzValueFromKhz(freqKhz),
          unitText = "MHz",
          origText = if (freqKhz != origFreqKhz) Formatters.formatMhzValueFromKhz(origFreqKhz) else null,
          onTapValue = onFreqTap,
          onDecrease = { onFreqDelta(-freqStepKhz) },
          onIncrease = { onFreqDelta(freqStepKhz) },
          decreaseDescription = "Decrease frequency by $freqStepMhz MHz",
          increaseDescription = "Increase frequency by $freqStepMhz MHz",
          modifier = Modifier.weight(1f),
        )

        ThreeColumnMetricStepper(
          title = "VOLT",
          valueText = Formatters.formatMvValue(volt10uV),
          unitText = "mV",
          origText = if (volt10uV != origVolt10uV) Formatters.formatMvValue(origVolt10uV) else null,
          onTapValue = onVoltTap,
          onDecrease = { onVoltDelta(-625L) },
          onIncrease = { onVoltDelta(625L) },
          decreaseDescription = "Decrease voltage by 6.25 mV",
          increaseDescription = "Increase voltage by 6.25 mV",
          modifier = Modifier.weight(1f),
        )

        val margin10uV = vsram10uV - volt10uV
        val badgeText =
          if (margin10uV == 0L) "+0" else Formatters.formatSignedDeltaMv(vsram10uV, volt10uV)
        ThreeColumnMetricStepper(
          title = "VSRAM",
          badgeText = badgeText,
          badgeIsError = margin10uV < 0L,
          valueText = Formatters.formatMvValue(vsram10uV),
          unitText = "mV",
          origText = if (vsram10uV != origVsram10uV) Formatters.formatMvValue(origVsram10uV) else null,
          onTapValue = onVsramTap,
          onDecrease = { onVsramDelta(-625L) },
          onIncrease = { onVsramDelta(625L) },
          decreaseDescription = "Decrease VSRAM by 6.25 mV",
          increaseDescription = "Increase VSRAM by 6.25 mV",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun TwoColumnMetricStepper(
  title: String,
  valueText: String,
  unitText: String,
  onTapValue: () -> Unit,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  decreaseDescription: String,
  increaseDescription: String,
  badgeText: String? = null,
  origText: String? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        if (badgeText != null) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = badgeText,
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = AppMonoFont,
                fontFeatureSettings = "tnum",
              ),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
      }

      Surface(
        onClick = onTapValue,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = valueText,
              style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = AppMonoFont,
                fontFeatureSettings = "tnum",
              ),
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(5.dp))
            Text(
              text = unitText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = FontWeight.Medium,
            )
          }
          if (origText != null) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SettingsBackupRestore,
                contentDescription = "Default value",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(11.dp),
              )
              Text(
                text = origText,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontFamily = AppMonoFont,
                  fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalIconButton(
          onClick = onDecrease,
          modifier = Modifier.size(40.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Remove,
            contentDescription = decreaseDescription,
            modifier = Modifier.size(20.dp),
          )
        }

        FilledTonalIconButton(
          onClick = onIncrease,
          modifier = Modifier.size(40.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = increaseDescription,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun ThreeColumnMetricStepper(
  title: String,
  valueText: String,
  unitText: String,
  onTapValue: () -> Unit,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  decreaseDescription: String,
  increaseDescription: String,
  badgeText: String? = null,
  badgeIsError: Boolean = false,
  origText: String? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.5.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
        if (badgeText != null) {
          Surface(
            color =
              if (badgeIsError) {
                MaterialTheme.colorScheme.errorContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
              },
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = badgeText,
              style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = AppMonoFont,
                fontFeatureSettings = "tnum",
              ),
              color =
                if (badgeIsError) {
                  MaterialTheme.colorScheme.onErrorContainer
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }

      Surface(
        onClick = onTapValue,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 2.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = valueText,
            style = MaterialTheme.typography.titleMedium.copy(
              fontFamily = AppMonoFont,
              fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
          )
          Text(
            text = unitText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (origText != null) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SettingsBackupRestore,
                contentDescription = "Default value",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(11.dp),
              )
              Text(
                text = origText,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontFamily = AppMonoFont,
                  fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalIconButton(
          onClick = onDecrease,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Remove,
            contentDescription = decreaseDescription,
            modifier = Modifier.size(18.dp),
          )
        }

        FilledTonalIconButton(
          onClick = onIncrease,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = increaseDescription,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun OppListSummaryBar(
  oppCount: Int,
  modifiedCount: Int,
) {
  Row(
    modifier = Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "$oppCount OPPs",
      style = MaterialTheme.typography.labelLarge.copy(
        fontFeatureSettings = "tnum",
      ),
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
    if (modifiedCount > 0) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = "$modifiedCount edited",
          style = MaterialTheme.typography.labelSmall.copy(
            fontFeatureSettings = "tnum",
          ),
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    } else {
      Text(
        text = "Tap any value to edit directly",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}
