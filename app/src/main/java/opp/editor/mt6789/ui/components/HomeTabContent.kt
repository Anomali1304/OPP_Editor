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
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
  onNavigateToTab: (MainTab) -> Unit,
  onPickCpuFile: () -> Unit,
  onPickGpuFile: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 700.dp),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero Overview Card
      item {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(22.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = CircleShape,
              modifier = Modifier.size(54.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  painter = painterResource(id = R.drawable.ic_launcher_foreground),
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(48.dp),
                )
              }
            }
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "OPP Editor",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text = "MT6789 CPU & GPU voltage/frequency tuner",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      // CPU Card
      item {
        HomeActionCard(
          title = "CPU Table (mcupm.img)",
          subtitle =
            if (cpuDocument != null) {
              val visibleModified =
                cpuDocument.tables.sumOf { table ->
                  val visible =
                    if (table.entries.size > 1 && table.entries.last().isDup) {
                      table.entries.dropLast(1)
                    } else {
                      table.entries
                    }
                  visible.count { it.isModified }
                }
              val modText = if (visibleModified > 0) " • $visibleModified edited" else ""
              "${cpuDocument.fileName}$modText"
            } else {
              "No CPU image loaded yet"
            },
          icon = Icons.Rounded.Memory,
          iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
          iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
          isLoaded = cpuDocument != null,
          primaryLabel = if (cpuDocument != null) "Edit CPU" else "Open File",
          primaryTag = "home_cpu_primary_button",
          secondaryLabel = if (cpuDocument != null) "Replace" else null,
          secondaryTag = "home_cpu_replace_button",
          onPrimaryClick = {
            if (cpuDocument != null) onNavigateToTab(MainTab.CPU) else onPickCpuFile()
          },
          onSecondaryClick = onPickCpuFile,
        )
      }

      // GPU Card
      item {
        HomeActionCard(
          title = "GPU Table (mtk_gpufreq_mt6789.ko)",
          subtitle =
            if (gpuDocument != null) {
              val modText =
                if (gpuDocument.modifiedCount > 0) " • ${gpuDocument.modifiedCount} edited" else ""
              "${gpuDocument.fileName}$modText"
            } else {
              "No GPU module loaded yet"
            },
          icon = Icons.Rounded.DeveloperBoard,
          iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
          iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
          isLoaded = gpuDocument != null,
          primaryLabel = if (gpuDocument != null) "Edit GPU" else "Open File",
          primaryTag = "home_gpu_primary_button",
          secondaryLabel = if (gpuDocument != null) "Replace" else null,
          secondaryTag = "home_gpu_replace_button",
          onPrimaryClick = {
            if (gpuDocument != null) onNavigateToTab(MainTab.GPU) else onPickGpuFile()
          },
          onSecondaryClick = onPickGpuFile,
        )
      }

      // Flasher Card
      item {
        val flashStatus =
          when {
            isProbingDevice -> "Checking root & active slot..."
            deviceSlotInfo.hasProbed && deviceSlotInfo.isRootAvailable ->
              "Root: Granted • ${deviceSlotInfo.activeSlotDisplay}"
            deviceSlotInfo.hasProbed ->
              "Root: Unavailable • ${deviceSlotInfo.activeSlotDisplay}"
            else -> "Flash mcupm & vendor_dlkm with root"
          }
        HomeActionCard(
          title = "Partition Flasher",
          subtitle = flashStatus,
          icon = Icons.Rounded.FlashOn,
          iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
          iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
          isLoaded = true,
          primaryLabel = "Open Flasher",
          primaryTag = "home_flasher_button",
          secondaryLabel = null,
          secondaryTag = "",
          onPrimaryClick = { onNavigateToTab(MainTab.FLASHER) },
          onSecondaryClick = {},
        )
      }

      // Quick Guide Card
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
            GuideStepRow(
              step = "1",
              title = "Load File",
              detail = "Open mcupm.img for CPU or mtk_gpufreq_mt6789.ko for GPU.",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            GuideStepRow(
              step = "2",
              title = "Edit Directly in Table",
              detail = "Adjust Frequency (MHz), Voltage (mV), and GPU VSRAM (mV) inline.",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            GuideStepRow(
              step = "3",
              title = "Export or Flash",
              detail = "Save the patched file or flash it directly in the Flash tab.",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HomeActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  iconContainerColor: Color,
  iconTint: Color,
  isLoaded: Boolean,
  primaryLabel: String,
  primaryTag: String,
  secondaryLabel: String?,
  secondaryTag: String,
  onPrimaryClick: () -> Unit,
  onSecondaryClick: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(18.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          color = iconContainerColor,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = iconTint,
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (secondaryLabel != null) {
          OutlinedButton(
            onClick = onSecondaryClick,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(secondaryTag),
          ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(secondaryLabel, maxLines = 1)
          }
        }
        if (isLoaded) {
          FilledTonalButton(
            onClick = onPrimaryClick,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(primaryTag),
          ) {
            Text(primaryLabel, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Icon(
              Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          Button(
            onClick = onPrimaryClick,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(primaryTag),
          ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(primaryLabel, maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun GuideStepRow(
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
      modifier = Modifier.size(26.dp),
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
