package opp.editor.mt6789.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuOppTabContent(
  document: OppDocument.CpuMcupmDocument,
  selectedCpuCluster: CpuCluster,
  editingEntryIndex: Int?,
  onEditingEntryChange: (Int?) -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int, Boolean) -> String?,
  onApplyBulkCpuVoltOffset: (CpuCluster, Int) -> Unit,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
) {
  val selectedIndex =
    document.tables.indexOfFirst { it.cluster == selectedCpuCluster }.coerceAtLeast(0)
  val activeTable = document.tables[selectedIndex]
  val clusterPagerState = rememberPagerState(
    initialPage = selectedIndex,
    pageCount = { document.tables.size },
  )
  val scope = rememberCoroutineScope()
  var syncMode by remember(selectedCpuCluster) { mutableStateOf(false) }

  LaunchedEffect(selectedIndex) {
    if (clusterPagerState.targetPage != selectedIndex) {
      clusterPagerState.animateScrollToPage(
        page = selectedIndex,
        animationSpec = tween(durationMillis = 180),
      )
    }
  }

  LaunchedEffect(clusterPagerState) {
    snapshotFlow { clusterPagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val settledCluster = document.tables.getOrNull(page)?.cluster ?: return@collect
        if (settledCluster != selectedCpuCluster) {
          onSelectCpuCluster(settledCluster)
        }
      }
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
      PrimaryTabRow(
        selectedTabIndex = clusterPagerState.currentPage,
        indicator = {
          TabRowDefaults.PrimaryIndicator(
            modifier =
              Modifier.tabIndicatorLayout { measurable, constraints, tabPositions ->
                val maxIdx = tabPositions.lastIndex.coerceAtLeast(0)
                val curIdx = clusterPagerState.currentPage.coerceIn(0, maxIdx)
                val offset = clusterPagerState.currentPageOffsetFraction
                val nextIdx = (curIdx + if (offset >= 0f) 1 else -1).coerceIn(0, maxIdx)
                val curPos = tabPositions[curIdx]
                val nextPos = tabPositions[nextIdx]
                val fraction = abs(offset).coerceIn(0f, 1f)
                val indicatorWidth = lerp(curPos.contentWidth, nextPos.contentWidth, fraction).roundToPx()
                val curCenter = curPos.left + curPos.width / 2
                val nextCenter = nextPos.left + nextPos.width / 2
                val indicatorLeft = (lerp(curCenter, nextCenter, fraction) - indicatorWidth.toDp() / 2).roundToPx()
                val placeable =
                  measurable.measure(
                    constraints.copy(minWidth = indicatorWidth, maxWidth = indicatorWidth),
                  )
                layout(constraints.maxWidth, placeable.height) {
                  placeable.place(indicatorLeft, constraints.maxHeight - placeable.height)
                }
              },
          )
        },
      ) {
        document.tables.forEachIndexed { idx, table ->
          val modCount = table.visibleModifiedCount
          val countSuffix = if (modCount > 0) " ($modCount)" else ""
          Tab(
            selected = clusterPagerState.currentPage == idx,
            onClick = {
              onSelectCpuCluster(table.cluster)
              scope.launch {
                clusterPagerState.animateScrollToPage(
                  page = idx,
                  animationSpec = tween(durationMillis = 180),
                )
              }
            },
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

      HorizontalPager(
        state = clusterPagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
      ) { page ->
        val currentTable = document.tables[page]
        val visibleRows = currentTable.visibleEntries
        val tabListState = rememberLazyListState()

        val chartPoints = visibleRows.map { Pair(it.freqMhz.toFloat(), it.volt.toFloat() / 100f) }
        val origPoints = visibleRows.map {
          val orig = McupmCodec.decodeWord0(it.originalWord0)
          Pair(orig.freqMhz.toFloat(), orig.volt.toFloat() / 100f)
        }

        LazyColumn(
          state = tabListState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item(key = "cpu_chart_${currentTable.cluster.name}") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              OppLineChart(
                points = chartPoints,
                originalPoints = origPoints,
              )
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Sync Mode",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Medium,
                    )
                    Text(
                      text = if (syncMode) "Sync on: Shift other OPPs together" else "Sync off: Modify this level only",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = syncMode,
                    onCheckedChange = { syncMode = it },
                  )
                }
              }
            }
          }

          item(key = "cpu_summary_${currentTable.cluster.name}") {
            OppListSummaryBar(
              levelCount = visibleRows.size,
              modifiedCount = currentTable.visibleModifiedCount,
            )
          }

          items(
            items = visibleRows,
            key = { "${currentTable.cluster.name}_${it.index}" },
          ) { entry ->
            OppInlineLevelCard(
              index = entry.index,
              freqMhz = entry.freqMhz,
              volt10uV = entry.volt,
              isModified = entry.isModified,
              testTag = "cpu_row_${entry.index}",
              onClick = { onEditingEntryChange(entry.index) },
              onFreqDelta = { deltaMhz ->
                val newFreq = (entry.freqMhz + deltaMhz).coerceIn(1, McupmCodec.MAX_FREQ_MHZ)
                onUpdateCpuEntry(currentTable.cluster, entry.index, newFreq, entry.volt, entry.posdiv, syncMode)
              },
              onVoltDelta = { delta10uV ->
                val newVolt = (entry.volt + delta10uV).coerceIn(45_000, McupmCodec.MAX_VOLT_10UV)
                onUpdateCpuEntry(currentTable.cluster, entry.index, entry.freqMhz, newVolt, entry.posdiv, syncMode)
              },
            )
          }
        }
      }
    }
  }

  val visibleEntries = activeTable.visibleEntries
  val activeEntry = editingEntryIndex?.let { idx -> visibleEntries.firstOrNull { it.index == idx } }
  if (activeEntry != null) {
    val maxEditableIndex = visibleEntries.lastIndex.coerceAtLeast(0)
    CpuEditSheet(
      table = activeTable,
      entry = activeEntry,
      canGoPrev = activeEntry.index > 0,
      canGoNext = activeEntry.index < maxEditableIndex,
      onNavigateIndex = { targetIdx ->
        onEditingEntryChange(targetIdx.coerceIn(0, maxEditableIndex))
      },
      onDismiss = { onEditingEntryChange(null) },
      onSave = { freq, volt, posdiv, sync ->
        onUpdateCpuEntry(activeTable.cluster, activeEntry.index, freq, volt, posdiv, sync)
      },
      onRevertRow = {
        onRevertCpuEntry(activeTable.cluster, activeEntry.index)
      },
    )
  }
}

