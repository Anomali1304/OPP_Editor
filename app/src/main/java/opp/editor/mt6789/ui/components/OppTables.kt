package opp.editor.mt6789.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.runtime.getValue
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuOppTabContent(
  document: OppDocument.CpuMcupmDocument,
  selectedCpuCluster: CpuCluster,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int, Boolean) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
) {
  val activeTable =
    document.tables.firstOrNull { it.cluster == selectedCpuCluster } ?: document.tables.first()
  val selectedIndex =
    document.tables.indexOfFirst { it.cluster == selectedCpuCluster }.coerceAtLeast(0)
  var syncMode by remember(selectedCpuCluster) { mutableStateOf(false) }
  var quickEditTarget by remember { mutableStateOf<CpuQuickEditTarget?>(null) }
  val listStates = remember { CpuCluster.entries.associateWith { LazyListState() } }
  val activeListState = listStates.getValue(activeTable.cluster)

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
      val maxFreq = OppValidator.getMaxFreqMhz(activeTable.cluster)

      Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SingleSyncModeCard(
          title = "Sync OPPs",
          subtitle = if (syncMode) "Shift other OPPs proportionally" else "Edit a single OPP only",
          checked = syncMode,
          onToggle = { syncMode = it },
          icon = Icons.Rounded.Sync,
          testTag = "cpu_inline_sync_switch_${activeTable.cluster.name.lowercase()}",
        )

        OppListSummaryBar(
          oppCount = visibleRows.size,
          modifiedCount = activeTable.visibleModifiedCount,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

      LazyColumn(
        state = activeListState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) {
        items(
          items = visibleRows,
          key = { "${activeTable.cluster.name}_${it.index}" },
        ) { entry ->
          val origDecoded = remember(entry.originalWord0) { McupmCodec.decodeWord0(entry.originalWord0) }
          CpuOppCard(
            index = entry.index,
            freqMhz = entry.freqMhz,
            volt10uV = entry.volt,
            origFreqMhz = origDecoded.freqMhz,
            origVolt10uV = origDecoded.volt,
            isModified = entry.isModified,
            testTag = "cpu_row_${entry.index}",
            onRevert = { onRevertCpuEntry(activeTable.cluster, entry.index) },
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
              val newFreq =
                (entry.freqMhz + deltaMhz).coerceIn(OppValidator.MIN_CPU_FREQ_MHZ, maxFreq)
              onUpdateCpuEntry(
                activeTable.cluster,
                entry.index,
                newFreq,
                entry.volt,
                entry.posdiv,
                syncMode,
              )
            },
            onVoltDelta = { delta10uV ->
              val newVolt =
                (entry.volt + delta10uV).coerceIn(
                  OppValidator.MIN_CPU_VOLT_10UV,
                  OppValidator.MAX_CPU_VOLT_10UV,
                )
              onUpdateCpuEntry(
                activeTable.cluster,
                entry.index,
                entry.freqMhz,
                newVolt,
                entry.posdiv,
                syncMode,
              )
            },
          )
        }
      }
    }
  }

  quickEditTarget?.let { target ->
    val entry = activeTable.visibleEntries.firstOrNull { it.index == target.index }
    if (entry != null) {
      when (target.field) {
        CpuField.FREQ -> {
          QuickValueEditDialog(
            title = "Edit Frequency",
            subtitle = "${activeTable.cluster.shortTitle} OPP #${target.index.toString().padStart(2, '0')}",
            initialValue = target.initialValue,
            unit = "MHz",
            quickDeltas = listOf(-50.0 to "-50", 50.0 to "+50", -100.0 to "-100", 100.0 to "+100"),
            onConfirm = { typed ->
              val parsedMhz = typed.toIntOrNull()
              if (parsedMhz != null) {
                onUpdateCpuEntry(
                  activeTable.cluster,
                  target.index,
                  parsedMhz,
                  entry.volt,
                  entry.posdiv,
                  syncMode,
                )
              }
              quickEditTarget = null
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        CpuField.VOLT -> {
          QuickValueEditDialog(
            title = "Edit Voltage",
            subtitle = "${activeTable.cluster.shortTitle} OPP #${target.index.toString().padStart(2, '0')}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = "Voltage will be rounded to the nearest 6.25 mV step.",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            onConfirm = { typed ->
              val parsedMv = typed.toDoubleOrNull()
              if (parsedMv != null) {
                val volt10uV = (parsedMv * 100.0).roundToInt()
                onUpdateCpuEntry(
                  activeTable.cluster,
                  target.index,
                  entry.freqMhz,
                  volt10uV,
                  entry.posdiv,
                  syncMode,
                )
              }
              quickEditTarget = null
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
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long, Boolean, Boolean) -> String?,
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()
  var syncAll by remember { mutableStateOf(false) }
  var autoVsram by remember { mutableStateOf(true) }
  var quickEditTarget by remember { mutableStateOf<GpuQuickEditTarget?>(null) }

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
            onToggle = { syncAll = it },
            testTag = "gpu_sync_freq_switch",
            modifier = Modifier.weight(1f),
          )
          CompactSyncToggleCard(
            title = "Auto VSRAM",
            icon = Icons.Rounded.FlashOn,
            checked = autoVsram,
            onToggle = { autoVsram = it },
            testTag = "gpu_sync_vsram_switch",
            modifier = Modifier.weight(1f),
          )
        }

        OppListSummaryBar(
          oppCount = document.entries.size,
          modifiedCount = document.modifiedCount,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f).fillMaxWidth(),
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
          isModified = entry.isModified,
          hasWarning = showWarning,
          testTag = "gpu_row_${entry.index}",
          onRevert = { onRevertGpuEntry(entry.index) },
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
            val newFreqKhz =
              (entry.freqKhz + deltaKhz).coerceIn(
                OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ,
                OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ,
              )
            onUpdateGpuEntry(
              entry.index,
              newFreqKhz,
              entry.volt,
              entry.vsram,
              entry.posdiv,
              entry.vaging,
              syncAll,
              autoVsram,
            )
          },
          onVoltDelta = { delta10uV ->
            val newVolt =
              (entry.volt + delta10uV).coerceIn(
                OppValidator.GPU_CUSTOM_MIN_VOLT_10UV,
                OppValidator.GPU_CUSTOM_MAX_VOLT_10UV,
              )
            val newVsram =
              if (autoVsram) {
                maxOf(entry.vsram + delta10uV, maxOf(newVolt, 75_000L))
                  .coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
              } else {
                entry.vsram
              }
            onUpdateGpuEntry(
              entry.index,
              entry.freqKhz,
              newVolt,
              newVsram,
              entry.posdiv,
              entry.vaging,
              syncAll,
              autoVsram,
            )
          },
          onVsramDelta = { delta10uV ->
            val newVsram =
              (entry.vsram + delta10uV).coerceIn(
                OppValidator.GPU_CUSTOM_MIN_VOLT_10UV,
                OppValidator.GPU_CUSTOM_MAX_VOLT_10UV,
              )
            onUpdateGpuEntry(
              entry.index,
              entry.freqKhz,
              entry.volt,
              newVsram,
              entry.posdiv,
              entry.vaging,
              syncAll,
              false,
            )
          },
        )
      }
    }
    }
  }

  quickEditTarget?.let { target ->
    val entry = document.entries.getOrNull(target.index)
    if (entry != null) {
      when (target.field) {
        GpuField.FREQ -> {
          QuickValueEditDialog(
            title = "Edit GPU Frequency",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')}",
            initialValue = target.initialValue,
            unit = "MHz",
            quickDeltas = listOf(-50.0 to "-50", 50.0 to "+50", -100.0 to "-100", 100.0 to "+100"),
            onConfirm = { typed ->
              val parsedMhz = typed.toDoubleOrNull()
              if (parsedMhz != null) {
                val newKhz = (parsedMhz * 1000.0).roundToLong()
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
              }
              quickEditTarget = null
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        GpuField.VOLT -> {
          QuickValueEditDialog(
            title = "Edit GPU Voltage",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = if (autoVsram) "Rounds to 6.25 mV. Auto VSRAM is active (VSRAM will follow)." else "Rounds to 6.25 mV steps.",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            onConfirm = { typed ->
              val parsedMv = typed.toDoubleOrNull()
              if (parsedMv != null) {
                val newVolt = (parsedMv * 100.0).roundToLong()
                val voltDelta = newVolt - entry.volt
                val newVsram =
                  if (autoVsram) {
                    maxOf(entry.vsram + voltDelta, maxOf(newVolt, 75_000L))
                      .coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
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
              }
              quickEditTarget = null
            },
            onDismiss = { quickEditTarget = null },
          )
        }
        GpuField.VSRAM -> {
          QuickValueEditDialog(
            title = "Edit VSRAM",
            subtitle = "GPU OPP #${target.index.toString().padStart(2, '0')}",
            initialValue = target.initialValue,
            unit = "mV",
            isDecimal = true,
            stepNote = "Rounds to 6.25 mV. Driver rule requires VSRAM ≥ Volt (min 750 mV).",
            quickDeltas = listOf(-12.5 to "-12.5", 12.5 to "+12.5", -25.0 to "-25", 25.0 to "+25"),
            onConfirm = { typed ->
              val parsedMv = typed.toDoubleOrNull()
              if (parsedMv != null) {
                val newVsram = (parsedMv * 100.0).roundToLong()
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
              }
              quickEditTarget = null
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        TwoColumnMetricStepper(
          title = "FREQUENCY",
          valueText = "$freqMhz",
          unitText = "MHz",
          origText = if (freqMhz != origFreqMhz) "$origFreqMhz MHz" else null,
          onTapValue = onFreqTap,
          onDecrease = { onFreqDelta(-25) },
          onIncrease = { onFreqDelta(25) },
          decreaseDescription = "Decrease frequency by 25 MHz",
          increaseDescription = "Increase frequency by 25 MHz",
          modifier = Modifier.weight(1f),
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
          modifier = Modifier.weight(1f),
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
        ThreeColumnMetricStepper(
          title = "FREQ",
          valueText = Formatters.formatMhzValueFromKhz(freqKhz),
          unitText = "MHz",
          origText = if (freqKhz != origFreqKhz) Formatters.formatMhzValueFromKhz(origFreqKhz) else null,
          onTapValue = onFreqTap,
          onDecrease = { onFreqDelta(-25000L) },
          onIncrease = { onFreqDelta(25000L) },
          decreaseDescription = "Decrease frequency by 25 MHz",
          increaseDescription = "Increase frequency by 25 MHz",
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
