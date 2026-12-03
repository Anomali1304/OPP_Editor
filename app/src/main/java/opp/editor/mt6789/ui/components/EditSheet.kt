package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CpuEditSheet(
  table: CpuOppTable,
  entry: CpuOppEntry,
  onDismiss: () -> Unit,
  onEditPreviousRow: () -> Unit,
  onSave: (freqMhz: Int, volt: Int, posdiv: Int) -> String?,
  onRevertRow: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    if (entry.isDup) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = "Level #${entry.index} (Mirror)",
            style = MaterialTheme.typography.titleLarge,
          )
        }
        Text(
          text =
            "The last level automatically mirrors Level #${table.entries.size - 2}. Edit Level #${table.entries.size - 2} to update both.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text("Close")
          }
          Button(
            onClick = onEditPreviousRow,
            modifier = Modifier.weight(1f).testTag("edit_mirrored_prev_button"),
          ) {
            Text("Edit #${table.entries.size - 2}")
          }
        }
        Spacer(Modifier.height(12.dp))
      }
      return@ModalBottomSheet
    }

    var freqText by remember(entry.index) { mutableStateOf(entry.freqMhz.toString()) }
    var voltMvText by remember(entry.index) { mutableStateOf(Formatters.formatMvValue(entry.volt)) }
    var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

    val parsedFreq = freqText.toIntOrNull()
    val parsedVolt10uV = Formatters.parseMvTo10uV(voltMvText)?.toInt()
    val resolvedPosdiv =
      if (parsedFreq == null || parsedFreq == entry.freqMhz) {
        entry.posdiv.coerceIn(0, McupmCodec.MAX_POSDIV)
      } else {
        when {
          parsedFreq >= 1500 -> 0
          parsedFreq >= 800 -> 1
          else -> 2
        }
      }

    val liveValidation =
      if (parsedFreq == null || parsedVolt10uV == null) {
        "Enter valid Frequency (MHz) and Voltage (mV) values."
      } else {
        OppValidator.validateCpuEdit(table, entry.index, parsedFreq, parsedVolt10uV, resolvedPosdiv)
          .errorMessage
      }

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .animateContentSize(
            animationSpec =
              spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
              ),
          )
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "${table.cluster.shortTitle} · #${entry.index}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Original: ${entry.freqMhz} MHz · ${Formatters.formatMv(entry.volt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.isModified) {
          TextButton(
            onClick = {
              onRevertRow()
              onDismiss()
            },
            modifier = Modifier.testTag("revert_row_button"),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Revert")
          }
        }
      }

      OutlinedTextField(
        value = freqText,
        onValueChange = {
          freqText = it.filter { ch -> ch.isDigit() }
          submitError = null
        },
        label = { Text("Frequency (MHz)") },
        suffix = { Text("MHz") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("cpu_freq_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-50, -25, 25, 50).forEach { delta ->
          FilledTonalButton(
            onClick = {
              val cur = freqText.toIntOrNull() ?: entry.freqMhz
              freqText = (cur + delta).coerceIn(1, McupmCodec.MAX_FREQ_MHZ).toString()
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(if (delta > 0) "+$delta" else "$delta", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      OutlinedTextField(
        value = voltMvText,
        onValueChange = {
          voltMvText = sanitizeDecimalInput(it)
          submitError = null
        },
        label = { Text("Voltage (mV)") },
        suffix = { Text("mV") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("cpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-25, -10, 10, 25).forEach { deltaMv ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(voltMvText) ?: entry.volt.toLong()
              val next10uV = (cur10uV + deltaMv * 100L).coerceIn(100L, McupmCodec.MAX_VOLT_10UV.toLong())
              voltMvText = Formatters.formatMvValue(next10uV)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = if (deltaMv > 0) "+$deltaMv" else "$deltaMv",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      val activeError = submitError ?: liveValidation
      AnimatedVisibility(
        visible = activeError != null,
        enter =
          expandVertically(
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
          ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(spring()),
      ) {
        if (activeError != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = activeError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("Cancel")
        }
        Button(
          enabled = activeError == null && parsedFreq != null && parsedVolt10uV != null,
          onClick = {
            if (parsedFreq != null && parsedVolt10uV != null) {
              val err = onSave(parsedFreq, parsedVolt10uV, resolvedPosdiv)
              if (err == null) onDismiss() else submitError = err
            }
          },
          modifier = Modifier.weight(1f).testTag("apply_cpu_edit_button"),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Save")
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpuEditSheet(
  entries: List<GpuOppEntry>,
  entry: GpuOppEntry,
  onDismiss: () -> Unit,
  onSave: (
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long,
    vaging: Long,
  ) -> String?,
  onRevertRow: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var freqMhzText by remember(entry.index) {
    mutableStateOf(Formatters.formatMhzValueFromKhz(entry.freqKhz))
  }
  var voltMvText by remember(entry.index) {
    mutableStateOf(Formatters.formatMvValue(entry.volt))
  }
  var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

  val parsedFreqKhz = Formatters.parseMhzToKhz(freqMhzText)
  val parsedVolt10uV = Formatters.parseMvTo10uV(voltMvText)
  val computedVsram10uV = parsedVolt10uV?.let { maxOf(it, 75_000L) }
  val resolvedPosdiv = entry.origPosdiv
  val resolvedVaging = entry.origVaging

  val liveValidationResult =
    if (parsedFreqKhz == null || parsedVolt10uV == null || computedVsram10uV == null) {
      opp.editor.mt6789.binary.ValidationResult(
        false,
        "Enter valid Frequency (MHz) and Voltage (mV) values.",
      )
    } else {
      OppValidator.validateGpuEdit(
        entries = entries,
        index = entry.index,
        freqKhz = parsedFreqKhz,
        volt = parsedVolt10uV,
        vsram = computedVsram10uV,
        posdiv = resolvedPosdiv,
        vaging = resolvedVaging,
        power = entry.origPower,
      )
    }

  val activeError = submitError ?: liveValidationResult.errorMessage
  val liveWarnings = if (activeError == null) liveValidationResult.warnings else emptyList()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = MaterialTheme.shapes.extraLarge,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .animateContentSize(
            animationSpec =
              spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
              ),
          )
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "GPU · #${entry.index}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              "Original: ${Formatters.formatKhzToMhz(entry.origFreqKhz)} · ${Formatters.formatMv(entry.origVolt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.isModified) {
          TextButton(
            onClick = {
              onRevertRow()
              onDismiss()
            },
            modifier = Modifier.testTag("revert_gpu_row_button"),
          ) {
            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Revert")
          }
        }
      }

      OutlinedTextField(
        value = freqMhzText,
        onValueChange = {
          freqMhzText = sanitizeDecimalInput(it)
          submitError = null
        },
        label = { Text("Frequency (MHz)") },
        suffix = { Text("MHz") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_freq_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-50, -25, 25, 50).forEach { deltaMhz ->
          FilledTonalButton(
            onClick = {
              val curKhz = Formatters.parseMhzToKhz(freqMhzText) ?: entry.freqKhz
              val nextKhz = (curKhz + deltaMhz * 1000L).coerceAtLeast(1000L)
              freqMhzText = Formatters.formatMhzValueFromKhz(nextKhz)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = if (deltaMhz > 0) "+$deltaMhz" else "$deltaMhz",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      OutlinedTextField(
        value = voltMvText,
        onValueChange = {
          voltMvText = sanitizeDecimalInput(it)
          submitError = null
        },
        label = { Text("Voltage (mV)") },
        suffix = { Text("mV") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-25, -10, 10, 25).forEach { deltaMv ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(voltMvText) ?: entry.volt
              val next10uV = (cur10uV + deltaMv * 100L).coerceAtLeast(100L)
              voltMvText = Formatters.formatMvValue(next10uV)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = if (deltaMv > 0) "+$deltaMv" else "$deltaMv",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      AnimatedVisibility(
        visible = activeError != null,
        enter =
          expandVertically(
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
          ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(spring()),
      ) {
        if (activeError != null) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = activeError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }

      AnimatedVisibility(
        visible = liveWarnings.isNotEmpty(),
        enter =
          expandVertically(
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
          ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
        exit = shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(spring()),
      ) {
        if (liveWarnings.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().testTag("gpu_warnings_banner"),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Safety note",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
              liveWarnings.forEach { w ->
                Text(
                  text = "• $w",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("Cancel")
        }
        Button(
          enabled =
            activeError == null &&
              parsedFreqKhz != null &&
              parsedVolt10uV != null &&
              computedVsram10uV != null,
          onClick = {
            if (parsedFreqKhz != null && parsedVolt10uV != null && computedVsram10uV != null) {
              val err =
                onSave(
                  parsedFreqKhz,
                  parsedVolt10uV,
                  computedVsram10uV,
                  resolvedPosdiv,
                  resolvedVaging,
                )
              if (err == null) onDismiss() else submitError = err
            }
          },
          modifier = Modifier.weight(1f).testTag("apply_gpu_edit_button"),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Save")
        }
      }
      Spacer(Modifier.height(12.dp))
    }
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