@Composable
fun GpuOppTabContent(
  document: OppDocument.GpuFreqDocument,
  editingEntryIndex: Int?,
  onEditingEntryChange: (Int?) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long, Boolean) -> String?,
  onApplyBulkGpuVoltOffset: (Int) -> Unit,
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()
  var syncMode by remember { mutableStateOf(false) }

  val chartPoints = document.entries.map { Pair(it.freqKhz.toFloat() / 1000f, it.volt.toFloat() / 100f) }
  val origPoints = document.entries.map { Pair(it.origFreqKhz.toFloat() / 1000f, it.origVolt.toFloat() / 100f) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
    ) {
      item(key = "gpu_chart") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OppLineChart(
            points = chartPoints,
            originalPoints = origPoints,
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Sync Mode",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = if (syncMode) "Sync on: Shift other OPPs together" else "Sync off: Modify this level only",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = syncMode,
                onCheckedChange = { syncMode = it },
              )
            }
          }
        }
      }

      item(key = "gpu_summary") {
        OppListSummaryBar(
          levelCount = document.entries.size,
          modifiedCount = document.modifiedCount,
        )
      }

      items(
        items = document.entries,
        key = { "gpu_${it.index}" },
      ) { entry ->
        val warnings = remember(entry) { OppValidator.collectGpuEntryWarnings(entry) }
        val showWarning =
          warnings.isNotEmpty() && (entry.isModified || entry.vsram < entry.volt)
        OppInlineGpuLevelCard(
          index = entry.index,
          freqKhz = entry.freqKhz,
          volt10uV = entry.volt,
          vsram10uV = entry.vsram,
          isModified = entry.isModified,
          hasWarning = showWarning,
          testTag = "gpu_row_${entry.index}",
          onClick = { onEditingEntryChange(entry.index) },
          onFreqDelta = { deltaKhz ->
            val newFreqKhz = (entry.freqKhz + deltaKhz).coerceIn(1000L, 2000_000L)
            onUpdateGpuEntry(entry.index, newFreqKhz, entry.volt, entry.vsram, entry.posdiv, entry.vaging, syncMode)
          },
          onVoltDelta = { delta10uV ->
            val newVolt = (entry.volt + delta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
            onUpdateGpuEntry(entry.index, entry.freqKhz, newVolt, entry.vsram, entry.posdiv, entry.vaging, syncMode)
          },
          onVsramDelta = { delta10uV ->
            val newVsram = (entry.vsram + delta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
            onUpdateGpuEntry(entry.index, entry.freqKhz, entry.volt, newVsram, entry.posdiv, entry.vaging, syncMode)
          },
        )
      }
    }
  }

  val activeGpuEntry = editingEntryIndex?.let { document.entries.getOrNull(it) }
  if (activeGpuEntry != null) {
    val maxIdx = document.entries.lastIndex.coerceAtLeast(0)
    GpuEditSheet(
      entries = document.entries,
      entry = activeGpuEntry,
      canGoPrev = activeGpuEntry.index > 0,
      canGoNext = activeGpuEntry.index < maxIdx,
      onNavigateIndex = { targetIdx ->
        onEditingEntryChange(targetIdx.coerceIn(0, maxIdx))
      },
      onDismiss = { onEditingEntryChange(null) },
      onSave = { freqKhz, volt, vsram, posdiv, vaging, sync ->
        onUpdateGpuEntry(
          activeGpuEntry.index,
          freqKhz,
          volt,
          vsram,
          posdiv,
          vaging,
          sync,
        )
      },
      onRevertRow = {
        onRevertGpuEntry(activeGpuEntry.index)
      },
    )
  }
}

