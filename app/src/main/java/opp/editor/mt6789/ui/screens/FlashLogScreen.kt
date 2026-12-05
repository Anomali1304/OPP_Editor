package opp.editor.mt6789.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import opp.editor.mt6789.data.FlashExecutionResult
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashProgress
import opp.editor.mt6789.model.FlashSlotTarget

private enum class TimelineStepStatus {
  PENDING,
  ACTIVE,
  DONE,
  FAILED,
}

private data class TimelineStepItem(
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val status: TimelineStepStatus,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashLogScreen(
  partition: FlashPartition = FlashPartition.MCUPM,
  slotTarget: FlashSlotTarget = FlashSlotTarget.ACTIVE_ONLY,
  sourceName: String? = null,
  backupEnabled: Boolean = true,
  logs: List<String>,
  isFlashing: Boolean,
  flashProgress: FlashProgress?,
  lastFlashResult: FlashExecutionResult?,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
  onReboot: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val scrollState = rememberScrollState()

  var backProgress by remember { mutableFloatStateOf(0f) }
  var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

  BackHandler(enabled = isFlashing) {
    // Prevent navigating away while partition write is active
  }

  PredictiveBackHandler(enabled = !isFlashing) { progressFlow ->
    try {
      progressFlow.collectLatest { event ->
        backProgress = event.progress
        backSwipeEdge = event.swipeEdge
      }
      backProgress = 0f
      onBack()
    } catch (e: CancellationException) {
      scope.launch {
        animate(
          initialValue = backProgress,
          targetValue = 0f,
          animationSpec = tween(durationMillis = 150),
        ) { value, _ -> backProgress = value }
      }
      throw e
    }
  }

  val isSuccess = !isFlashing && lastFlashResult?.success == true
  val isFailed = !isFlashing && lastFlashResult != null && !lastFlashResult.success

  val stageText = flashProgress?.stage.orEmpty()
  val hasStartedChecking =
    logs.any { it.contains("Checking ") } ||
      stageText.startsWith("Checking") ||
      stageText.startsWith("Backing up") ||
      stageText.startsWith("Flashing") ||
      stageText.startsWith("Restoring")
  val hasStartedBackup =
    logs.any { it.contains("Backing up") } || stageText.startsWith("Backing up")
  val hasFinishedBackup =
    logs.any { it.contains("Backup saved:") || it.contains("- Flashing ") } ||
      stageText.startsWith("Flashing") ||
      stageText.startsWith("Restoring")
  val hasStartedWrite =
    logs.any { it.contains("- Flashing ") } ||
      stageText.startsWith("Flashing") ||
      stageText.startsWith("Restoring")
  val hasFinishedWrite =
    isSuccess || logs.any { it.contains("Flashed ") && it.contains("successfully") }

  val timelineSteps =
    remember(
      partition,
      slotTarget,
      backupEnabled,
      isFlashing,
      isSuccess,
      isFailed,
      flashProgress,
      hasStartedChecking,
      hasStartedBackup,
      hasFinishedBackup,
      hasStartedWrite,
      hasFinishedWrite,
    ) {
      val list = mutableListOf<TimelineStepItem>()

      val verifyStatus =
        when {
          isSuccess || hasStartedBackup || hasStartedWrite || hasFinishedWrite -> TimelineStepStatus.DONE
          isFailed && !hasStartedBackup && !hasStartedWrite -> TimelineStepStatus.FAILED
          isFlashing -> TimelineStepStatus.ACTIVE
          else -> TimelineStepStatus.PENDING
        }
      list +=
        TimelineStepItem(
          title = "Verify Image & Partition",
          subtitle =
            if (verifyStatus == TimelineStepStatus.ACTIVE && flashProgress != null && !hasStartedBackup && !hasStartedWrite) {
              flashProgress.detail.ifBlank { "Checking ${partition.partitionName} block path" }
            } else {
              "Validate ${partition.partitionName} & slot layout"
            },
          icon = Icons.Rounded.Shield,
          status = verifyStatus,
        )

      if (backupEnabled) {
        val backupStatus =
          when {
            isSuccess || hasFinishedBackup -> TimelineStepStatus.DONE
            isFailed && hasStartedBackup && !hasStartedWrite -> TimelineStepStatus.FAILED
            hasStartedBackup && isFlashing -> TimelineStepStatus.ACTIVE
            else -> TimelineStepStatus.PENDING
          }
        list +=
          TimelineStepItem(
            title = "Backup Partition",
            subtitle =
              if (backupStatus == TimelineStepStatus.ACTIVE && flashProgress != null && stageText.startsWith("Backing up")) {
                flashProgress.detail
              } else if (backupStatus == TimelineStepStatus.DONE) {
                "Saved to OPP_Editor_Backup"
              } else {
                "Create restore copy before flashing"
              },
            icon = Icons.Rounded.Backup,
            status = backupStatus,
          )
      }

      val writeStatus =
        when {
          isSuccess || hasFinishedWrite -> TimelineStepStatus.DONE
          isFailed && hasStartedWrite -> TimelineStepStatus.FAILED
          hasStartedWrite && isFlashing -> TimelineStepStatus.ACTIVE
          else -> TimelineStepStatus.PENDING
        }
      list +=
        TimelineStepItem(
          title = "Write ${partition.partitionName} Image",
          subtitle =
            if (writeStatus == TimelineStepStatus.ACTIVE && flashProgress != null &&
              (stageText.startsWith("Flashing") || stageText.startsWith("Restoring"))
            ) {
              flashProgress.detail
            } else if (writeStatus == TimelineStepStatus.DONE) {
              val slots = lastFlashResult?.flashedSlots?.joinToString(", ") ?: slotTarget.label
              "Flashed cleanly to $slots"
            } else {
              "Target: ${slotTarget.label}"
            },
          icon = Icons.Rounded.FlashOn,
          status = writeStatus,
        )

      val finalizeStatus =
        when {
          isSuccess -> TimelineStepStatus.DONE
          isFailed && hasFinishedWrite -> TimelineStepStatus.FAILED
          else -> TimelineStepStatus.PENDING
        }
      list +=
        TimelineStepItem(
          title = "Sync & Complete",
          subtitle =
            if (isSuccess) {
              "Buffers flushed; ready to reboot"
            } else {
              "Flush partition buffers cleanly"
            },
          icon = Icons.Rounded.Verified,
          status = finalizeStatus,
        )

      list
    }

  val animatedFraction by
    animateFloatAsState(
      targetValue =
        when {
          isSuccess -> 1f
          flashProgress?.fraction != null -> flashProgress.fraction
          else -> 0f
        },
      animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
      label = "flash_progress_fraction",
    )

  val statusHeadline =
    when {
      isFlashing -> flashProgress?.stage?.ifBlank { "Preparing..." } ?: "Preparing..."
      isSuccess -> "Flash Complete"
      isFailed -> lastFlashResult?.errorTitle ?: "Flash Failed"
      else -> "Partition Flasher"
    }

  val statusDetail =
    when {
      isFlashing -> flashProgress?.detail?.ifBlank { "Working on ${partition.partitionName}" } ?: "Working on ${partition.partitionName}"
      isSuccess -> {
        val slots = lastFlashResult.flashedSlots.joinToString(", ")
        "${lastFlashResult.partition.partitionName} flashed to $slots"
      }
      isFailed -> lastFlashResult?.errorDetail ?: "Unable to complete flash operation."
      else -> "Ready"
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding(),
      )
    },
    modifier =
      modifier
        .fillMaxSize()
        .graphicsLayer {
          if (backProgress > 0f) {
            val edgeSign = if (backSwipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
            translationX = edgeSign * backProgress * 24.dp.toPx()
            alpha = 1f - (backProgress * 0.14f)
          }
        },
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Text(
            text = "Partition Flasher",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            enabled = !isFlashing,
            modifier = Modifier.testTag("flash_log_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        windowInsets =
          WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
          ),
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Column(
          modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Hero animated progress & status centerpiece
          Surface(
            color =
              when {
                isSuccess -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                isFailed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
              },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().testTag("flash_log_console"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              FlashHeroProgressEmblem(
                partition = partition,
                isFlashing = isFlashing,
                isSuccess = isSuccess,
                isFailed = isFailed,
                determinateFraction = if (flashProgress?.fraction != null) animatedFraction else null,
              )

              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = statusHeadline,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color =
                      when {
                        isFailed -> MaterialTheme.colorScheme.onErrorContainer
                        isSuccess -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                      },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (isFlashing && flashProgress?.fraction != null) {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = CircleShape,
                    ) {
                      Text(
                        text = "${(animatedFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                      )
                    }
                  }
                }

                Text(
                  text = statusDetail,
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    when {
                      isFailed -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                      isSuccess -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                      else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  textAlign = TextAlign.Center,
                )
              }

              if (isFlashing) {
                if (flashProgress?.fraction != null) {
                  LinearProgressIndicator(
                    progress = { animatedFraction },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                  )
                } else {
                  LinearProgressIndicator(
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                  )
                }
              }
            }
          }

          // Clean target info summary chips
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SummaryInfoChip(
              label = "Partition",
              value = partition.partitionName,
              modifier = Modifier.weight(1f),
            )
            SummaryInfoChip(
              label = "Target",
              value = if (slotTarget == FlashSlotTarget.BOTH_SLOTS) "Slots A & B" else "Active Slot",
              modifier = Modifier.weight(1f),
            )
            SummaryInfoChip(
              label = "Source",
              value = sourceName?.substringBefore(" (") ?: "${partition.partitionName}.img",
              modifier = Modifier.weight(1.25f),
            )
          }

          // Clean step-by-step progress timeline card
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
              timelineSteps.forEachIndexed { index, step ->
                FlashTimelineRow(
                  step = step,
                  showConnectorBelow = index < timelineSteps.lastIndex,
                )
              }
            }
          }
        }

        // Bottom Material You pill action bar
        AnimatedVisibility(
          visible = !isFlashing,
          enter = fadeIn(tween(durationMillis = 220)) + scaleIn(tween(durationMillis = 220), initialScale = 0.95f),
          exit = fadeOut(tween(durationMillis = 120)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (isSuccess) {
              OutlinedButton(
                onClick = onBack,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("flash_log_done_button"),
              ) {
                Text("Done", fontWeight = FontWeight.SemiBold)
              }
              Button(
                onClick = onReboot,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.weight(1.2f).heightIn(min = 52.dp).testTag("flash_log_reboot_fab"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.RestartAlt,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Reboot", fontWeight = FontWeight.SemiBold)
              }
            } else {
              FilledTonalButton(
                onClick = onBack,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("flash_log_close_button"),
              ) {
                Text("Close", fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }

        if (isFlashing) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
          ) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Keep device powered on until flashing finishes",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FlashHeroProgressEmblem(
  partition: FlashPartition,
  isFlashing: Boolean,
  isSuccess: Boolean,
  isFailed: Boolean,
  determinateFraction: Float?,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "flash_halo_pulse")
  val haloScale by
    infiniteTransition.animateFloat(
      initialValue = 0.94f,
      targetValue = 1.07f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_scale",
    )

  val containerColor by
    animateColorAsState(
      targetValue =
        when {
          isFailed -> MaterialTheme.colorScheme.errorContainer
          else -> MaterialTheme.colorScheme.primaryContainer
        },
      animationSpec = tween(250),
      label = "emblem_container_color",
    )
  val iconTint by
    animateColorAsState(
      targetValue =
        when {
          isFailed -> MaterialTheme.colorScheme.onErrorContainer
          else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
      animationSpec = tween(250),
      label = "emblem_icon_tint",
    )

  Box(
    modifier = Modifier.size(104.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (isFlashing) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
        shape = CircleShape,
        modifier =
          Modifier
            .size(98.dp)
            .graphicsLayer {
              scaleX = haloScale
              scaleY = haloScale
            },
      ) {}
    }

    if (isFlashing) {
      if (determinateFraction != null) {
        CircularProgressIndicator(
          progress = { determinateFraction },
          strokeWidth = 5.dp,
          strokeCap = StrokeCap.Round,
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          modifier = Modifier.size(92.dp),
        )
      } else {
        CircularProgressIndicator(
          strokeWidth = 5.dp,
          strokeCap = StrokeCap.Round,
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          modifier = Modifier.size(92.dp),
        )
      }
    }

    Surface(
      color = containerColor,
      shape = CircleShape,
      modifier = Modifier.size(72.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        val stateKey =
          when {
            isSuccess -> 1
            isFailed -> 2
            else -> 0
          }
        AnimatedContent(
          targetState = stateKey,
          transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium), initialScale = 0.7f))
              .togetherWith(fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.8f))
          },
          label = "flash_emblem_icon",
        ) { target ->
          val icon =
            when (target) {
              1 -> Icons.Rounded.CheckCircle
              2 -> Icons.Rounded.ErrorOutline
              else ->
                if (partition == FlashPartition.MCUPM) {
                  Icons.Rounded.Memory
                } else {
                  Icons.Rounded.DeveloperBoard
                }
            }
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(34.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SummaryInfoChip(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun FlashTimelineRow(
  step: TimelineStepItem,
  showConnectorBelow: Boolean,
) {
  val dotBg by
    animateColorAsState(
      targetValue =
        when (step.status) {
          TimelineStepStatus.DONE -> MaterialTheme.colorScheme.primary
          TimelineStepStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer
          TimelineStepStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
          TimelineStepStatus.PENDING -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
      animationSpec = tween(220),
      label = "timeline_dot_bg",
    )

  val dotFg by
    animateColorAsState(
      targetValue =
        when (step.status) {
          TimelineStepStatus.DONE -> MaterialTheme.colorScheme.onPrimary
          TimelineStepStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
          TimelineStepStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
          TimelineStepStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        },
      animationSpec = tween(220),
      label = "timeline_dot_fg",
    )

  val connectorColor by
    animateColorAsState(
      targetValue =
        if (step.status == TimelineStepStatus.DONE) {
          MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        },
      animationSpec = tween(240),
      label = "timeline_connector_color",
    )

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        color = dotBg,
        shape = CircleShape,
        modifier = Modifier.size(34.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          when (step.status) {
            TimelineStepStatus.ACTIVE ->
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.2.dp,
                color = dotFg,
              )
            TimelineStepStatus.DONE ->
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = dotFg,
                modifier = Modifier.size(19.dp),
              )
            TimelineStepStatus.FAILED ->
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = dotFg,
                modifier = Modifier.size(19.dp),
              )
            TimelineStepStatus.PENDING ->
              Icon(
                imageVector = step.icon,
                contentDescription = null,
                tint = dotFg,
                modifier = Modifier.size(17.dp),
              )
          }
        }
      }
      if (showConnectorBelow) {
        Box(
          modifier =
            Modifier
              .width(2.dp)
              .height(22.dp)
              .padding(vertical = 3.dp)
              .clip(CircleShape)
              .background(connectorColor),
        )
      }
    }

    Column(
      modifier = Modifier.weight(1f).padding(top = 2.dp, bottom = if (showConnectorBelow) 12.dp else 0.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = step.title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = if (step.status == TimelineStepStatus.ACTIVE || step.status == TimelineStepStatus.DONE) FontWeight.SemiBold else FontWeight.Medium,
        color =
          when (step.status) {
            TimelineStepStatus.FAILED -> MaterialTheme.colorScheme.error
            TimelineStepStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
          },
      )
      Text(
        text = step.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color =
          if (step.status == TimelineStepStatus.ACTIVE) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
