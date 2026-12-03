package opp.editor.mt6789.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int) -> String?,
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
        LazyColumn(
          state = tabListState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item(key = "cpu_summary_${currentTable.cluster.name}") {
            OppListSummaryBar(
              levelCount = visibleRows.size,
              modifiedCount = currentTable.visibleModifiedCount,
              extraNote = "mirror row synced",
            )
          }

          item(key = "cpu_bulk_offset_${currentTable.cluster.name}") {
            QuickVoltageOffsetBar(
              title = "All ${currentTable.cluster.shortTitle} Voltages",
              onOffsetMv = { deltaMv -> onApplyBulkCpuVoltOffset(currentTable.cluster, deltaMv) },
            )
          }

          items(
            items = visibleRows,
            key = { "${currentTable.cluster.name}_${it.index}" },
          ) { entry ->
            val orig = remember(entry.originalWord0) { McupmCodec.decodeWord0(entry.originalWord0) }
            val subtitle =
              if (entry.isModified) {
                buildString {
                  if (entry.freqMhz != orig.freqMhz) {
                    append("Freq was ${orig.freqMhz} MHz")
                  }
                  if (entry.volt != orig.volt) {
                    if (isNotEmpty()) append(" · ")
                    append("Volt ${Formatters.formatSignedDeltaMv(entry.volt.toLong(), orig.volt.toLong())}")
                  }
                }.ifEmpty { null }
              } else {
                null
              }
            OppLevelCard(
              index = entry.index,
              freqLabel = "${entry.freqMhz} MHz",
              voltLabel = Formatters.formatMv(entry.volt),
              subtitle = subtitle,
              isModified = entry.isModified,
              hasWarning = false,
              testTag = "cpu_row_${entry.index}",
              onClick = { onEditingEntryChange(entry.index) },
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
      onSave = { freq, volt, posdiv ->
        onUpdateCpuEntry(activeTable.cluster, activeEntry.index, freq, volt, posdiv)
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
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long) -> String?,
  onApplyBulkGpuVoltOffset: (Int) -> Unit,
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
    ) {
      item(key = "gpu_summary") {
        OppListSummaryBar(
          levelCount = document.entries.size,
          modifiedCount = document.modifiedCount,
        )
      }

      item(key = "gpu_bulk_offset") {
        QuickVoltageOffsetBar(
          title = "All GPU Voltages",
          onOffsetMv = onApplyBulkGpuVoltOffset,
        )
      }

      items(
        items = document.entries,
        key = { "gpu_${it.index}" },
      ) { entry ->
        val warnings = remember(entry) { OppValidator.collectGpuEntryWarnings(entry) }
        val showWarning =
          warnings.isNotEmpty() && (entry.isModified || entry.vsram < entry.volt)
        val subtitle = buildString {
          append("VSRAM ${Formatters.formatMv(entry.vsram)}")
          if (entry.isModified && entry.volt != entry.origVolt) {
            append(" · ${Formatters.formatSignedDeltaMv(entry.volt, entry.origVolt)}")
          }
          if (showWarning) {
            append(" · ${warnings.first()}")
          }
        }
        OppLevelCard(
          index = entry.index,
          freqLabel = Formatters.formatKhzToMhz(entry.freqKhz),
          voltLabel = Formatters.formatMv(entry.volt),
          subtitle = subtitle,
          isModified = entry.isModified,
          hasWarning = showWarning,
          testTag = "gpu_row_${entry.index}",
          onClick = { onEditingEntryChange(entry.index) },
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
      onSave = { freqKhz, volt, vsram, posdiv, vaging ->
        onUpdateGpuEntry(
          activeGpuEntry.index,
          freqKhz,
          volt,
          vsram,
          posdiv,
          vaging,
        )
      },
      onRevertRow = {
        onRevertGpuEntry(activeGpuEntry.index)
      },
    )
  }
}

@Composable
private fun QuickVoltageOffsetBar(
  title: String,
  onOffsetMv: (Int) -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Bulk step (mV)",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(-25, -10, 10, 25).forEach { deltaMv ->
          val label = if (deltaMv > 0) "+$deltaMv" else "$deltaMv"
          FilledTonalButton(
            onClick = { onOffsetMv(deltaMv) },
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .testTag("bulk_offset_${deltaMv}"),
          ) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
  extraNote: String? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val leftText =
      if (extraNote != null) "$levelCount levels · $extraNote" else "$levelCount levels"
    Text(
      text = leftText,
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
        text = "Tap a level to edit",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun OppLevelCard(
  index: Int,
  freqLabel: String,
  voltLabel: String,
  subtitle: String?,
  isModified: Boolean,
  hasWarning: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val containerColor by
    animateColorAsState(
      targetValue =
        if (isModified) {
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        } else {
          MaterialTheme.colorScheme.surfaceContainerLow
        },
      animationSpec = tween(durationMillis = 150),
      label = "oppCardBg",
    )

  Surface(
    onClick = onClick,
    color = containerColor,
    shape = RoundedCornerShape(16.dp),
    border =
      if (isModified) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
      } else {
        null
      },
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        color =
          if (isModified) {
            MaterialTheme.colorScheme.tertiary
          } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
          },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.widthIn(min = 42.dp),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
          Text(
            text = "#${index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color =
              if (isModified) {
                MaterialTheme.colorScheme.onTertiary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = freqLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
          if (isModified) {
            Surface(
              color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = "Edited",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          if (hasWarning) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = "Value outside recommended range",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(16.dp),
            )
          }
        }
        if (subtitle != null) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (hasWarning) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.size(4.dp))

      Text(
        text = voltLabel,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
      )
    }
  }
}
