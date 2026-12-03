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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.ui.theme.MonoTextStyle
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
            text = "Row #${entry.index} (dup)",
            style = MaterialTheme.typography.titleLarge,
          )
        }
        Text(
          text =
            "The last row mirrors row #${table.entries.size - 2}. Edit row #${table.entries.size - 2} to update both.",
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
    var voltText by remember(entry.index) { mutableStateOf(entry.volt.toString()) }
    var selectedPosdiv by remember(entry.index) { mutableIntStateOf(entry.posdiv.coerceIn(0, 2)) }
    var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

    val parsedFreq = freqText.toIntOrNull()
    val parsedVolt = voltText.toIntOrNull()
    val liveValidation =
      if (parsedFreq == null || parsedVolt == null) {
        "Enter valid integer values."
      } else {
        OppValidator.validateCpuEdit(table, entry.index, parsedFreq, parsedVolt, selectedPosdiv)
          .errorMessage
      }

    val previewWord0 =
      if (parsedFreq != null && parsedVolt != null) {
        McupmCodec.encodeWord0(parsedFreq, parsedVolt, selectedPosdiv)
      } else {
        entry.word0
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
          )
          Text(
            text = Formatters.formatHexOffset(entry.fileOffset),
            style = MonoTextStyle,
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
        value = voltText,
        onValueChange = {
          voltText = it.filter { ch -> ch.isDigit() }
          submitError = null
        },
        label = { Text("Voltage (10 µV)") },
        supportingText = {
          Text(parsedVolt?.let { Formatters.formatMv(it) } ?: "—")
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("cpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-2500, -1250, 1250, 2500).forEach { delta ->
          FilledTonalButton(
            onClick = {
              val cur = voltText.toIntOrNull() ?: entry.volt
              voltText = (cur + delta).coerceIn(1, McupmCodec.MAX_VOLT_10UV).toString()
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            val mvLabel = if (delta > 0) "+${delta / 100.0}" else "${delta / 100.0}"
            Text(mvLabel.removeSuffix(".0"), style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("posdiv", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          listOf(0, 1, 2).forEachIndexed { idx, value ->
            SegmentedButton(
              selected = selectedPosdiv == value,
              onClick = {
                selectedPosdiv = value
                submitError = null
              },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
              modifier = Modifier.testTag("cpu_posdiv_$value"),
            ) {
              Text("$value")
            }
          }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "${Formatters.formatHex32(entry.originalWord0)} → ${Formatters.formatHex32(previewWord0)}",
            style = MonoTextStyle,
          )
          HorizontalDivider()
          val pwrText =
            if (table.cluster.isBus) {
              "w1: 0 · pwr: ${entry.pwrB.toUInt()} (read-only)"
            } else {
              "pwrA: ${entry.pwrA.toUInt()} · pwrB: ${entry.pwrB.toUInt()} (read-only)"
            }
          Text(
            text = pwrText,
            style = MonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
          enabled = activeError == null && parsedFreq != null && parsedVolt != null,
          onClick = {
            if (parsedFreq != null && parsedVolt != null) {
              val err = onSave(parsedFreq, parsedVolt, selectedPosdiv)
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
  autoVsram: Boolean,
  enterVoltAsEffective: Boolean,
  onAutoVsramChange: (Boolean) -> Unit,
  onEnterVoltAsEffectiveChange: (Boolean) -> Unit,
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

  var freqText by remember(entry.index) { mutableStateOf(entry.freqKhz.toString()) }
  var vagingText by remember(entry.index) { mutableStateOf(entry.vaging.toString()) }
  var voltFieldText by remember(entry.index) {
    val initial = if (enterVoltAsEffective) (entry.volt - entry.vaging).coerceAtLeast(0L) else entry.volt
    mutableStateOf(initial.toString())
  }
  var vsramText by remember(entry.index) { mutableStateOf(entry.vsram.toString()) }
  var selectedPosdiv by remember(entry.index) { mutableLongStateOf(entry.posdiv.coerceIn(0L, 2L)) }
  var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

  val parsedFreq = freqText.toLongOrNull()
  val parsedVaging = vagingText.toLongOrNull()
  val parsedTypedVolt = voltFieldText.toLongOrNull()
  val computedStoredVolt =
    if (parsedTypedVolt != null && parsedVaging != null) {
      if (enterVoltAsEffective) parsedTypedVolt + parsedVaging else parsedTypedVolt
    } else {
      null
    }
  val parsedVsram =
    if (autoVsram && computedStoredVolt != null) {
      maxOf(computedStoredVolt, 75_000L)
    } else {
      vsramText.toLongOrNull()
    }

  val liveValidationResult =
    if (
      parsedFreq == null ||
        computedStoredVolt == null ||
        parsedVsram == null ||
        parsedVaging == null
    ) {
      opp.editor.mt6789.binary.ValidationResult(false, "Enter valid integer values.")
    } else {
      OppValidator.validateGpuEdit(
        entries = entries,
        index = entry.index,
        freqKhz = parsedFreq,
        volt = computedStoredVolt,
        vsram = parsedVsram,
        posdiv = selectedPosdiv,
        vaging = parsedVaging,
        power = entry.origPower,
      )
    }

  val activeError = submitError ?: liveValidationResult.errorMessage
  val liveWarnings = if (activeError == null) liveValidationResult.warnings else emptyList()

  val previewStoredVolt = computedStoredVolt ?: entry.volt
  val previewVaging = parsedVaging ?: entry.vaging
  val previewVsram = parsedVsram ?: entry.vsram
  val previewEffVolt = previewStoredVolt - previewVaging
  val previewEffVsram = maxOf(previewEffVolt, 75_000L)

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
      verticalArrangement = Arrangement.spacedBy(12.dp),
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
          )
          Text(
            text = "${Formatters.formatHexOffset(entry.fileOffset)} · power: ${entry.origPower} (read-only)",
            style = MonoTextStyle,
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

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Auto VSRAM", style = MaterialTheme.typography.bodyMedium)
              Text(
                "vsram = max(volt, 75000)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = autoVsram,
              onCheckedChange = { checked ->
                onAutoVsramChange(checked)
                if (checked && computedStoredVolt != null) {
                  vsramText = maxOf(computedStoredVolt, 75_000L).toString()
                }
              },
              modifier = Modifier.testTag("gpu_auto_vsram_switch"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Enter volt as effective", style = MaterialTheme.typography.bodyMedium)
              Text(
                "stored volt = typed + vaging",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = enterVoltAsEffective,
              onCheckedChange = { checked ->
                val curVaging = parsedVaging ?: entry.vaging
                val curTyped = voltFieldText.toLongOrNull()
                if (curTyped != null) {
                  val converted =
                    if (checked) {
                      (curTyped - curVaging).coerceAtLeast(0L)
                    } else {
                      curTyped + curVaging
                    }
                  voltFieldText = converted.toString()
                }
                onEnterVoltAsEffectiveChange(checked)
              },
              modifier = Modifier.testTag("gpu_effective_volt_switch"),
            )
          }
        }
      }

      OutlinedTextField(
        value = freqText,
        onValueChange = {
          freqText = it.filter { ch -> ch.isDigit() }
          submitError = null
        },
        label = { Text("Frequency (kHz)") },
        supportingText = {
          val mhz = parsedFreq?.let { Formatters.formatKhzToMhz(it) } ?: "—"
          Text(mhz)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_freq_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-50_000L, -25_000L, 25_000L, 50_000L).forEach { delta ->
          FilledTonalButton(
            onClick = {
              val cur = freqText.toLongOrNull() ?: entry.freqKhz
              freqText = (cur + delta).coerceAtLeast(0L).toString()
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            val label = if (delta > 0) "+${delta / 1000}M" else "${delta / 1000}M"
            Text(label, style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      OutlinedTextField(
        value = voltFieldText,
        onValueChange = { raw ->
          voltFieldText = raw.filter { ch -> ch.isDigit() }
          val typed = voltFieldText.toLongOrNull()
          val ag = parsedVaging ?: entry.vaging
          if (autoVsram && typed != null) {
            val newStored = if (enterVoltAsEffective) typed + ag else typed
            vsramText = maxOf(newStored, 75_000L).toString()
          }
          submitError = null
        },
        label = {
          Text(
            if (enterVoltAsEffective) "Effective voltage (10 µV)" else "Voltage (10 µV)",
          )
        },
        supportingText = {
          val mvStr = parsedTypedVolt?.let { Formatters.formatMv(it) } ?: "—"
          val storedStr =
            if (enterVoltAsEffective && computedStoredVolt != null) {
              " · stored: $computedStoredVolt (${Formatters.formatMv(computedStoredVolt)})"
            } else {
              ""
            }
          Text("$mvStr$storedStr")
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-2500L, -1250L, 1250L, 2500L).forEach { delta ->
          FilledTonalButton(
            onClick = {
              val cur = voltFieldText.toLongOrNull() ?: 0L
              val nextTyped = (cur + delta).coerceAtLeast(0L)
              voltFieldText = nextTyped.toString()
              val ag = parsedVaging ?: entry.vaging
              if (autoVsram) {
                val newStored = if (enterVoltAsEffective) nextTyped + ag else nextTyped
                vsramText = maxOf(newStored, 75_000L).toString()
              }
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            val mvLabel = if (delta > 0) "+${delta / 100.0}" else "${delta / 100.0}"
            Text(mvLabel.removeSuffix(".0"), style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      OutlinedTextField(
        value = if (autoVsram && computedStoredVolt != null) maxOf(computedStoredVolt, 75_000L).toString() else vsramText,
        onValueChange = {
          if (!autoVsram) {
            vsramText = it.filter { ch -> ch.isDigit() }
            submitError = null
          }
        },
        enabled = !autoVsram,
        readOnly = autoVsram,
        label = { Text("VSRAM (10 µV)") },
        supportingText = {
          val mv = parsedVsram?.let { Formatters.formatMv(it) } ?: "—"
          val suffix = if (autoVsram) " · auto max(volt, 75000)" else ""
          Text("$mv$suffix")
        },
        trailingIcon = {
          if (!autoVsram) {
            TextButton(
              onClick = {
                if (computedStoredVolt != null) {
                  vsramText = maxOf(computedStoredVolt, 75_000L).toString()
                  submitError = null
                }
              },
            ) {
              Text("Auto")
            }
          }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_vsram_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("posdiv", style = MaterialTheme.typography.labelLarge)
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(0L, 1L, 2L).forEachIndexed { idx, value ->
              SegmentedButton(
                selected = selectedPosdiv == value,
                onClick = {
                  selectedPosdiv = value
                  submitError = null
                },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                modifier = Modifier.testTag("gpu_posdiv_$value"),
              ) {
                Text("$value")
              }
            }
          }
        }
        OutlinedTextField(
          value = vagingText,
          onValueChange = { raw ->
            vagingText = raw.filter { ch -> ch.isDigit() }
            val newAg = vagingText.toLongOrNull()
            val typed = voltFieldText.toLongOrNull()
            if (autoVsram && enterVoltAsEffective && newAg != null && typed != null) {
              vsramText = maxOf(typed + newAg, 75_000L).toString()
            }
            submitError = null
          },
          label = { Text("vaging") },
          supportingText = {
            Text(parsedVaging?.let { Formatters.formatMv(it) } ?: "—")
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("gpu_vaging_input"),
        )
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text =
              "Effective volt: $previewEffVolt (${Formatters.formatMv(previewEffVolt)}) · " +
                "vsram: $previewEffVsram (${Formatters.formatMv(previewEffVsram)})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "Applied by the driver at init only when g_aging_enable != 0.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          HorizontalDivider()
          val beforeRaw =
            Formatters.formatGpuRawHex(
              entry.origFreqKhz,
              entry.origVolt,
              entry.origVsram,
              entry.origPosdiv,
              entry.origVaging,
              entry.origPower,
            )
          val afterRaw =
            Formatters.formatGpuRawHex(
              parsedFreq ?: entry.freqKhz,
              previewStoredVolt,
              previewVsram,
              selectedPosdiv,
              previewVaging,
              entry.origPower,
            )
          Text(
            text = "Before: $beforeRaw",
            style = MonoTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "After : $afterRaw",
            style = MonoTextStyle,
          )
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
                  text = "Driver warnings (non-blocking)",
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
              parsedFreq != null &&
              computedStoredVolt != null &&
              parsedVsram != null &&
              parsedVaging != null,
          onClick = {
            if (
              parsedFreq != null &&
                computedStoredVolt != null &&
                parsedVsram != null &&
                parsedVaging != null
            ) {
              val err =
                onSave(
                  parsedFreq,
                  computedStoredVolt,
                  parsedVsram,
                  selectedPosdiv,
                  parsedVaging,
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
