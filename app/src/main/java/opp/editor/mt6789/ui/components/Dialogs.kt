package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
        modifier = Modifier.size(28.dp),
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
        modifier = Modifier.size(28.dp),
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
  visible: Boolean,
  result: FlashExecutionResult,
  onRebootNow: () -> Unit,
  onLater: () -> Unit,
  onExitFinished: () -> Unit,
) {
  AnimatedModalShell(
    visible = visible,
    onDismissRequest = onLater,
    onExitFinished = onExitFinished,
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
          .fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Flash Complete",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          Column {
            Text(
              text = "Flash Complete",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "${result.partition.partitionName} → ${result.flashedSlots.joinToString(", ")}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (result.backupFiles.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Original partition backed up to OPP_Editor_Backup.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
          }
        }

        Text(
          text = "Restart your device now to apply the new partition image, or reboot later.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
          TextButton(
            onClick = onLater,
            modifier = Modifier.testTag("flash_reboot_later_button"),
          ) {
            Text("Later")
          }
          Button(
            onClick = onRebootNow,
            shape = CircleShape,
            modifier = Modifier.testTag("flash_reboot_now_button"),
          ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Reboot Now")
          }
        }
      }
    }
  }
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
        modifier = Modifier.size(28.dp),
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
  originalValueLabel: String? = null,
  resetLabel: String = "Reset",
  onReset: (() -> String?)? = null,
  validateInput: (String) -> String? = { null },
  onConfirm: (String) -> String?,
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
  var submitError by remember(initialValue) { mutableStateOf<String?>(null) }
  val focusRequester = remember { FocusRequester() }

  val liveWarning =
    if (textState.text.isBlank()) {
      null
    } else {
      validateInput(textState.text)
    }
  val activeWarning = submitError ?: liveWarning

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
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            submitError = null
          },
          label = { Text(title) },
          suffix = { Text(unit) },
          isError = activeWarning != null,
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
                  submitError = null
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
              ) {
                Text(label, style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }

        AnimatedVisibility(
          visible = activeWarning != null,
          enter = fadeIn(tween(durationMillis = 140)),
          exit = fadeOut(tween(durationMillis = 120)),
        ) {
          if (activeWarning != null) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("quick_edit_limit_warning"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = activeWarning,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }

        if (onReset != null) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Modified",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  fontWeight = FontWeight.SemiBold,
                )
                if (originalValueLabel != null) {
                  Text(
                    text = "Default: $originalValueLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                  )
                }
              }
              FilledTonalButton(
                onClick = {
                  val err = onReset()
                  if (err != null) {
                    submitError = err
                  } else {
                    onDismiss()
                  }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp).testTag("quick_edit_reset_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SettingsBackupRestore,
                  contentDescription = resetLabel,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(resetLabel, style = MaterialTheme.typography.labelMedium)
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
        enabled = textState.text.isNotBlank() && liveWarning == null,
        onClick = {
          if (textState.text.isNotBlank()) {
            val err = onConfirm(textState.text)
            if (err != null) {
              submitError = err
            } else {
              onDismiss()
            }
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
        modifier = Modifier.size(28.dp),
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
        modifier = Modifier.size(28.dp),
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
fun PowerRebootHostDialog(
  showOptions: Boolean,
  pendingTarget: RebootTarget?,
  onSelectTarget: (RebootTarget) -> Unit,
  onConfirmReboot: () -> Unit,
  onDismissConfirm: () -> Unit,
  onDismissOptions: () -> Unit,
  onExitFinished: () -> Unit,
) {
  val isVisible = showOptions || pendingTarget != null
  var stableDisplayTarget by remember { mutableStateOf(pendingTarget) }
  if (pendingTarget != null) {
    stableDisplayTarget = pendingTarget
  } else if (showOptions) {
    stableDisplayTarget = null
  }

  AnimatedModalShell(
    visible = isVisible,
    onDismissRequest = {
      if (pendingTarget != null) {
        onDismissConfirm()
      } else {
        onDismissOptions()
      }
    },
    onExitFinished = onExitFinished,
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
      AnimatedContent(
        targetState = stableDisplayTarget,
        transitionSpec = {
          val spec = spring<androidx.compose.ui.unit.IntOffset>(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow,
          )
          if (targetState != null) {
            (fadeIn(tween(200, delayMillis = 40)) +
              slideInHorizontally(spec) { it / 5 } +
              scaleIn(tween(200), initialScale = 0.96f))
              .togetherWith(
                fadeOut(tween(130)) +
                  slideOutHorizontally(tween(150)) { -it / 6 },
              )
          } else {
            (fadeIn(tween(200, delayMillis = 40)) +
              slideInHorizontally(spec) { -it / 5 } +
              scaleIn(tween(200), initialScale = 0.96f))
              .togetherWith(
                fadeOut(tween(130)) +
                  slideOutHorizontally(tween(150)) { it / 5 },
              )
          }.using(
            SizeTransform(
              clip = false,
              sizeAnimationSpec = { _, _ ->
                spring(
                  dampingRatio = 0.84f,
                  stiffness = Spring.StiffnessMediumLow,
                )
              },
            ),
          )
        },
        label = "power_reboot_step_morph",
      ) { target ->
        if (target == null) {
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

            StaggeredRebootRow(delayMillis = 0) {
              RebootVariantOptionRow(
                title = RebootTarget.SYSTEM.buttonLabel,
                subtitle = "Restart Android normally",
                icon = Icons.Rounded.RestartAlt,
                badgeBg = MaterialTheme.colorScheme.primaryContainer,
                badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
                testTag = "flasher_reboot_system_button",
                onClick = { onSelectTarget(RebootTarget.SYSTEM) },
              )
            }

            StaggeredRebootRow(delayMillis = 35) {
              RebootVariantOptionRow(
                title = RebootTarget.RECOVERY.buttonLabel,
                subtitle = "Boot into recovery mode",
                icon = Icons.Rounded.Build,
                badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                badgeFg = MaterialTheme.colorScheme.onSecondaryContainer,
                testTag = "flasher_reboot_recovery_button",
                onClick = { onSelectTarget(RebootTarget.RECOVERY) },
              )
            }

            StaggeredRebootRow(delayMillis = 70) {
              RebootVariantOptionRow(
                title = RebootTarget.BOOTLOADER.buttonLabel,
                subtitle = "Boot into fastboot / bootloader",
                icon = Icons.Rounded.DeveloperMode,
                badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
                testTag = "flasher_reboot_bootloader_button",
                onClick = { onSelectTarget(RebootTarget.BOOTLOADER) },
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
              horizontalArrangement = Arrangement.End,
            ) {
              TextButton(
                onClick = onDismissOptions,
                modifier = Modifier.testTag("reboot_variants_cancel_button"),
              ) {
                Text("Cancel")
              }
            }
          }
        } else {
          val (icon, badgeBg, badgeFg) =
            when (target) {
              RebootTarget.SYSTEM ->
                Triple(
                  Icons.Rounded.RestartAlt,
                  MaterialTheme.colorScheme.primaryContainer,
                  MaterialTheme.colorScheme.onPrimaryContainer,
                )
              RebootTarget.RECOVERY ->
                Triple(
                  Icons.Rounded.Build,
                  MaterialTheme.colorScheme.secondaryContainer,
                  MaterialTheme.colorScheme.onSecondaryContainer,
                )
              RebootTarget.BOOTLOADER ->
                Triple(
                  Icons.Rounded.DeveloperMode,
                  MaterialTheme.colorScheme.tertiaryContainer,
                  MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

          Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                color = badgeBg,
                shape = CircleShape,
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = icon,
                    contentDescription = target.dialogTitle,
                    tint = badgeFg,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
              Text(
                text = target.dialogTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }

            Text(
              text = target.dialogBody,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
              TextButton(
                onClick = onDismissConfirm,
                modifier = Modifier.testTag("cancel_power_reboot_button"),
              ) {
                Text("Cancel")
              }
              Button(
                onClick = onConfirmReboot,
                shape = CircleShape,
                modifier = Modifier.testTag("confirm_power_reboot_button"),
              ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(target.buttonLabel)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AnimatedModalShell(
  visible: Boolean,
  onDismissRequest: () -> Unit,
  onExitFinished: () -> Unit,
  content: @Composable () -> Unit,
) {
  val transitionState = remember { MutableTransitionState(false) }

  LaunchedEffect(visible) {
    transitionState.targetState = visible
    if (!visible) {
      snapshotFlow { transitionState.isIdle && !transitionState.currentState }.first { it }
      onExitFinished()
    }
  }

  val scrimAlpha by
    animateFloatAsState(
      targetValue = if (visible) 0.46f else 0f,
      animationSpec = tween(durationMillis = if (visible) 220 else 180),
      label = "modal_scrim_alpha",
    )

  Dialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    val view = LocalView.current
    SideEffect {
      (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
    }

    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = scrimAlpha))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismissRequest,
          ),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedVisibility(
        visibleState = transitionState,
        enter =
          fadeIn(animationSpec = tween(durationMillis = 220)) +
            scaleIn(
              initialScale = 0.85f,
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
                  dampingRatio = 0.76f,
                  stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        exit =
          fadeOut(animationSpec = tween(durationMillis = 170)) +
            scaleOut(targetScale = 0.87f, animationSpec = tween(durationMillis = 170)) +
            slideOutVertically(
              targetOffsetY = { it / 10 },
              animationSpec = tween(durationMillis = 170),
            ),
      ) {
        Box(
          modifier =
            Modifier.clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
        ) {
          content()
        }
      }
    }
  }
}

@Composable
private fun StaggeredRebootRow(
  delayMillis: Int,
  content: @Composable () -> Unit,
) {
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    if (delayMillis > 0) delay(delayMillis.toLong())
    shown = true
  }
  AnimatedVisibility(
    visible = shown,
    enter =
      fadeIn(tween(180)) +
        slideInVertically(
          initialOffsetY = { it / 4 },
          animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        ),
  ) {
    content()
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
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.97f else 1f,
      animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
      label = "reboot_option_press",
    )

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(18.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .testTag(testTag),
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
