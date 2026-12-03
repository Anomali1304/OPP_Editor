package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.RelatedSymbolInfo
import opp.editor.mt6789.ui.theme.MonoTextStyle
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
          contentPadding = PaddingValues(bottom = 112.dp),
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
          item(key = "cpu_header_${currentTable.cluster.name}") {
            TableMetaHeader(
              left =
                "${Formatters.formatHexOffset(currentTable.cluster.entry0Offset)} · ${currentTable.entries.size} entries",
              right = if (document.stockAnchorsMatched) "Stock" else "Modded",
            )
            TableColumnHeader(indexWidth = 74)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
          }

          items(
            items = currentTable.entries,
            key = { "${currentTable.cluster.name}_${it.index}" },
          ) { entry ->
            CpuTableRow(
              entry = entry,
              isBus = currentTable.cluster.isBus,
              onClick = { onEditingEntryChange(entry.index) },
            )
            HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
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
  val hScrollState = rememberScrollState()

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(bottom = 112.dp),
      modifier = Modifier.widthIn(max = 980.dp).fillMaxSize(),
    ) {
      item(key = "gpu_related_tables") {
        GpuRelatedTablesBanner(relatedTables = document.relatedTables)
      }

      item(key = "gpu_header") {
        TableMetaHeader(
          left = "g_default_gpu · ${Formatters.formatHexOffset(document.tableOffset)}",
          right = "${document.entries.size} entries (${document.tableSize} B)",
        )
        Text(
          text = "effective volt = volt - vaging · effective vsram = max(volt - vaging, 75000). Applied by the driver at init only when g_aging_enable != 0.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier =
            Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainerLow)
              .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        GpuTableColumnHeader(hScrollState = hScrollState)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      }

      items(
        items = document.entries,
        key = { "gpu_${it.index}" },
      ) { entry ->
        GpuTableRow(
          entry = entry,
          hScrollState = hScrollState,
          onClick = { onEditingEntryChange(entry.index) },
        )
        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        )
      }
    }
  }

  val activeGpuEntry = editingEntryIndex?.let { document.entries.getOrNull(it) }
  if (activeGpuEntry != null) {
    GpuEditSheet(
      entries = document.entries,
      entry = activeGpuEntry,
      autoVsram = autoVsram,
      enterVoltAsEffective = enterVoltAsEffective,
      onAutoVsramChange = onAutoVsramChange,
      onEnterVoltAsEffectiveChange = onEnterVoltAsEffectiveChange,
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
private fun TableMetaHeader(
  left: String,
  right: String,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = left,
      style = MonoTextStyle,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = right,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun TableColumnHeader(indexWidth: Int) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        .padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "#",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.width(indexWidth.dp),
    )
    Text(
      text = "Frequency",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
    )
    Text(
      text = "Voltage",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun CpuTableRow(
  entry: CpuOppEntry,
  isBus: Boolean,
  onClick: () -> Unit,
) {
  val bgColor by
    animateColorAsState(
      targetValue =
        if (entry.isModified) {
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        } else {
          Color.Transparent
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "cpuRowBg",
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
      label = "cpuRowScale",
    )

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .graphicsLayer {
          scaleX = rowScale
          scaleY = rowScale
        }
        .background(bgColor)
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(),
          onClick = onClick,
        )
        .testTag("cpu_row_${entry.index}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (entry.isModified) {
      Box(
        modifier =
          Modifier
            .width(4.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.tertiary),
      )
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(
            start = if (entry.isModified) 12.dp else 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 12.dp,
          ),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.width(74.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text =
            if (entry.isDup) {
              "#${entry.index.toString().padStart(2, '0')} dup"
            } else {
              "#${entry.index.toString().padStart(2, '0')}"
            },
          style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = Formatters.formatHexOffset(entry.fileOffset),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        )
      }

      Column(
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "${entry.freqMhz} MHz",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        val rawHex =
          if (entry.isModified) {
            "${Formatters.formatHex32(entry.originalWord0)} → ${Formatters.formatHex32(entry.word0)}"
          } else {
            Formatters.formatHex32(entry.word0)
          }
        val pwrSuffix =
          if (isBus) "pwr ${entry.pwrB.toUInt()}" else "${entry.pwrA.toUInt()}/${entry.pwrB.toUInt()}"
        Text(
          text = "$rawHex · $pwrSuffix",
          style = MonoTextStyle,
          color =
            if (entry.isModified) {
              MaterialTheme.colorScheme.tertiary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = Formatters.formatMv(entry.volt),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "${entry.volt} · div ${entry.posdiv}",
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun GpuRelatedTablesBanner(relatedTables: List<RelatedSymbolInfo>) {
  var expanded by remember { mutableStateOf(false) }
  val chevronRotation by
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "gpuBannerChevron",
    )

  Surface(
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
    shape = MaterialTheme.shapes.medium,
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .clip(MaterialTheme.shapes.medium)
        .animateContentSize(
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioLowBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
        )
        .clickable { expanded = !expanded }
        .testTag("gpu_related_tables_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Warning",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "Related tables (${relatedTables.count { it.found }})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
        Icon(
          imageVector = Icons.Rounded.ExpandMore,
          contentDescription = if (expanded) "Collapse" else "Expand",
          tint = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
        )
      }

      Text(
        text =
          "Other driver tables may override freq/volt at init. Editing g_default_gpu alone may not boot.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
      )

      AnimatedVisibility(
        visible = expanded,
        enter =
          expandVertically(
            spring(
              dampingRatio = Spring.DampingRatioLowBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
          ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(spring()),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
          relatedTables.forEach { sym ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = sym.name,
                style = MonoTextStyle.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              val meta =
                if (sym.found) {
                  val offStr = sym.fileOffset?.let { Formatters.formatHexOffset(it) } ?: "NOBITS"
                  "$offStr · ${sym.sizeBytes} B"
                } else {
                  "Not found"
                }
              Text(
                text = meta,
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GpuTableColumnHeader(hScrollState: androidx.compose.foundation.ScrollState) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier.width(88.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
      Text(
        text = "idx / off",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    Row(
      modifier =
        Modifier
          .weight(1f)
          .horizontalScroll(hScrollState)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "freq (kHz / MHz)",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(126.dp),
      )
      Text(
        text = "volt (+mV)",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(96.dp),
      )
      Text(
        text = "vsram (+mV)",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(96.dp),
      )
      Text(
        text = "posdiv",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(48.dp),
      )
      Text(
        text = "vaging",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp),
      )
      Text(
        text = "eff volt",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(96.dp),
      )
      Text(
        text = "eff vsram",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(96.dp),
      )
      Text(
        text = "raw hex before / after",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(340.dp),
      )
    }
  }
}

@Composable
private fun GpuTableRow(
  entry: GpuOppEntry,
  hScrollState: androidx.compose.foundation.ScrollState,
  onClick: () -> Unit,
) {
  val rowWarnings = remember(entry) { OppValidator.collectGpuEntryWarnings(entry) }

  val bgColor by
    animateColorAsState(
      targetValue =
        when {
          entry.isModified -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
          rowWarnings.isNotEmpty() -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.16f)
          else -> Color.Transparent
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "gpuRowBg",
    )

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val rowScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.988f else 1f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "gpuRowScale",
    )

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min)
        .graphicsLayer {
          scaleX = rowScale
          scaleY = rowScale
        }
        .background(bgColor)
        .clickable(
          interactionSource = interactionSource,
          indication = ripple(),
          onClick = onClick,
        )
        .testTag("gpu_row_${entry.index}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (entry.isModified) {
      Box(
        modifier =
          Modifier
            .width(4.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.tertiary),
      )
    }

    Column(
      modifier =
        Modifier
          .width(if (entry.isModified) 84.dp else 88.dp)
          .padding(
            start = if (entry.isModified) 12.dp else 16.dp,
            end = 8.dp,
            top = 10.dp,
            bottom = 10.dp,
          ),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "#${entry.index.toString().padStart(2, '0')}",
          style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (rowWarnings.isNotEmpty()) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Driver warning",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(14.dp),
          )
        }
      }
      Text(
        text = Formatters.formatHexOffset(entry.fileOffset),
        style = MonoTextStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
      )
    }

    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

    Row(
      modifier =
        Modifier
          .weight(1f)
          .horizontalScroll(hScrollState)
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.width(126.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${entry.freqKhz} kHz",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = Formatters.formatKhzToMhz(entry.freqKhz),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(modifier = Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${entry.volt}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = Formatters.formatMv(entry.volt),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(modifier = Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${entry.vsram}",
          style = MaterialTheme.typography.titleSmall,
          color =
            if (entry.vsram < entry.volt) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurface
            },
        )
        Text(
          text = Formatters.formatMv(entry.vsram),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text(
        text = "${entry.posdiv}",
        style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.width(48.dp),
      )

      Text(
        text = "${entry.vaging}",
        style = MonoTextStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(64.dp),
      )

      Column(modifier = Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${entry.effectiveVolt}",
          style = MonoTextStyle.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = Formatters.formatMv(entry.effectiveVolt),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(modifier = Modifier.width(96.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${entry.effectiveVsram}",
          style = MonoTextStyle.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = Formatters.formatMv(entry.effectiveVsram),
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(modifier = Modifier.width(340.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val beforeHex =
          Formatters.formatGpuRawHex(
            entry.origFreqKhz,
            entry.origVolt,
            entry.origVsram,
            entry.origPosdiv,
            entry.origVaging,
            entry.origPower,
          )
        val afterHex =
          Formatters.formatGpuRawHex(
            entry.freqKhz,
            entry.volt,
            entry.vsram,
            entry.posdiv,
            entry.vaging,
            entry.power,
          )
        Text(
          text = beforeHex,
          style = MonoTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Text(
          text = if (entry.isModified) afterHex else "unchanged (pwr ${entry.origPower})",
          style = MonoTextStyle,
          color =
            if (entry.isModified) {
              MaterialTheme.colorScheme.tertiary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
          maxLines = 1,
        )
      }
    }
  }
}
