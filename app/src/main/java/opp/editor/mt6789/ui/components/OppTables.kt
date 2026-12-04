package opp.editor.mt6789.ui.components

import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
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
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.ui.theme.AppMonoFont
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
        val maxFreq = OppValidator.getMaxFreqMhz(currentTable.cluster)

        LazyColumn(
          state = tabListState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 152.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item(key = "cpu_sync_${currentTable.cluster.name}") {
            SyncModeCard(
              syncMode = syncMode,
              onToggle = { syncMode = it },
              testTag = "cpu_inline_sync_switch_${currentTable.cluster.name.lowercase()}",
            )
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
                val newFreq = (entry.freqMhz + deltaMhz).coerceIn(OppValidator.MIN_CPU_FREQ_MHZ, maxFreq)
                onUpdateCpuEntry(currentTable.cluster, entry.index, newFreq, entry.volt, entry.posdiv, syncMode)
              },
              onVoltDelta = { delta10uV ->
                val newVolt = (entry.volt + delta10uV).coerceIn(OppValidator.MIN_CPU_VOLT_10UV, OppValidator.MAX_CPU_VOLT_10UV)
                onUpdateCpuEntry(currentTable.cluster, entry.index, entry.freqMhz, newVolt, entry.posdiv, syncMode)
              },
            )
          }

          val dupEntry = currentTable.entries.lastOrNull()?.takeIf { it.isDup }
          if (dupEntry != null) {
            item(key = "cpu_dup_${currentTable.cluster.name}") {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("cpu_dup_row_${currentTable.cluster.name.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Level #${dupEntry.index.toString().padStart(2, '0')} (dup)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = "${dupEntry.freqMhz} MHz · ${Formatters.formatMv(dupEntry.volt)} · Mirrors #${dupEntry.index - 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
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
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()
  var syncMode by remember { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 152.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
    ) {
      item(key = "gpu_sync") {
        SyncModeCard(
          syncMode = syncMode,
          onToggle = { syncMode = it },
          testTag = "gpu_inline_sync_switch",
        )
      }

      item(key = "gpu_summary") {
        OppListSummaryBar(
          levelCount = document.entries.size,
          modifiedCount = document.modifiedCount,
        )
      }

      itemsIndexed(
        items = document.entries,
        key = { _, item -> "gpu_${item.index}" },
      ) { idx, entry ->
        val nextRowVolt = document.entries.getOrNull(idx + 1)?.volt
        val warnings =
          remember(entry, nextRowVolt) {
            OppValidator.collectGpuEntryWarnings(entry, nextRowVolt)
          }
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
            val newFreqKhz = (entry.freqKhz + deltaKhz).coerceIn(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ, OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)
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

      if (document.relatedTables.isNotEmpty()) {
        item(key = "gpu_related_tables") {
          RelatedDriverTablesCard(relatedTables = document.relatedTables)
        }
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
private fun SyncModeCard(
  syncMode: Boolean,
  onToggle: (Boolean) -> Unit,
  testTag: String,
) {
  Surface(
    onClick = { onToggle(!syncMode) },
    color =
      if (syncMode) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    shape = RoundedCornerShape(20.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Sync,
        contentDescription = null,
        tint =
          if (syncMode) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Sync Levels",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color =
            if (syncMode) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
        )
        Text(
          text = if (syncMode) "Shift other levels proportionally" else "Edit this level only",
          style = MaterialTheme.typography.bodySmall,
          color =
            if (syncMode) {
              MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
      }
      Switch(
        checked = syncMode,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag(testTag),
      )
    }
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
  val stepperContainerColor =
    if (isModified) {
      MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    } else {
      MaterialTheme.colorScheme.surfaceContainer
    }

  Surface(
    onClick = onClick,
    color =
      if (isModified) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    shape = RoundedCornerShape(20.dp),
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
          color =
            if (isModified) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.surfaceContainerHighest
            },
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = "Level #${index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (isModified) {
                MaterialTheme.colorScheme.onPrimary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (isModified) {
          Text(
            text = "Edited",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        InlineMetricStepper(
          valueText = "$freqMhz",
          unitText = "MHz",
          containerColor = stepperContainerColor,
          decreaseDescription = "Decrease frequency",
          increaseDescription = "Increase frequency",
          onDecrease = { onFreqDelta(-25) },
          onIncrease = { onFreqDelta(25) },
          modifier = Modifier.weight(1f),
        )

        InlineMetricStepper(
          valueText = Formatters.formatMvValue(volt10uV),
          unitText = "mV",
          containerColor = stepperContainerColor,
          decreaseDescription = "Decrease voltage",
          increaseDescription = "Increase voltage",
          onDecrease = { onVoltDelta(-625) },
          onIncrease = { onVoltDelta(625) },
          modifier = Modifier.weight(1f),
        )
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
  val stepperContainerColor =
    if (isModified) {
      MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    } else {
      MaterialTheme.colorScheme.surfaceContainer
    }

  Surface(
    onClick = onClick,
    color =
      if (isModified) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    shape = RoundedCornerShape(20.dp),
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
              text = "Level #${index.toString().padStart(2, '0')}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color =
                if (isModified) {
                  MaterialTheme.colorScheme.onPrimary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          if (hasWarning) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = "Safety warning",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(16.dp),
            )
          }
        }
        if (isModified) {
          Text(
            text = "Edited",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        InlineMetricStepper(
          valueText = Formatters.formatMhzValueFromKhz(freqKhz),
          unitText = "MHz",
          containerColor = stepperContainerColor,
          decreaseDescription = "Decrease GPU frequency",
          increaseDescription = "Increase GPU frequency",
          onDecrease = { onFreqDelta(-25000L) },
          onIncrease = { onFreqDelta(25000L) },
          modifier = Modifier.weight(1f),
        )

        InlineMetricStepper(
          valueText = Formatters.formatMvValue(volt10uV),
          unitText = "mV",
          containerColor = stepperContainerColor,
          decreaseDescription = "Decrease GPU voltage",
          increaseDescription = "Increase GPU voltage",
          onDecrease = { onVoltDelta(-625L) },
          onIncrease = { onVoltDelta(625L) },
          modifier = Modifier.weight(1f),
        )
      }

      Surface(
        color = stepperContainerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val margin10uV = vsram10uV - volt10uV
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "VSRAM",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
              color =
                if (margin10uV < 0L) {
                  MaterialTheme.colorScheme.errorContainer
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHighest
                },
              shape = RoundedCornerShape(8.dp),
            ) {
              val marginText = Formatters.formatSignedDeltaMv(vsram10uV, volt10uV)
              Text(
                text = if (margin10uV == 0L) "+0 mV" else marginText,
                style = MaterialTheme.typography.labelSmall,
                color =
                  if (margin10uV < 0L) {
                    MaterialTheme.colorScheme.onErrorContainer
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilledTonalIconButton(
              onClick = { onVsramDelta(-625L) },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "Decrease VSRAM",
                modifier = Modifier.size(18.dp),
              )
            }

            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.widthIn(min = 56.dp),
            ) {
              Text(
                text = Formatters.formatMvValue(vsram10uV),
                style = MaterialTheme.typography.titleSmall.copy(
                  fontFamily = AppMonoFont,
                  fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
              )
              Text(
                text = "mV",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            FilledTonalIconButton(
              onClick = { onVsramDelta(625L) },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Increase VSRAM",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun InlineMetricStepper(
  valueText: String,
  unitText: String,
  containerColor: androidx.compose.ui.graphics.Color,
  decreaseDescription: String,
  increaseDescription: String,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(14.dp),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      FilledTonalIconButton(
        onClick = onDecrease,
        modifier = Modifier.size(40.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Remove,
          contentDescription = decreaseDescription,
          modifier = Modifier.size(18.dp),
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
      ) {
        Text(
          text = valueText,
          style = MaterialTheme.typography.titleSmall.copy(
            fontFamily = AppMonoFont,
            fontFeatureSettings = "tnum",
          ),
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
        )
        Text(
          text = unitText,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      FilledTonalIconButton(
        onClick = onIncrease,
        modifier = Modifier.size(40.dp),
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
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = "$modifiedCount edited",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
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

@Composable
private fun RelatedDriverTablesCard(
  relatedTables: List<opp.editor.mt6789.model.RelatedSymbolInfo>,
) {
  var expanded by remember { mutableStateOf(false) }

  Surface(
    onClick = { expanded = !expanded },
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(20.dp),
    modifier = Modifier.fillMaxWidth().testTag("gpu_related_tables_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Related Driver Tables (${relatedTables.count { it.found }}/${relatedTables.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Read-only symbols that may override OPP values at init",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
          contentDescription = if (expanded) "Collapse related tables" else "Expand related tables",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (expanded) {
        relatedTables.forEach { sym ->
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = sym.name,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = AppMonoFont),
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = sym.sectionName,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text =
                  if (sym.found) {
                    "${sym.fileOffset?.let { Formatters.formatHexOffset(it) } ?: "NOBITS"} · ${sym.sizeBytes} B"
                  } else {
                    "Not found"
                  },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
