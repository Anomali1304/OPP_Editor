package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.data.DeviceSlotInfo
import opp.editor.mt6789.data.FlashExecutionResult
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.model.BackupFileInfo
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashProgress
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.util.Formatters

@Composable
fun FlasherTabContent(
  deviceInfo: DeviceSlotInfo,
  isProbingDevice: Boolean,
  selectedPartition: FlashPartition,
  selectedSlotTarget: FlashSlotTarget,
  selectedImageName: String?,
  selectedImageSizeBytes: Long?,
  useEditorCpuDocument: Boolean,
  loadedCpuDoc: OppDocument.CpuMcupmDocument?,
  isFlashing: Boolean,
  flashProgress: FlashProgress?,
  lastFlashResult: FlashExecutionResult?,
  availableBackups: List<BackupFileInfo>,
  isLoadingBackups: Boolean,
  onProbeDevice: () -> Unit,
  onRefreshBackups: () -> Unit,
  onRestoreBackup: (BackupFileInfo) -> Unit,
  onSelectPartition: (FlashPartition) -> Unit,
  onSelectSlotTarget: (FlashSlotTarget) -> Unit,
  onPickImageFile: () -> Unit,
  onUseEditorCpuImage: () -> Unit,
  onRequestFlashWithBackup: () -> Unit,
  onRequestFlashWithoutBackup: () -> Unit,
  onRequestManualReboot: () -> Unit,
) {
  val hasValidSource =
    (selectedPartition == FlashPartition.MCUPM && useEditorCpuDocument && loadedCpuDoc != null) ||
      (selectedImageSizeBytes != null && selectedImageSizeBytes > 0L)

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        DeviceStatusStrip(
          deviceInfo = deviceInfo,
          isProbing = isProbingDevice,
          isFlashing = isFlashing,
          onRefresh = onProbeDevice,
        )
      }

      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(18.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "Target Partition",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              PartitionChoiceCard(
                title = "mcupm",
                subtitle = "Active / A & B",
                icon = Icons.Rounded.Memory,
                selected = selectedPartition == FlashPartition.MCUPM,
                enabled = !isFlashing,
                testTag = "flasher_partition_mcupm",
                onClick = { onSelectPartition(FlashPartition.MCUPM) },
                modifier = Modifier.weight(1f),
              )
              PartitionChoiceCard(
                title = "vendor_dlkm",
                subtitle = "Active slot",
                icon = Icons.Rounded.DeveloperBoard,
                selected = selectedPartition == FlashPartition.VENDOR_DLKM,
                enabled = !isFlashing,
                testTag = "flasher_partition_vendor_dlkm",
                onClick = { onSelectPartition(FlashPartition.VENDOR_DLKM) },
                modifier = Modifier.weight(1f),
              )
            }

            HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            Text(
              text = "Image File (${selectedPartition.partitionName})",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )

            Surface(
              color = MaterialTheme.colorScheme.surfaceContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                if (selectedPartition == FlashPartition.MCUPM && useEditorCpuDocument && loadedCpuDoc != null) {
                  Text(
                    text = "${loadedCpuDoc.fileName} (CPU Editor)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${Formatters.formatFileSize(loadedCpuDoc.originalBytes.size.toLong())} · ${loadedCpuDoc.visibleModifiedCount} edited row(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                } else if (selectedImageName != null && selectedImageSizeBytes != null) {
                  Text(
                    text = selectedImageName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = Formatters.formatFileSize(selectedImageSizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  Text(
                    text = "No image selected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text =
                      if (selectedPartition == FlashPartition.MCUPM) {
                        "Pick an mcupm.img file or use your edits from the CPU tab."
                      } else {
                        "Pick a vendor_dlkm.img file to flash."
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onPickImageFile,
                enabled = !isFlashing,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("flasher_pick_file_button"),
              ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Select File", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }

              if (selectedPartition == FlashPartition.MCUPM && loadedCpuDoc != null) {
                Button(
                  onClick = onUseEditorCpuImage,
                  enabled = !isFlashing && !useEditorCpuDocument,
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("flasher_use_editor_cpu_button"),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.secondaryContainer,
                      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                  Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("From Editor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }

      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(18.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Target Slot",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )

            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .heightIn(min = 48.dp)
                  .selectable(
                    selected = selectedSlotTarget == FlashSlotTarget.ACTIVE_ONLY,
                    enabled = !isFlashing,
                    role = Role.RadioButton,
                    onClick = { onSelectSlotTarget(FlashSlotTarget.ACTIVE_ONLY) },
                  )
                  .padding(horizontal = 4.dp, vertical = 4.dp)
                  .testTag("flasher_slot_active_radio"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selectedSlotTarget == FlashSlotTarget.ACTIVE_ONLY,
                onClick = null,
                enabled = !isFlashing,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = "Active slot (${deviceInfo.activeSlotDisplay})",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = "Flash only the currently booted slot",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            val dualSlotAllowed = selectedPartition.supportsBothSlots
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .heightIn(min = 48.dp)
                  .selectable(
                    selected = selectedSlotTarget == FlashSlotTarget.BOTH_SLOTS,
                    enabled = dualSlotAllowed && !isFlashing,
                    role = Role.RadioButton,
                    onClick = {
                      if (dualSlotAllowed) onSelectSlotTarget(FlashSlotTarget.BOTH_SLOTS)
                    },
                  )
                  .padding(horizontal = 4.dp, vertical = 4.dp)
                  .testTag("flasher_slot_both_radio"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selectedSlotTarget == FlashSlotTarget.BOTH_SLOTS,
                onClick = null,
                enabled = dualSlotAllowed && !isFlashing,
              )
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = "Both slots (Slot A & B)",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                  color =
                    if (dualSlotAllowed) {
                      MaterialTheme.colorScheme.onSurface
                    } else {
                      MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    },
                )
                Text(
                  text =
                    if (dualSlotAllowed) {
                      "Flash mcupm to both _a and _b slots"
                    } else {
                      "mcupm only"
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (dualSlotAllowed) {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                )
              }
            }
          }
        }
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          AnimatedVisibility(
            visible = isFlashing && flashProgress != null,
            enter = fadeIn(tween(durationMillis = 150)),
            exit = fadeOut(tween(durationMillis = 120)),
          ) {
            flashProgress?.let { prog ->
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("flasher_progress_card"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = prog.stage,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    if (prog.fraction != null) {
                      Text(
                        text = "${(prog.fraction * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                      )
                    }
                  }
                  if (prog.fraction != null) {
                    LinearProgressIndicator(
                      progress = { prog.fraction },
                      modifier = Modifier.fillMaxWidth(),
                    )
                  } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  }
                  Text(
                    text = prog.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                }
              }
            }
          }

          Button(
            onClick = onRequestFlashWithBackup,
            enabled = hasValidSource && !isFlashing,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("flasher_execute_with_backup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            if (isFlashing) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
              )
              Spacer(Modifier.width(10.dp))
              Text("Working on ${selectedPartition.partitionName}...")
            } else {
              Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Flash with Backup")
            }
          }

          OutlinedButton(
            onClick = onRequestFlashWithoutBackup,
            enabled = hasValidSource && !isFlashing,
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("flasher_execute_without_backup_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("Flash without Backup")
          }

          Text(
            text = "Backups are saved to ${RootFlasher.BACKUP_DIR_PATH}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
          )
        }
      }

      item {
        AnimatedVisibility(
          visible = lastFlashResult != null,
          enter = fadeIn(tween(durationMillis = 150)),
          exit = fadeOut(tween(durationMillis = 120)),
        ) {
          lastFlashResult?.let { result ->
            Card(
              colors =
                CardDefaults.cardColors(
                  containerColor =
                    if (result.success) {
                      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                      MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    },
                ),
              shape = RoundedCornerShape(18.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (result.success) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint =
                      if (result.success) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.error
                      },
                  )
                  Text(
                    text = if (result.success) "Flash Complete" else "Flash Failed",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }

                result.logs.forEach { line ->
                  Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                  )
                }

                if (result.success) {
                  Spacer(Modifier.height(4.dp))
                  OutlinedButton(
                    onClick = onRequestManualReboot,
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("flasher_manual_reboot_button"),
                  ) {
                    Icon(
                      Icons.Rounded.RestartAlt,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Reboot Device")
                  }
                }
              }
            }
          }
        }
      }

      if (deviceInfo.isRootAvailable) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            shape = RoundedCornerShape(18.dp),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = "Saved Backups",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                FilledTonalIconButton(
                  onClick = onRefreshBackups,
                  enabled = !isLoadingBackups && !isFlashing,
                  modifier = Modifier.size(36.dp).testTag("flasher_refresh_backups_button"),
                ) {
                  if (isLoadingBackups) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  } else {
                    Icon(
                      Icons.Rounded.Refresh,
                      contentDescription = "Refresh saved backups",
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }

              if (availableBackups.isEmpty()) {
                Text(
                  text = "No partition backups found yet. Flashing with backup will save them automatically.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                availableBackups.forEach { backup ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = backup.fileName,
                          style = MaterialTheme.typography.bodySmall,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        val hintText =
                          backup.partitionHint?.partitionName?.let { "$it · " } ?: ""
                        Text(
                          text = "$hintText${Formatters.formatFileSize(backup.sizeBytes)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      FilledTonalButton(
                        onClick = { onRestoreBackup(backup) },
                        enabled = !isFlashing,
                        modifier = Modifier.heightIn(min = 40.dp),
                      ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore", style = MaterialTheme.typography.labelMedium)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DeviceStatusStrip(
  deviceInfo: DeviceSlotInfo,
  isProbing: Boolean,
  isFlashing: Boolean,
  onRefresh: () -> Unit,
) {
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      ),
    shape = RoundedCornerShape(18.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        color =
          when {
            isProbing || !deviceInfo.hasProbed -> MaterialTheme.colorScheme.surfaceContainerHighest
            deviceInfo.isRootAvailable -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.errorContainer
          },
        shape = CircleShape,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector =
              if (deviceInfo.isRootAvailable) Icons.Rounded.VerifiedUser else Icons.Rounded.Security,
            contentDescription = null,
            tint =
              when {
                isProbing || !deviceInfo.hasProbed -> MaterialTheme.colorScheme.onSurfaceVariant
                deviceInfo.isRootAvailable -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onErrorContainer
              },
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "Root",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text =
            when {
              isProbing -> "Checking..."
              !deviceInfo.hasProbed -> "Pending"
              deviceInfo.isRootAvailable -> "Granted"
              else -> "Unavailable"
            },
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color =
            when {
              isProbing || !deviceInfo.hasProbed -> MaterialTheme.colorScheme.onSurface
              deviceInfo.isRootAvailable -> MaterialTheme.colorScheme.primary
              else -> MaterialTheme.colorScheme.error
            },
          maxLines = 1,
        )
      }

      Box(
        modifier =
          Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "Active Slot",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = if (isProbing) "..." else deviceInfo.activeSlotDisplay,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
        )
      }

      FilledTonalIconButton(
        onClick = onRefresh,
        enabled = !isProbing && !isFlashing,
        modifier = Modifier.size(40.dp).testTag("flasher_refresh_probe_button"),
      ) {
        if (isProbing) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Icon(
            Icons.Rounded.Refresh,
            contentDescription = "Refresh root and slot status",
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PartitionChoiceCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  selected: Boolean,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    color =
      if (selected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainer
      },
    contentColor =
      if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
      } else {
        MaterialTheme.colorScheme.onSurface
      },
    shape = RoundedCornerShape(12.dp),
    border =
      if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
      } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      },
    modifier = modifier.heightIn(min = 66.dp).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
      )
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color =
            if (selected) {
              MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          maxLines = 1,
        )
      }
    }
  }
}
