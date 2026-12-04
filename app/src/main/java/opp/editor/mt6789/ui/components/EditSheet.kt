package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
  canGoPrev: Boolean,
  canGoNext: Boolean,
  onNavigateIndex: (Int) -> Unit,
  onDismiss: () -> Unit,
  onSave: (freqMhz: Int, volt: Int, posdiv: Int, sync: Boolean) -> String?,
  onRevertRow: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val orig = remember(entry.originalWord0) { McupmCodec.decodeWord0(entry.originalWord0) }

  var freqText by remember(entry.index) { mutableStateOf(entry.freqMhz.toString()) }
  var voltMvText by remember(entry.index) { mutableStateOf(Formatters.formatMvValue(entry.volt)) }
  var syncEnabled by remember(entry.index) { mutableStateOf(false) }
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

  val maxFreq = OppValidator.getMaxFreqMhz(table.cluster)
  val maxVolt = OppValidator.MAX_CPU_VOLT_10UV

  val liveValidation =
    if (parsedFreq == null || parsedVolt10uV == null) {
      "Enter valid Frequency (MHz) and Voltage (mV) values."
    } else if (syncEnabled) {
      if (parsedFreq !in OppValidator.MIN_CPU_FREQ_MHZ..maxFreq) {
        "Frequency must be between ${OppValidator.MIN_CPU_FREQ_MHZ} and $maxFreq MHz."
      } else if (parsedVolt10uV !in OppValidator.MIN_CPU_VOLT_10UV..maxVolt) {
        "Voltage must be between 450 mV and ${Formatters.formatMv(maxVolt)}."
      } else {
        null
      }
    } else {
      OppValidator.validateCpuEdit(table, entry.index, parsedFreq, parsedVolt10uV, resolvedPosdiv)
        .errorMessage
    }

  val hasPendingChanges =
    (parsedFreq != null && parsedFreq != entry.freqMhz) ||
      (parsedVolt10uV != null && parsedVolt10uV != entry.volt)

  fun navigateWithAutoSave(targetIndex: Int) {
    if (hasPendingChanges && parsedFreq != null && parsedVolt10uV != null) {
      val err = onSave(parsedFreq, parsedVolt10uV, resolvedPosdiv, syncEnabled)
      if (err != null) {
        submitError = err
        return
      }
    }
    onNavigateIndex(targetIndex)
  }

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
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${table.cluster.shortTitle} · Level #${entry.index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Original: ${orig.freqMhz} MHz · ${Formatters.formatMv(orig.volt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilledTonalIconButton(
            onClick = { navigateWithAutoSave(entry.index - 1) },
            enabled = canGoPrev && liveValidation == null,
            modifier = Modifier.size(40.dp).testTag("cpu_sheet_prev_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
              contentDescription = "Previous level",
            )
          }
          FilledTonalIconButton(
            onClick = { navigateWithAutoSave(entry.index + 1) },
            enabled = canGoNext && liveValidation == null,
            modifier = Modifier.size(40.dp).testTag("cpu_sheet_next_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = "Next level",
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
              Text("Reset")
            }
          }
        }
      }

      Surface(
        color =
          if (syncEnabled) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
          },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Sync Levels",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color =
                if (syncEnabled) {
                  MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
              text = if (syncEnabled) "Shift other levels proportionally" else "Edit this level only",
              style = MaterialTheme.typography.bodySmall,
              color =
                if (syncEnabled) {
                  MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
          }
          Switch(
            checked = syncEnabled,
            onCheckedChange = { syncEnabled = it },
            modifier = Modifier.testTag("cpu_sync_switch"),
          )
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
              freqText = (cur + delta).coerceIn(1, maxFreq).toString()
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
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(voltMvText) ?: entry.volt.toLong()
              val next10uV = (cur10uV + delta10uV).coerceIn(100L, maxVolt.toLong())
              voltMvText = Formatters.formatMvValue(next10uV)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      val activeError = submitError ?: liveValidation
      AnimatedVisibility(
        visible = activeError != null,
        enter = fadeIn(tween(durationMillis = 150)),
        exit = fadeOut(tween(durationMillis = 120)),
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
              val err = onSave(parsedFreq, parsedVolt10uV, resolvedPosdiv, syncEnabled)
              if (err == null) onDismiss() else submitError = err
            }
          },
          modifier = Modifier.weight(1f).testTag("apply_cpu_edit_button"),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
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
  canGoPrev: Boolean,
  canGoNext: Boolean,
  onNavigateIndex: (Int) -> Unit,
  onDismiss: () -> Unit,
  onSave: (
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long,
    vaging: Long,
    sync: Boolean,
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
  var vsramMvText by remember(entry.index) {
    mutableStateOf(Formatters.formatMvValue(entry.vsram))
  }
  var syncEnabled by remember(entry.index) { mutableStateOf(false) }
  var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

  val parsedFreqKhz = Formatters.parseMhzToKhz(freqMhzText)
  val parsedVolt10uV = Formatters.parseMvTo10uV(voltMvText)
  val parsedVsram10uV = Formatters.parseMvTo10uV(vsramMvText)
  val resolvedPosdiv = entry.origPosdiv
  val resolvedVaging = entry.origVaging

  val liveValidationResult =
    if (parsedFreqKhz == null || parsedVolt10uV == null || parsedVsram10uV == null) {
      opp.editor.mt6789.binary.ValidationResult(
        false,
        "Enter valid Frequency (MHz), Voltage (mV), and VSRAM (mV) values.",
      )
    } else if (syncEnabled) {
      if (parsedFreqKhz !in OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ..OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ) {
        opp.editor.mt6789.binary.ValidationResult(
          false,
          "Frequency is outside range (${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ)}–${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)}).",
        )
      } else if (parsedVolt10uV !in OppValidator.GPU_CUSTOM_MIN_VOLT_10UV..OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        opp.editor.mt6789.binary.ValidationResult(
          false,
          "Voltage is outside range (${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}).",
        )
      } else if (parsedVsram10uV !in OppValidator.GPU_CUSTOM_MIN_VOLT_10UV..OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        opp.editor.mt6789.binary.ValidationResult(
          false,
          "VSRAM is outside range (${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}).",
        )
      } else {
        opp.editor.mt6789.binary.ValidationResult(
          isValid = true,
          warnings = OppValidator.collectGpuWarnings(parsedFreqKhz, parsedVolt10uV, parsedVsram10uV),
        )
      }
    } else {
      OppValidator.validateGpuEdit(
        entries = entries,
        index = entry.index,
        freqKhz = parsedFreqKhz,
        volt = parsedVolt10uV,
        vsram = parsedVsram10uV,
        posdiv = resolvedPosdiv,
        vaging = resolvedVaging,
        power = entry.origPower,
      )
    }

  val activeError = submitError ?: liveValidationResult.errorMessage
  val liveWarnings = if (activeError == null) liveValidationResult.warnings else emptyList()

  val hasPendingChanges =
    (parsedFreqKhz != null && parsedFreqKhz != entry.freqKhz) ||
      (parsedVolt10uV != null && parsedVolt10uV != entry.volt) ||
      (parsedVsram10uV != null && parsedVsram10uV != entry.vsram)

  fun navigateWithAutoSave(targetIndex: Int) {
    if (hasPendingChanges && parsedFreqKhz != null && parsedVolt10uV != null && parsedVsram10uV != null) {
      val err =
        onSave(
          parsedFreqKhz,
          parsedVolt10uV,
          parsedVsram10uV,
          resolvedPosdiv,
          resolvedVaging,
          syncEnabled,
        )
      if (err != null) {
        submitError = err
        return
      }
    }
    onNavigateIndex(targetIndex)
  }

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
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "GPU · Level #${entry.index.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              "Original: ${Formatters.formatKhzToMhz(entry.origFreqKhz)} · ${Formatters.formatMv(entry.origVolt)} · VSRAM ${Formatters.formatMv(entry.origVsram)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilledTonalIconButton(
            onClick = { navigateWithAutoSave(entry.index - 1) },
            enabled = canGoPrev && activeError == null,
            modifier = Modifier.size(40.dp).testTag("gpu_sheet_prev_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
              contentDescription = "Previous level",
            )
          }
          FilledTonalIconButton(
            onClick = { navigateWithAutoSave(entry.index + 1) },
            enabled = canGoNext && activeError == null,
            modifier = Modifier.size(40.dp).testTag("gpu_sheet_next_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.KeyboardArrowRight,
              contentDescription = "Next level",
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
              Text("Reset")
            }
          }
        }
      }

      Surface(
        color =
          if (syncEnabled) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
          },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Sync Levels",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color =
                if (syncEnabled) {
                  MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
              text = if (syncEnabled) "Shift other levels proportionally" else "Edit this level only",
              style = MaterialTheme.typography.bodySmall,
              color =
                if (syncEnabled) {
                  MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
          }
          Switch(
            checked = syncEnabled,
            onCheckedChange = { syncEnabled = it },
            modifier = Modifier.testTag("gpu_sync_switch"),
          )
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
              val nextKhz = (curKhz + deltaMhz * 1000L).coerceIn(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ, OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)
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
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(voltMvText) ?: entry.volt
              val next10uV = (cur10uV + delta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
              voltMvText = Formatters.formatMvValue(next10uV)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      OutlinedTextField(
        value = vsramMvText,
        onValueChange = {
          vsramMvText = sanitizeDecimalInput(it)
          submitError = null
        },
        label = { Text("VSRAM (mV)") },
        suffix = { Text("mV") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_vsram_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(vsramMvText) ?: entry.vsram
              val next10uV = (cur10uV + delta10uV).coerceIn(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV, OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)
              vsramMvText = Formatters.formatMvValue(next10uV)
              submitError = null
            },
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      AnimatedVisibility(
        visible = activeError != null,
        enter = fadeIn(tween(durationMillis = 150)),
        exit = fadeOut(tween(durationMillis = 120)),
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
        enter = fadeIn(tween(durationMillis = 150)),
        exit = fadeOut(tween(durationMillis = 120)),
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
              parsedVsram10uV != null,
          onClick = {
            if (parsedFreqKhz != null && parsedVolt10uV != null && parsedVsram10uV != null) {
              val err =
                onSave(
                  parsedFreqKhz,
                  parsedVolt10uV,
                  parsedVsram10uV,
                  resolvedPosdiv,
                  resolvedVaging,
                  syncEnabled,
                )
              if (err == null) onDismiss() else submitError = err
            }
          },
          modifier = Modifier.weight(1f).testTag("apply_gpu_edit_button"),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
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
