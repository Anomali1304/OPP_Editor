package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import opp.editor.mt6789.R
import opp.editor.mt6789.data.FlashExecutionResult
import opp.editor.mt6789.data.RebootTarget
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.TargetFileType
import opp.editor.mt6789.viewmodel.ErrorBannerState

@Composable
fun ExportWarningDialog(
  suggestedFilename: String,
  targetType: TargetFileType,
  modifiedRows: Int,
  warnings: List<String> = emptyList(),
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Save,
        contentDescription = "Export",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text(stringResource(R.string.dialog_export_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.dialog_export_body),
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Output: $suggestedFilename",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (targetType == TargetFileType.MCUPM_IMG) {
                  "Patches $modifiedRows edited OPP(s) and top-frequency mirrors while keeping the exact binary size. Recomputes the cert1 SHA-256 hash."
                } else {
                  "Patches $modifiedRows edited OPP(s) while keeping the exact binary size."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (targetType == TargetFileType.MCUPM_IMG) {
              Text(
                text =
                  "RSA signature cannot be regenerated — the patched image only boots with verification disabled (vbmeta disabled).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              Text(
                text =
                  "Some kernel driver tables or regulator limits may still override values at boot.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        if (warnings.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Text(
                text = "Active warnings (${warnings.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              warnings.take(5).forEach { w ->
                Text(
                  text = "• $w",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
              if (warnings.size > 5) {
                Text(
                  text = "+${warnings.size - 5} more warning(s)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("confirm_export_warning_button"),
      ) {
        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Export")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_export_warning_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun FlashConfirmDialog(
  partition: FlashPartition,
  slotTarget: FlashSlotTarget,
  activeSlotDisplay: String,
  sourceName: String,
  backupEnabled: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val slotSummary =
    when (slotTarget) {
      FlashSlotTarget.ACTIVE_ONLY -> "Active Slot ($activeSlotDisplay)"
      FlashSlotTarget.BOTH_SLOTS -> "Both Slots (Slot A & B)"
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.FlashOn,
        contentDescription = "Flash Confirmation",
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text("Confirm Flash ${partition.displayName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "This image will be written directly to the device partition using root access:",
          style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Partition: ${partition.partitionName}",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Source: $sourceName",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              text = "Target: $slotSummary",
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              text =
                if (backupEnabled) {
                  "Backup: ${RootFlasher.BACKUP_DIR_PATH}"
                } else {
                  "Backup: Disabled (flash without backup)"
                },
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        Surface(
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Make sure this image matches your MT6789 device. Flashing an incompatible image may cause a bootloop.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        modifier = Modifier.testTag("confirm_flash_execute_button"),
      ) {
        Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Start Flash")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_flash_execute_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun RebootAfterFlashDialog(
  result: FlashExecutionResult,
  onRebootNow: () -> Unit,
  onLater: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onLater,
    icon = {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = "Flash Complete",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(32.dp),
      )
    },
    title = { Text("Flash Complete") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            "Partition ${result.partition.partitionName} was flashed to ${result.flashedSlots.joinToString(", ")}.",
          style = MaterialTheme.typography.bodyMedium,
        )
        if (result.backupFiles.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "Saved backups:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.SemiBold,
              )
              result.backupFiles.forEach { path ->
                Text(
                  text = "• $path",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
        }
        Text(
          text = "Would you like to reboot your device now to apply the changes, or later?",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onLater,
          modifier = Modifier.testTag("flash_reboot_later_button"),
        ) {
          Text("Later")
        }
        Button(
          onClick = onRebootNow,
          modifier = Modifier.testTag("flash_reboot_now_button"),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Reboot Now")
        }
      }
    },
  )
}

@Composable
fun ResetConfirmDialog(
  modifiedCount: Int,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Restore,
        contentDescription = "Reset",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Reset to original?") },
    text = {
      Text(
        "Restore all $modifiedCount edited OPP(s) back to the original file values.",
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("confirm_reset_button"),
      ) {
        Text("Reset")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_reset_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun QuickValueEditDialog(
  title: String,
  subtitle: String,
  initialValue: String,
  unit: String,
  quickDeltas: List<Pair<Double, String>> = emptyList(),
  isDecimal: Boolean = false,
  stepNote: String? = null,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var textState by remember(initialValue) {
    mutableStateOf(
      TextFieldValue(
        text = initialValue,
        selection = TextRange(0, initialValue.length),
      ),
    )
  }
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    focusRequester.requestFocus()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.Tune,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(28.dp),
      )
    },
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = textState,
          onValueChange = { next ->
            val sanitized =
              if (isDecimal) {
                sanitizeDecimal(next.text)
              } else {
                next.text.filter { it.isDigit() }
              }
            textState = next.copy(text = sanitized)
          },
          label = { Text(title) },
          suffix = { Text(unit) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number,
            ),
          modifier =
            Modifier
              .fillMaxWidth()
              .focusRequester(focusRequester)
              .testTag("quick_edit_input"),
        )

        if (quickDeltas.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            quickDeltas.forEach { (delta, label) ->
              FilledTonalButton(
                onClick = {
                  val cur = textState.text.toDoubleOrNull() ?: initialValue.toDoubleOrNull() ?: 0.0
                  val next = (cur + delta).coerceAtLeast(0.0)
                  val nextText =
                    if (isDecimal) {
                      String.format(java.util.Locale.US, "%.2f", next).trimEnd('0').trimEnd('.')
                    } else {
                      next.toLong().toString()
                    }
                  textState = TextFieldValue(nextText, TextRange(nextText.length))
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(36.dp),
              ) {
                Text(label, style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }

        if (stepNote != null) {
          Text(
            text = stepNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (textState.text.isNotBlank()) {
            onConfirm(textState.text)
          }
        },
        modifier = Modifier.testTag("quick_edit_confirm_button"),
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("quick_edit_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

private fun sanitizeDecimal(raw: String): String {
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

@Composable
fun ErrorAlertDialog(
  error: ErrorBannerState,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = "Error",
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text(error.title) },
    text = {
      Text(
        text = error.detail,
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("dismiss_error_button"),
      ) {
        Text("OK")
      }
    },
  )
}

@Composable
fun ExitConfirmDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.WarningAmber,
        contentDescription = "Exit confirmation",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text("Exit OPP Editor?") },
    text = {
      Text(
        text = "Are you sure you want to exit the application?",
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("confirm_exit_button"),
      ) {
        Text("Exit")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_exit_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun PowerRebootConfirmDialog(
  target: RebootTarget,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.RestartAlt,
        contentDescription = target.dialogTitle,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text(target.dialogTitle) },
    text = {
      Text(
        text = target.dialogBody,
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("confirm_power_reboot_button"),
      ) {
        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(target.buttonLabel)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("cancel_power_reboot_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun RebootVariantsDialog(
  onSelectTarget: (RebootTarget) -> Unit,
  onDismiss: () -> Unit,
) {
  val visibleState = remember { MutableTransitionState(false) }
  val scope = rememberCoroutineScope()
  var closing by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    visibleState.targetState = true
  }

  fun dismissWithAnimation(afterHide: () -> Unit) {
    if (closing) return
    closing = true
    scope.launch {
      visibleState.targetState = false
      snapshotFlow { visibleState.isIdle && !visibleState.currentState }.first { it }
      afterHide()
    }
  }

  Dialog(
    onDismissRequest = { dismissWithAnimation(onDismiss) },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    AnimatedVisibility(
      visibleState = visibleState,
      enter =
        fadeIn(animationSpec = tween(durationMillis = 200)) +
          scaleIn(
            initialScale = 0.86f,
            animationSpec =
              spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
              ),
          ) +
          slideInVertically(
            initialOffsetY = { it / 8 },
            animationSpec =
              spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
              ),
          ),
      exit =
        fadeOut(animationSpec = tween(durationMillis = 140)) +
          scaleOut(targetScale = 0.90f, animationSpec = tween(durationMillis = 140)) +
          slideOutVertically(
            targetOffsetY = { it / 12 },
            animationSpec = tween(durationMillis = 140),
          ),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        modifier =
          Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .testTag("reboot_variants_popup"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(bottom = 4.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = CircleShape,
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.PowerSettingsNew,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            Column {
              Text(
                text = "Power Options",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "Select reboot target",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          RebootVariantOptionRow(
            title = RebootTarget.SYSTEM.buttonLabel,
            subtitle = "Restart Android normally",
            icon = Icons.Rounded.RestartAlt,
            badgeBg = MaterialTheme.colorScheme.primaryContainer,
            badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
            testTag = "flasher_reboot_system_button",
            onClick = { dismissWithAnimation { onSelectTarget(RebootTarget.SYSTEM) } },
          )

          RebootVariantOptionRow(
            title = RebootTarget.RECOVERY.buttonLabel,
            subtitle = "Boot into recovery mode",
            icon = Icons.Rounded.Build,
            badgeBg = MaterialTheme.colorScheme.secondaryContainer,
            badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
            testTag = "flasher_reboot_recovery_button",
            onClick = { dismissWithAnimation { onSelectTarget(RebootTarget.RECOVERY) } },
          )

          RebootVariantOptionRow(
            title = RebootTarget.BOOTLOADER.buttonLabel,
            subtitle = "Boot into fastboot / bootloader",
            icon = Icons.Rounded.DeveloperMode,
            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
            testTag = "flasher_reboot_bootloader_button",
            onClick = { dismissWithAnimation { onSelectTarget(RebootTarget.BOOTLOADER) } },
          )

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
              onClick = { dismissWithAnimation(onDismiss) },
              modifier = Modifier.testTag("reboot_variants_cancel_button"),
            ) {
              Text("Cancel")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RebootVariantOptionRow(
  title: String,
  subtitle: String,
  icon: ImageVector,
  badgeBg: Color,
  badgeFg: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        color = badgeBg,
        shape = CircleShape,
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = badgeFg,
            modifier = Modifier.size(19.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}
