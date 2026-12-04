package opp.editor.mt6789.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.R
import opp.editor.mt6789.data.FlashExecutionResult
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
                  "Patches $modifiedRows edited level(s) and top-frequency mirrors while keeping the exact binary size. Recomputes the cert1 SHA-256 hash."
                } else {
                  "Patches $modifiedRows edited level(s) while keeping the exact binary size."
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
        "Restore all $modifiedCount edited level(s) back to the original file values.",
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
