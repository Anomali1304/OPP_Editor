package opp.editor.mt6789.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.graphicsLayer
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
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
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
    Column(modifier = Modifier.widthIn(max = 700.dp).fillMaxSize()) {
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
          val countSuffix = if (table.modifiedCount > 0) " (${table.modifiedCount})" else ""
          Tab(
            selected = clusterPagerState.currentPage == idx,
            onClick = {
              onSelectCpuCluster(table.cluster)
              scope.launch {
                clusterPagerState.animateScrollToPage(
                  page = idx,
                  animationSpec =
                    spring(
                      dampingRatio = Spring.DampingRatioNoBouncy,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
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
        val pageOffset =
          ((clusterPagerState.currentPage - page) + clusterPagerState.currentPageOffsetFraction)
        val absOffset = abs(pageOffset).coerceIn(0f, 1f)
        val tabListState = rememberLazyListState()
        LazyColumn(
          state = tabListState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer {
                val scale = 1f - (absOffset * 0.035f)
                scaleX = scale
                scaleY = scale
                alpha = 1f - (absOffset * 0.3f)
              },
        ) {
          item(key = "cpu_summary_${currentTable.cluster.name}") {
            OppListSummaryBar(
              levelCount = currentTable.entries.size,
              modifiedCount = currentTable.modifiedCount,
            )
          }

          items(
            items = currentTable.entries,
            key = { "${currentTable.cluster.name}_${it.index}" },
          ) { entry ->
            OppLevelCard(
              index = entry.index,
              freqLabel = "${entry.freqMhz} MHz",
              voltLabel = Formatters.formatMv(entry.volt),
              subtitle = if (entry.isDup) "Mirrors #${currentTable.entries.size - 2}" else null,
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

  val activeEntry = editingEntryIndex?.let { activeTable.entries.getOrNull(it) }
  if (activeEntry != null) {
    CpuEditSheet(
      table = activeTable,
      entry = activeEntry,
      onDismiss = { onEditingEntryChange(null) },
      onEditPreviousRow = {
        onEditingEntryChange((activeTable.entries.size - 2).coerceAtLeast(0))
      },
      onSave = { freq, volt, posdiv ->
        onUpdateCpuEntry(activeTable.cluster, activeEntry.index, freq, volt, posdiv)
      },
      onRevertRow = {
        onRevertCpuEntry(activeTable.cluster, activeEntry.index)
      },
    )
  }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun GpuOppTabContent(
  document: OppDocument.GpuFreqDocument,
  autoVsram: Boolean,
  enterVoltAsEffective: Boolean,
  onAutoVsramChange: (Boolean) -> Unit,
  onEnterVoltAsEffectiveChange: (Boolean) -> Unit,
  editingEntryIndex: Int?,
  onEditingEntryChange: (Int?) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long) -> String?,
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.widthIn(max = 700.dp).fillMaxSize(),
    ) {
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
        val hasWarning = remember(entry) { OppValidator.collectGpuEntryWarnings(entry).isNotEmpty() }
        OppLevelCard(
          index = entry.index,
          freqLabel = Formatters.formatKhzToMhz(entry.freqKhz),
          voltLabel = Formatters.formatMv(entry.volt),
          subtitle = null,
          isModified = entry.isModified,
          hasWarning = hasWarning,
          testTag = "gpu_row_${entry.index}",
          onClick = { onEditingEntryChange(entry.index) },
        )
      }
    }
  }

  val activeGpuEntry = editingEntryIndex?.let { document.entries.getOrNull(it) }
  if (activeGpuEntry != null) {
    GpuEditSheet(
      entries = document.entries,
      entry = activeGpuEntry,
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
          text = "$modifiedCount modified",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    } else {
      Text(
        text = "Tap any level to edit",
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
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "oppCardBg",
    )

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val rowScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.985f else 1f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "oppCardScale",
    )

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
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
        .graphicsLayer {
          scaleX = rowScale
          scaleY = rowScale
        }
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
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
