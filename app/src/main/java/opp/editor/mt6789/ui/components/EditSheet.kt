package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.horizontalScroll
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
import opp.editor.mt6789.binary.ValidationResult
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.ui.theme.AppMonoFont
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
  val rawVolt10uV = Formatters.parseMvTo10uV(voltMvText)?.toInt()
  val parsedVolt10uV = rawVolt10uV?.let { OppValidator.roundVoltStep(it) }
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

      SheetToggleSurface(
        title = "Sync Levels",
        subtitle = if (syncEnabled) "Shift other levels proportionally" else "Edit this level only",
        checked = syncEnabled,
        onCheckedChange = { syncEnabled = it },
        testTag = "cpu_sync_switch",
      )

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
        supportingText =
          if (rawVolt10uV != null && parsedVolt10uV != null && rawVolt10uV != parsedVolt10uV) {
            { Text("Rounds to ${Formatters.formatMv(parsedVolt10uV)} (6.25 mV step)") }
          } else {
            null
          },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("cpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(voltMvText) ?: entry.volt.toLong()
              val next10uV =
                OppValidator.roundVoltStep((cur10uV + delta10uV).coerceIn(625L, maxVolt.toLong()))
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

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "Offset ${Formatters.formatHexOffset(entry.fileOffset)} · posdiv $resolvedPosdiv",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text =
              "Power (RO): ${Formatters.formatHex32(entry.pwrA)} · ${Formatters.formatHex32(entry.pwrB)}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
  var posdivText by remember(entry.index) {
    mutableStateOf(entry.posdiv.toString())
  }
  var vagingMvText by remember(entry.index) {
    mutableStateOf(Formatters.formatMvValue(entry.vaging))
  }
  var syncEnabled by remember(entry.index) { mutableStateOf(false) }
  var autoVsram by remember(entry.index) { mutableStateOf(true) }
  var enterVoltAsEffective by remember(entry.index) { mutableStateOf(false) }
  var submitError by remember(entry.index) { mutableStateOf<String?>(null) }

  val parsedFreqKhz = Formatters.parseMhzToKhz(freqMhzText)
  val parsedPosdiv = posdivText.toLongOrNull()
  val parsedVaging10uV = Formatters.parseMvTo10uV(vagingMvText)

  val rawTypedVolt10uV = Formatters.parseMvTo10uV(voltMvText)
  val roundedTypedVolt10uV = rawTypedVolt10uV?.let { OppValidator.roundVoltStep(it) }
  val storedVolt10uV =
    if (roundedTypedVolt10uV != null && parsedVaging10uV != null) {
      if (enterVoltAsEffective) {
        OppValidator.roundVoltStep(roundedTypedVolt10uV + parsedVaging10uV)
      } else {
        roundedTypedVolt10uV
      }
    } else {
      null
    }

  val rawVsram10uV = Formatters.parseMvTo10uV(vsramMvText)
  val parsedVsram10uV = rawVsram10uV?.let { OppValidator.roundVoltStep(it) }

  fun syncAutoVsramForStoredVolt(nextStoredVolt: Long) {
    if (autoVsram) {
      vsramMvText = Formatters.formatMvValue(maxOf(nextStoredVolt, 75_000L))
    }
  }

  val liveValidationResult =
    if (
      parsedFreqKhz == null ||
        storedVolt10uV == null ||
        parsedVsram10uV == null ||
        parsedPosdiv == null ||
        parsedVaging10uV == null
    ) {
      ValidationResult(
        false,
        "Enter valid Frequency, Voltage, VSRAM, posdiv, and vaging values.",
      )
    } else if (syncEnabled) {
      if (parsedFreqKhz !in OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ..OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ) {
        ValidationResult(
          false,
          "Frequency is outside range (${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ)}–${Formatters.formatKhzToMhz(OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ)}).",
        )
      } else if (storedVolt10uV !in OppValidator.GPU_CUSTOM_MIN_VOLT_10UV..OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        ValidationResult(
          false,
          "Voltage is outside range (${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}).",
        )
      } else if (parsedVsram10uV !in OppValidator.GPU_CUSTOM_MIN_VOLT_10UV..OppValidator.GPU_CUSTOM_MAX_VOLT_10UV) {
        ValidationResult(
          false,
          "VSRAM is outside range (${Formatters.formatMv(OppValidator.GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(OppValidator.GPU_CUSTOM_MAX_VOLT_10UV)}).",
        )
      } else {
        ValidationResult(
          isValid = true,
          warnings =
            OppValidator.collectGpuWarnings(
              freqKhz = parsedFreqKhz,
              volt = storedVolt10uV,
              vsram = parsedVsram10uV,
              nextRowVolt = entries.getOrNull(entry.index + 1)?.volt,
            ),
        )
      }
    } else {
      OppValidator.validateGpuEdit(
        entries = entries,
        index = entry.index,
        freqKhz = parsedFreqKhz,
        volt = storedVolt10uV,
        vsram = parsedVsram10uV,
        posdiv = parsedPosdiv,
        vaging = parsedVaging10uV,
        power = entry.origPower,
      )
    }

  val activeError = submitError ?: liveValidationResult.errorMessage
  val liveWarnings = if (activeError == null) liveValidationResult.warnings else emptyList()

  val hasPendingChanges =
    (parsedFreqKhz != null && parsedFreqKhz != entry.freqKhz) ||
      (storedVolt10uV != null && storedVolt10uV != entry.volt) ||
      (parsedVsram10uV != null && parsedVsram10uV != entry.vsram) ||
      (parsedPosdiv != null && parsedPosdiv != entry.posdiv) ||
      (parsedVaging10uV != null && parsedVaging10uV != entry.vaging)

  fun navigateWithAutoSave(targetIndex: Int) {
    if (
      hasPendingChanges &&
        parsedFreqKhz != null &&
        storedVolt10uV != null &&
        parsedVsram10uV != null &&
        parsedPosdiv != null &&
        parsedVaging10uV != null
    ) {
      val err =
        onSave(
          parsedFreqKhz,
          storedVolt10uV,
          parsedVsram10uV,
          parsedPosdiv,
          parsedVaging10uV,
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
      verticalArrangement = Arrangement.spacedBy(12.dp),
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

      SheetToggleSurface(
        title = "Sync Levels",
        subtitle = if (syncEnabled) "Shift other levels proportionally" else "Edit this level only",
        checked = syncEnabled,
        onCheckedChange = { syncEnabled = it },
        testTag = "gpu_sync_switch",
      )

      SheetToggleSurface(
        title = "Auto vsram",
        subtitle = "Set VSRAM = max(volt, 750 mV) when volt changes",
        checked = autoVsram,
        onCheckedChange = { checked ->
          autoVsram = checked
          if (checked && storedVolt10uV != null) {
            vsramMvText = Formatters.formatMvValue(maxOf(storedVolt10uV, 75_000L))
          }
        },
        testTag = "gpu_auto_vsram_switch",
      )

      SheetToggleSurface(
        title = "Enter volt as effective",
        subtitle = "Stored volt = typed + vaging",
        checked = enterVoltAsEffective,
        onCheckedChange = { nextEffective ->
          val vaging = parsedVaging10uV ?: entry.vaging
          val curTyped = Formatters.parseMvTo10uV(voltMvText)
          if (curTyped != null) {
            val converted =
              if (nextEffective) {
                (curTyped - vaging).coerceAtLeast(0L)
              } else {
                curTyped + vaging
              }
            voltMvText = Formatters.formatMvValue(converted)
          }
          enterVoltAsEffective = nextEffective
        },
        testTag = "gpu_effective_volt_switch",
      )

      OutlinedTextField(
        value = freqMhzText,
        onValueChange = {
          freqMhzText = sanitizeDecimalInput(it)
          submitError = null
        },
        label = { Text("Frequency (MHz)") },
        suffix = { Text("MHz") },
        supportingText = parsedFreqKhz?.let { { Text("$it kHz") } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_freq_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-50, -25, 25, 50).forEach { deltaMhz ->
          FilledTonalButton(
            onClick = {
              val curKhz = Formatters.parseMhzToKhz(freqMhzText) ?: entry.freqKhz
              val nextKhz =
                (curKhz + deltaMhz * 1000L).coerceIn(
                  OppValidator.GPU_CUSTOM_MIN_FREQ_KHZ,
                  OppValidator.GPU_CUSTOM_MAX_FREQ_KHZ,
                )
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
        onValueChange = { nextText ->
          voltMvText = sanitizeDecimalInput(nextText)
          submitError = null
          val nextRaw = Formatters.parseMvTo10uV(voltMvText)?.let { OppValidator.roundVoltStep(it) }
          val vaging = parsedVaging10uV ?: entry.vaging
          if (nextRaw != null) {
            val nextStored = if (enterVoltAsEffective) nextRaw + vaging else nextRaw
            syncAutoVsramForStoredVolt(nextStored)
          }
        },
        label = { Text(if (enterVoltAsEffective) "Effective Voltage (mV)" else "Voltage (mV)") },
        suffix = { Text("mV") },
        supportingText =
          when {
            rawTypedVolt10uV != null && roundedTypedVolt10uV != null && rawTypedVolt10uV != roundedTypedVolt10uV -> {
              { Text("Rounds to ${Formatters.formatMv(roundedTypedVolt10uV)} (6.25 mV step)") }
            }
            enterVoltAsEffective && storedVolt10uV != null -> {
              { Text("Stored volt: ${Formatters.formatMv(storedVolt10uV)}") }
            }
            else -> null
          },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_volt_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val vaging = parsedVaging10uV ?: entry.vaging
              val curTyped = Formatters.parseMvTo10uV(voltMvText)
                ?: if (enterVoltAsEffective) (entry.volt - vaging).coerceAtLeast(0L) else entry.volt
              val minTyped =
                if (enterVoltAsEffective) {
                  (OppValidator.GPU_CUSTOM_MIN_VOLT_10UV - vaging).coerceAtLeast(0L)
                } else {
                  OppValidator.GPU_CUSTOM_MIN_VOLT_10UV
                }
              val maxTyped =
                if (enterVoltAsEffective) {
                  OppValidator.GPU_CUSTOM_MAX_VOLT_10UV - vaging
                } else {
                  OppValidator.GPU_CUSTOM_MAX_VOLT_10UV
                }
              val nextTyped = OppValidator.roundVoltStep((curTyped + delta10uV).coerceIn(minTyped, maxTyped))
              voltMvText = Formatters.formatMvValue(nextTyped)
              val nextStored = if (enterVoltAsEffective) nextTyped + vaging else nextTyped
              syncAutoVsramForStoredVolt(nextStored)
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
        supportingText =
          if (rawVsram10uV != null && parsedVsram10uV != null && rawVsram10uV != parsedVsram10uV) {
            { Text("Rounds to ${Formatters.formatMv(parsedVsram10uV)} (6.25 mV step)") }
          } else {
            null
          },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("gpu_vsram_input"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(-1250L to "-12.5", -625L to "-6.25", 625L to "+6.25", 1250L to "+12.5").forEach { (delta10uV, label) ->
          FilledTonalButton(
            onClick = {
              val cur10uV = Formatters.parseMvTo10uV(vsramMvText) ?: entry.vsram
              val next10uV =
                OppValidator.roundVoltStep(
                  (cur10uV + delta10uV).coerceIn(
                    OppValidator.GPU_CUSTOM_MIN_VOLT_10UV,
                    OppValidator.GPU_CUSTOM_MAX_VOLT_10UV,
                  ),
                )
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

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = posdivText,
          onValueChange = {
            posdivText = it.filter { ch -> ch.isDigit() }
            submitError = null
          },
          label = { Text("posdiv") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("gpu_posdiv_input"),
        )
        OutlinedTextField(
          value = vagingMvText,
          onValueChange = { nextText ->
            vagingMvText = sanitizeDecimalInput(nextText)
            submitError = null
            if (enterVoltAsEffective) {
              val nextVaging = Formatters.parseMvTo10uV(vagingMvText)
              val curTyped = roundedTypedVolt10uV
              if (nextVaging != null && curTyped != null) {
                syncAutoVsramForStoredVolt(curTyped + nextVaging)
              }
            }
          },
          label = { Text("vaging (mV)") },
          suffix = { Text("mV") },
          supportingText = parsedVaging10uV?.let { { Text("Raw: $it") } },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.weight(1.3f).testTag("gpu_vaging_input"),
        )
      }

      val previewVolt = storedVolt10uV ?: entry.volt
      val previewVaging = parsedVaging10uV ?: entry.vaging
      val previewEffVolt = previewVolt - previewVaging
      val previewEffVsram = maxOf(previewEffVolt, 75_000L)
      val rawHexBefore =
        Formatters.formatGpuRawHex(
          entry.origFreqKhz,
          entry.origVolt,
          entry.origVsram,
          entry.origPosdiv,
          entry.origVaging,
          entry.origPower,
        )
      val rawHexAfter =
        Formatters.formatGpuRawHex(
          parsedFreqKhz ?: entry.freqKhz,
          previewVolt,
          parsedVsram10uV ?: entry.vsram,
          parsedPosdiv ?: entry.posdiv,
          previewVaging,
          entry.origPower,
        )

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "Effective: ${Formatters.formatMv(previewEffVolt)} · Effective VSRAM: ${Formatters.formatMv(previewEffVsram)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Applied by the driver at init only when g_aging_enable != 0.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Offset ${Formatters.formatHexOffset(entry.fileOffset)} · Power (RO): ${entry.origPower}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Text(
              text = "Before: $rawHexBefore",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
            Text(
              text = "After : $rawHexAfter",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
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
              storedVolt10uV != null &&
              parsedVsram10uV != null &&
              parsedPosdiv != null &&
              parsedVaging10uV != null,
          onClick = {
            if (
              parsedFreqKhz != null &&
                storedVolt10uV != null &&
                parsedVsram10uV != null &&
                parsedPosdiv != null &&
                parsedVaging10uV != null
            ) {
              val err =
                onSave(
                  parsedFreqKhz,
                  storedVolt10uV,
                  parsedVsram10uV,
                  parsedPosdiv,
                  parsedVaging10uV,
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

@Composable
private fun SheetToggleSurface(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Surface(
    color =
      if (checked) {
        MaterialTheme.colorScheme.secondaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
        onCheckedChange = onCheckedChange,
        modifier = Modifier.testTag(testTag),
      )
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
