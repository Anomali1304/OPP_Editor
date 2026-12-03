package opp.editor.mt6789.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.R
import opp.editor.mt6789.data.DeviceSlotInfo
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.model.OppDocument

@Composable
fun HomeTabContent(
  cpuDocument: OppDocument.CpuMcupmDocument?,
  gpuDocument: OppDocument.GpuFreqDocument?,
  deviceSlotInfo: DeviceSlotInfo,
  isProbingDevice: Boolean,
  isDumpingMcupm: Boolean,
  onNavigateToTab: (MainTab) -> Unit,
  onPickCpuFile: () -> Unit,
  onDumpMcupmRoot: () -> Unit,
  onPickGpuFile: () -> Unit,
  onProbeDevice: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(22.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                modifier = Modifier.size(52.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(46.dp),
                  )
                }
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                  text = "MT6789 CPU & GPU frequency / voltage editor",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
              }
            }

            Surface(
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector =
                    if (deviceSlotInfo.isRootAvailable) Icons.Rounded.VerifiedUser else Icons.Rounded.Security,
                  contentDescription = null,
                  tint =
                    if (deviceSlotInfo.isRootAvailable) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  val rootText =
                    when {
                      isProbingDevice -> "Checking root..."
                      !deviceSlotInfo.hasProbed -> "Root status pending"
                      deviceSlotInfo.isRootAvailable -> "Root granted"
                      else -> "Root unavailable"
                    }
                  Text(
                    text = "$rootText · ${deviceSlotInfo.activeSlotDisplay}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                FilledTonalIconButton(
                  onClick = onProbeDevice,
                  enabled = !isProbingDevice && !isDumpingMcupm,
                  modifier = Modifier.size(40.dp).testTag("home_refresh_probe_button"),
                ) {
                  if (isProbingDevice) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Refresh,
                      contentDescription = "Refresh device status",
                      modifier = Modifier.size(18.dp),
                    )
                  }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CardHeaderRow(
              title = "CPU Table (mcupm.img)",
              subtitle =
                if (cpuDocument != null) {
                  val mod = cpuDocument.visibleModifiedCount
                  if (mod > 0) "${cpuDocument.fileName} · $mod modified" else cpuDocument.fileName
                } else {
                  "Load from storage or dump directly with root"
                },
              icon = Icons.Rounded.Memory,
              iconBg = MaterialTheme.colorScheme.secondaryContainer,
              iconFg = MaterialTheme.colorScheme.onSecondaryContainer,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onPickCpuFile,
                enabled = !isDumpingMcupm,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home_cpu_open_button"),
              ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open File", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }

              FilledTonalButton(
                onClick = onDumpMcupmRoot,
                enabled = !isDumpingMcupm,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home_cpu_dump_button"),
              ) {
                if (isDumpingMcupm) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(6.dp))
                  Text("Dumping...", maxLines = 1)
                } else {
                  Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Dump Root", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }

            if (cpuDocument != null) {
              Button(
                onClick = { onNavigateToTab(MainTab.CPU) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home_cpu_edit_button"),
              ) {
                Text("Open CPU Editor")
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CardHeaderRow(
              title = "GPU Table (mtk_gpufreq_mt6789.ko)",
              subtitle =
                if (gpuDocument != null) {
                  val mod = gpuDocument.modifiedCount
                  if (mod > 0) "${gpuDocument.fileName} · $mod modified" else gpuDocument.fileName
                } else {
                  "Open kernel module file to edit GPU levels & VSRAM"
                },
              icon = Icons.Rounded.DeveloperBoard,
              iconBg = MaterialTheme.colorScheme.tertiaryContainer,
              iconFg = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onPickGpuFile,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home_gpu_open_button"),
              ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (gpuDocument != null) "Replace" else "Open File", maxLines = 1)
              }

              if (gpuDocument != null) {
                Button(
                  onClick = { onNavigateToTab(MainTab.GPU) },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home_gpu_edit_button"),
                ) {
                  Text("Edit GPU", maxLines = 1)
                  Spacer(Modifier.width(6.dp))
                  Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CardHeaderRow(
              title = "Partition Flasher",
              subtitle = "Backup, flash, and restore mcupm or vendor_dlkm",
              icon = Icons.Rounded.FlashOn,
              iconBg = MaterialTheme.colorScheme.primaryContainer,
              iconFg = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            FilledTonalButton(
              onClick = { onNavigateToTab(MainTab.FLASHER) },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home_flasher_button"),
            ) {
              Text("Open Partition Flasher")
              Spacer(Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Quick Guide",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            GuideStep(
              step = "1",
              title = "Load or Dump Binary",
              detail = "Open mcupm.img / mtk_gpufreq_mt6789.ko, or tap Dump Root for CPU.",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            GuideStep(
              step = "2",
              title = "Tune MHz, Voltage & VSRAM",
              detail = "Adjust individual levels or apply a quick mV offset across all levels.",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            GuideStep(
              step = "3",
              title = "Export or Flash Safely",
              detail = "Save a patched copy or flash directly with automatic partition backup.",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CardHeaderRow(
  title: String,
  subtitle: String,
  icon: ImageVector,
  iconBg: Color,
  iconFg: Color,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      color = iconBg,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.size(44.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = iconFg,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun GuideStep(
  step: String,
  title: String,
  detail: String,
) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = CircleShape,
      modifier = Modifier.size(24.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = step,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