@Composable
private fun OppInlineLevelCard(
  index: Int,
  freqMhz: Int,
  volt10uV: Int,
  isModified: Boolean,
  testTag: String,
  onClick: () -> Unit,
  onFreqDelta: (Int) -> Unit,
  onVoltDelta: (Int) -> Unit,
) {
  Surface(
    onClick = onClick,
    color = if (isModified) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(16.dp),
    border = if (isModified) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)) else null,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = if (isModified) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = "Level #${index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isModified) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (isModified) {
          Text("Edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Frequency Stepper (MediaTek 25 MHz step)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FilledTonalButton(
              onClick = { onFreqDelta(-25) },
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(32.dp),
            ) { Text("-", fontWeight = FontWeight.Bold) }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("$freqMhz", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("MHz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            FilledTonalButton(
              onClick = { onFreqDelta(25) },
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(32.dp),
            ) { Text("+", fontWeight = FontWeight.Bold) }
          }
        }

        // Voltage Stepper (MediaTek PMIC 6.25 mV = 625 10uV step)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FilledTonalButton(
              onClick = { onVoltDelta(-625) },
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(32.dp),
            ) { Text("-", fontWeight = FontWeight.Bold) }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(Formatters.formatMvValue(volt10uV), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("mV", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            FilledTonalButton(
              onClick = { onVoltDelta(625) },
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(32.dp),
            ) { Text("+", fontWeight = FontWeight.Bold) }
          }
        }
      }
    }
  }
}

@Composable
private fun OppInlineGpuLevelCard(
  index: Int,
  freqKhz: Long,
  volt10uV: Long,
  vsram10uV: Long,
  isModified: Boolean,
  hasWarning: Boolean,
  testTag: String,
  onClick: () -> Unit,
  onFreqDelta: (Long) -> Unit,
  onVoltDelta: (Long) -> Unit,
  onVsramDelta: (Long) -> Unit,
) {
  Surface(
    onClick = onClick,
    color = if (isModified) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(16.dp),
    border = if (isModified) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)) else null,
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            color = if (isModified) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "Level #${index.toString().padStart(2, '0')}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (isModified) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          if (hasWarning) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
          }
        }
        if (isModified) {
          Text("Edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Frequency (MediaTek 25 MHz = 25000 kHz step)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FilledTonalButton(onClick = { onFreqDelta(-25000L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("-", fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(Formatters.formatMhzValueFromKhz(freqKhz), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("MHz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { onFreqDelta(25000L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("+", fontWeight = FontWeight.Bold) }
          }
        }

        // Voltage (MediaTek PMIC 6.25 mV = 625 10uV step)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FilledTonalButton(onClick = { onVoltDelta(-625L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("-", fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(Formatters.formatMvValue(volt10uV), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("Volt", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { onVoltDelta(625L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("+", fontWeight = FontWeight.Bold) }
          }
        }

        // VSRAM (MediaTek PMIC 6.25 mV = 625 10uV step)
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            FilledTonalButton(onClick = { onVsramDelta(-625L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("-", fontWeight = FontWeight.Bold) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(Formatters.formatMvValue(vsram10uV), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
              Text("VSRAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { onVsramDelta(625L) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(28.dp)) { Text("+", fontWeight = FontWeight.Bold) }
          }
        }
      }
    }
  }
}

@Composable
private fun OppListSummaryBar(
  levelCount: Int,
  modifiedCount: Int,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "$levelCount levels",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (modifiedCount > 0) {
      Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = "$modifiedCount edited",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    } else {
      Text(
        text = "Tap a level for details",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
