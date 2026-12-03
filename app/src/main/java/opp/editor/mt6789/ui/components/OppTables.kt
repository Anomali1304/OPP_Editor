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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuOppTabContent(
  document: OppDocument.CpuMcupmDocument,
  selectedCpuCluster: CpuCluster,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
) {
  val selectedIndex =
    document.tables.indexOfFirst { it.cluster == selectedCpuCluster }.coerceAtLeast(0)
  val clusterPagerState = rememberPagerState(
    initialPage = selectedIndex,
    pageCount = { document.tables.size },
  )
  val scope = rememberCoroutineScope()

  LaunchedEffect(selectedIndex) {
    if (clusterPagerState.targetPage != selectedIndex) {
      clusterPagerState.animateScrollToPage(
        page = selectedIndex,
        animationSpec = tween(durationMillis = 200),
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
          val visibleMod = visibleCpuEntries(table).count { it.isModified }
          val countSuffix = if (visibleMod > 0) " ($visibleMod)" else ""
          Tab(
            selected = clusterPagerState.currentPage == idx,
            onClick = {
              onSelectCpuCluster(table.cluster)
              scope.launch {
                clusterPagerState.animateScrollToPage(
                  page = idx,
                  animationSpec = tween(durationMillis = 200),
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
        val visibleEntries = visibleCpuEntries(currentTable)
        val visibleModifiedCount = visibleEntries.count { it.isModified }
        val tabListState = rememberLazyListState()
        LazyColumn(
          state = tabListState,
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item(key = "cpu_summary_${currentTable.cluster.name}") {
            OppListSummaryBar(
              levelCount = visibleEntries.size,
              modifiedCount = visibleModifiedCount,
            )
          }

          items(
            items = visibleEntries,
            key = { "${currentTable.cluster.name}_${it.index}" },
          ) { entry ->
            CpuInlineCard(
              cluster = currentTable.cluster,
              entry = entry,
              onApply = { freqMhz, volt10uV, posdiv ->
                onUpdateCpuEntry(currentTable.cluster, entry.index, freqMhz, volt10uV, posdiv)
              },
              onRevert = { onRevertCpuEntry(currentTable.cluster, entry.index) },
            )
          }
        }
      }
    }
  }
}

private fun visibleCpuEntries(table: CpuOppTable): List<CpuOppEntry> {
  return if (table.entries.size > 1 && table.entries.last().isDup) {
    table.entries.dropLast(1)
  } else {
    table.entries
  }
}

@Composable
fun GpuOppTabContent(
  document: OppDocument.GpuFreqDocument,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long) -> String?,
  onRevertGpuEntry: (Int) -> Unit,
) {
  val listState = rememberLazyListState()

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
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
        GpuInlineCard(
          entry = entry,
          onApply = { freqKhz, volt10uV, vsram10uV, posdiv, vaging ->
            onUpdateGpuEntry(entry.index, freqKhz, volt10uV, vsram10uV, posdiv, vaging)
          },
          onRevert = { onRevertGpuEntry(entry.index) },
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
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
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
        text = "Edit values directly",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun CpuInlineCard(
  cluster: CpuCluster,
  entry: CpuOppEntry,
  onApply: (freqMhz: Int, volt10uV: Int, posdiv: Int) -> String?,
  onRevert: () -> Unit,
) {
  var freqText by remember(cluster, entry.index) { mutableStateOf(entry.freqMhz.toString()) }
  var voltText by remember(cluster, entry.index) { mutableStateOf(Formatters.formatMvValue(entry.volt)) }
  var errorText by remember(cluster, entry.index) { mutableStateOf<String?>(null) }
  var freqFocusedOnce by remember(cluster, entry.index) { mutableStateOf(false) }
  var voltFocusedOnce by remember(cluster, entry.index) { mutableStateOf(false) }

  LaunchedEffect(entry.word0) {
    if (freqText.trim().toIntOrNull() != entry.freqMhz) {
      freqText = entry.freqMhz.toString()
    }
    if (Formatters.parseMvTo10uV(voltText)?.toInt() != entry.volt) {
      voltText = Formatters.formatMvValue(entry.volt)
    }
    if (freqText.trim().toIntOrNull() == entry.freqMhz &&
      Formatters.parseMvTo10uV(voltText)?.toInt() == entry.volt
    ) {
      errorText = null
    }
  }

  val tryApplyImmediate = { newFreqStr: String, newVoltStr: String ->
    val parsedFreq = newFreqStr.trim().toIntOrNull()
    val parsedVolt10uV = Formatters.parseMvTo10uV(newVoltStr)?.toInt()
    if (parsedFreq == null || parsedVolt10uV == null) {
      errorText = "Enter valid Freq (MHz) and Volt (mV)."
    } else {
      val resolvedPosdiv =
        if (parsedFreq == entry.freqMhz) {
          entry.posdiv.coerceIn(0, McupmCodec.MAX_POSDIV)
        } else {
          when {
            parsedFreq >= 1500 -> 0
            parsedFreq >= 800 -> 1
            else -> 2
          }
        }
      errorText = onApply(parsedFreq, parsedVolt10uV, resolvedPosdiv)
    }
  }

  val containerColor by
    animateColorAsState(
      targetValue =
        if (entry.isModified) {
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.48f)
        } else {
          MaterialTheme.colorScheme.surfaceContainerLow
        },
      animationSpec = tween(durationMillis = 150),
      label = "cpuCardBg",
    )

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(16.dp),
    border =
      when {
        errorText != null -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
        entry.isModified -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
        else -> null
      },
    modifier = Modifier.fillMaxWidth().testTag("cpu_row_${entry.index}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OppIndexBadge(index = entry.index, isModified = entry.isModified)

        if (entry.isModified) {
          EditedPillBadge()
        }

        Spacer(Modifier.weight(1f))

        if (entry.isModified) {
          TextButton(
            onClick = {
              errorText = null
              onRevert()
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier =
              Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("cpu_revert_${entry.index}"),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Revert", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = freqText,
          onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() }
            freqText = filtered
            tryApplyImmediate(filtered, voltText)
          },
          label = { Text("Freq (MHz)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          isError = errorText != null && freqText.trim().toIntOrNull() != entry.freqMhz,
          modifier =
            Modifier
              .weight(1f)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  freqFocusedOnce = true
                } else if (freqFocusedOnce) {
                  val parsed = freqText.trim().toIntOrNull()
                  if (parsed != entry.freqMhz) {
                    freqText = entry.freqMhz.toString()
                    if (Formatters.parseMvTo10uV(voltText)?.toInt() == entry.volt) {
                      errorText = null
                    }
                  }
                }
              }
              .testTag("cpu_freq_input_${entry.index}"),
        )

        OutlinedTextField(
          value = voltText,
          onValueChange = { raw ->
            val filtered = sanitizeDecimalInput(raw)
            voltText = filtered
            tryApplyImmediate(freqText, filtered)
          },
          label = { Text("Volt (mV)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          isError = errorText != null && Formatters.parseMvTo10uV(voltText)?.toInt() != entry.volt,
          modifier =
            Modifier
              .weight(1f)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  voltFocusedOnce = true
                } else if (voltFocusedOnce) {
                  val parsed = Formatters.parseMvTo10uV(voltText)?.toInt()
                  if (parsed != entry.volt) {
                    voltText = Formatters.formatMvValue(entry.volt)
                    if (freqText.trim().toIntOrNull() == entry.freqMhz) {
                      errorText = null
                    }
                  } else {
                    voltText = Formatters.formatMvValue(entry.volt)
                  }
                }
              }
              .testTag("cpu_volt_input_${entry.index}"),
        )
      }

      val activeError = errorText
      if (activeError != null) {
        Text(
          text = activeError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun GpuInlineCard(
  entry: GpuOppEntry,
  onApply: (freqKhz: Long, volt10uV: Long, vsram10uV: Long, posdiv: Long, vaging: Long) -> String?,
  onRevert: () -> Unit,
) {
  var freqText by remember(entry.index) { mutableStateOf(Formatters.formatMhzValueFromKhz(entry.freqKhz)) }
  var voltText by remember(entry.index) { mutableStateOf(Formatters.formatMvValue(entry.volt)) }
  var vsramText by remember(entry.index) { mutableStateOf(Formatters.formatMvValue(entry.vsram)) }
  var errorText by remember(entry.index) { mutableStateOf<String?>(null) }

  var freqFocusedOnce by remember(entry.index) { mutableStateOf(false) }
  var voltFocusedOnce by remember(entry.index) { mutableStateOf(false) }
  var vsramFocusedOnce by remember(entry.index) { mutableStateOf(false) }

  LaunchedEffect(entry.freqKhz, entry.volt, entry.vsram) {
    if (Formatters.parseMhzToKhz(freqText) != entry.freqKhz) {
      freqText = Formatters.formatMhzValueFromKhz(entry.freqKhz)
    }
    if (Formatters.parseMvTo10uV(voltText) != entry.volt) {
      voltText = Formatters.formatMvValue(entry.volt)
    }
    if (Formatters.parseMvTo10uV(vsramText) != entry.vsram) {
      vsramText = Formatters.formatMvValue(entry.vsram)
    }
    if (Formatters.parseMhzToKhz(freqText) == entry.freqKhz &&
      Formatters.parseMvTo10uV(voltText) == entry.volt &&
      Formatters.parseMvTo10uV(vsramText) == entry.vsram
    ) {
      errorText = null
    }
  }

  val tryApplyImmediate = { newFreqStr: String, newVoltStr: String, newVsramStr: String ->
    val parsedFreqKhz = Formatters.parseMhzToKhz(newFreqStr)
    val parsedVolt10uV = Formatters.parseMvTo10uV(newVoltStr)
    val parsedVsram10uV = Formatters.parseMvTo10uV(newVsramStr)
    if (parsedFreqKhz == null || parsedVolt10uV == null || parsedVsram10uV == null) {
      errorText = "Enter valid Freq (MHz), Volt (mV), and VSRAM (mV)."
    } else {
      errorText =
        onApply(
          parsedFreqKhz,
          parsedVolt10uV,
          parsedVsram10uV,
          entry.origPosdiv,
          entry.origVaging,
        )
    }
  }

  val warnings = remember(entry) { OppValidator.collectGpuEntryWarnings(entry) }

  val containerColor by
    animateColorAsState(
      targetValue =
        if (entry.isModified) {
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.48f)
        } else {
          MaterialTheme.colorScheme.surfaceContainerLow
        },
      animationSpec = tween(durationMillis = 150),
      label = "gpuCardBg",
    )

  Surface(
    color = containerColor,
    shape = RoundedCornerShape(16.dp),
    border =
      when {
        errorText != null -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
        entry.isModified -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
        else -> null
      },
    modifier = Modifier.fillMaxWidth().testTag("gpu_row_${entry.index}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OppIndexBadge(index = entry.index, isModified = entry.isModified)

        if (entry.isModified) {
          EditedPillBadge()
        }

        if (warnings.isNotEmpty() && errorText == null) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = "Value outside recommended range",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
        }

        Spacer(Modifier.weight(1f))

        if (entry.isModified) {
          TextButton(
            onClick = {
              errorText = null
              onRevert()
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier =
              Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("gpu_revert_${entry.index}"),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Revert", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = freqText,
          onValueChange = { raw ->
            val filtered = sanitizeDecimalInput(raw)
            freqText = filtered
            tryApplyImmediate(filtered, voltText, vsramText)
          },
          label = { Text("Freq (MHz)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          isError = errorText != null && Formatters.parseMhzToKhz(freqText) != entry.freqKhz,
          modifier =
            Modifier
              .weight(1f)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  freqFocusedOnce = true
                } else if (freqFocusedOnce) {
                  val parsed = Formatters.parseMhzToKhz(freqText)
                  if (parsed != entry.freqKhz) {
                    freqText = Formatters.formatMhzValueFromKhz(entry.freqKhz)
                    if (Formatters.parseMvTo10uV(voltText) == entry.volt &&
                      Formatters.parseMvTo10uV(vsramText) == entry.vsram
                    ) {
                      errorText = null
                    }
                  } else {
                    freqText = Formatters.formatMhzValueFromKhz(entry.freqKhz)
                  }
                }
              }
              .testTag("gpu_freq_input_${entry.index}"),
        )

        OutlinedTextField(
          value = voltText,
          onValueChange = { raw ->
            val filtered = sanitizeDecimalInput(raw)
            voltText = filtered
            tryApplyImmediate(freqText, filtered, vsramText)
          },
          label = { Text("Volt (mV)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          isError = errorText != null && Formatters.parseMvTo10uV(voltText) != entry.volt,
          modifier =
            Modifier
              .weight(1f)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  voltFocusedOnce = true
                } else if (voltFocusedOnce) {
                  val parsed = Formatters.parseMvTo10uV(voltText)
                  if (parsed != entry.volt) {
                    voltText = Formatters.formatMvValue(entry.volt)
                    if (Formatters.parseMhzToKhz(freqText) == entry.freqKhz &&
                      Formatters.parseMvTo10uV(vsramText) == entry.vsram
                    ) {
                      errorText = null
                    }
                  } else {
                    voltText = Formatters.formatMvValue(entry.volt)
                  }
                }
              }
              .testTag("gpu_volt_input_${entry.index}"),
        )

        OutlinedTextField(
          value = vsramText,
          onValueChange = { raw ->
            val filtered = sanitizeDecimalInput(raw)
            vsramText = filtered
            tryApplyImmediate(freqText, voltText, filtered)
          },
          label = { Text("VSRAM (mV)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          isError = errorText != null && Formatters.parseMvTo10uV(vsramText) != entry.vsram,
          modifier =
            Modifier
              .weight(1f)
              .onFocusChanged { state ->
                if (state.isFocused) {
                  vsramFocusedOnce = true
                } else if (vsramFocusedOnce) {
                  val parsed = Formatters.parseMvTo10uV(vsramText)
                  if (parsed != entry.vsram) {
                    vsramText = Formatters.formatMvValue(entry.vsram)
                    if (Formatters.parseMhzToKhz(freqText) == entry.freqKhz &&
                      Formatters.parseMvTo10uV(voltText) == entry.volt
                    ) {
                      errorText = null
                    }
                  } else {
                    vsramText = Formatters.formatMvValue(entry.vsram)
                  }
                }
              }
              .testTag("gpu_vsram_input_${entry.index}"),
        )
      }

      val activeError = errorText
      if (activeError != null) {
        Text(
          text = activeError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      } else if (warnings.isNotEmpty() && (entry.isModified || entry.index == 0)) {
        Text(
          text = warnings.first(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

@Composable
private fun OppIndexBadge(
  index: Int,
  isModified: Boolean,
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
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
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
}

@Composable
private fun EditedPillBadge() {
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

private fun sanitizeDecimalInput(raw: String): String {
  var seenDot = false
  val sb = StringBuilder(raw.length)
  for (ch in raw) {
    if (ch.isDigit()) {
      sb.append(ch)
    } else if ((ch == '.' || ch == ',') && !seenDot) {
      sb.append('.')
      seenDot = true
    }
  }
  return sb.toString()
}
