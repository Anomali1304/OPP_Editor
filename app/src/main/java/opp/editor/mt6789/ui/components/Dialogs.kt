

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import opp.editor.mt6789.model.TargetFileType

@Composable
fun FlashDialog(
  targetType: TargetFileType,
  selectedSlot: String,
  backupEnabled: Boolean,
  warnings: List<String> = emptyList(),
  onSlotChange: (String) -> Unit,
  onBackupChange: (Boolean) -> Unit,
  onFlashConfirm: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val isMcupm = targetType == TargetFileType.MCUPM_IMG

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.FlashOn,
        contentDescription = "Flash",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(30.dp),
      )
    },
    title = { Text(if (isMcupm) "Flash MCUPM Partition" else "Flash vendor_dlkm Module") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = if (isMcupm)
            "Select target slot for mcupm partition. Slot A/B flashing is fully supported."
          else
            "vendor_dlkm module can only be flashed on currently active slot for safety.",
          style = MaterialTheme.typography.bodyMedium,
        )

        // Slot selection
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Target Slot",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
          if (isMcupm) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = selectedSlot == "both", role = Role.RadioButton) { onSlotChange("both") }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selectedSlot == "both", onClick = { onSlotChange("both") })
              Spacer(Modifier.width(8.dp))
              Text("Both Slots (A & B)", style = MaterialTheme.typography.bodyMedium)
            }
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .toggleable(value = selectedSlot == "current", role = Role.RadioButton) { onSlotChange("current") }
              .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = selectedSlot == "current", onClick = { onSlotChange("current") })
            Spacer(Modifier.width(8.dp))
            Text("Active Slot Only", style = MaterialTheme.typography.bodyMedium)
          }
          if (isMcupm) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = selectedSlot == "a", role = Role.RadioButton) { onSlotChange("a") }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selectedSlot == "a", onClick = { onSlotChange("a") })
              Spacer(Modifier.width(8.dp))
              Text("Slot A Only", style = MaterialTheme.typography.bodyMedium)
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = selectedSlot == "b", role = Role.RadioButton) { onSlotChange("b") }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selectedSlot == "b", onClick = { onSlotChange("b") })
              Spacer(Modifier.width(8.dp))
              Text("Slot B Only", style = MaterialTheme.typography.bodyMedium)
            }
          }
        }

        // Backup option
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .toggleable(value = backupEnabled, role = Role.Checkbox) { onBackupChange(it) }
              .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(checked = backupEnabled, onCheckedChange = null)
            Spacer(Modifier.width(10.dp))
            Column {
              Text("Create backup before flashing", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
              Text("Saves stock partition copy to internal storage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }

        if (warnings.isNotEmpty()) {
          Text(
            text = "⚠️ ${warnings.size} validation warning(s) detected. Flashing with extreme values may cause bootloops.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { onFlashConfirm(false) },
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
          ) {
            Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Flash (No Reboot)")
          }
          Button(
            onClick = { onFlashConfirm(true) },
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Flash & Reboot")
          }
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
