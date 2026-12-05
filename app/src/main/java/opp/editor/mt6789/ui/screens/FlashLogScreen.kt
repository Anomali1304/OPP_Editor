package opp.editor.mt6789.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import opp.editor.mt6789.data.FlashExecutionResult
import opp.editor.mt6789.model.FlashProgress
import opp.editor.mt6789.ui.theme.AppMonoFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashLogScreen(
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
  val clipboardManager = LocalClipboardManager.current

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

  LaunchedEffect(logs.size, flashProgress?.stage, flashProgress?.detail) {
    scrollState.animateScrollTo(scrollState.maxValue)
  }

  val isSuccess = !isFlashing && lastFlashResult?.success == true
  val isFailed = !isFlashing && lastFlashResult != null && !lastFlashResult.success

  val statusHeadline =
    when {
      isFlashing -> "Flashing Partition"
      isSuccess -> "Flash Complete"
      isFailed -> "Flash Failed"
      else -> "Partition Flasher"
    }

  val statusDetail =
    when {
      isFlashing -> flashProgress?.stage ?: "Preparing root partition access..."
      isSuccess -> {
        val slots = lastFlashResult.flashedSlots.joinToString(", ")
        "${lastFlashResult.partition.partitionName} written to $slots"
      }
      isFailed -> lastFlashResult?.errorTitle ?: "Unable to complete flash operation"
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
        actions = {
          if (logs.isNotEmpty()) {
            IconButton(
              onClick = {
                val fullLog = logs.joinToString("\n")
                clipboardManager.setText(AnnotatedString(fullLog))
                scope.launch {
                  snackbarHostState.showSnackbar("Log copied to clipboard")
                }
              },
              modifier = Modifier.testTag("flash_log_copy_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy log",
                modifier = Modifier.size(20.dp),
              )
            }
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
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Pure Material You status summary card
        Surface(
          color =
            when {
              isSuccess -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              isFailed -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
              else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Surface(
                color =
                  when {
                    isFailed -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                  },
                shape = CircleShape,
                modifier = Modifier.size(46.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  when {
                    isFlashing ->
                      CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.6.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                      )
                    isSuccess ->
                      Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                      )
                    isFailed ->
                      Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                      )
                    else ->
                      Icon(
                        imageVector = Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                      )
                  }
                }
              }

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = statusHeadline,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color =
                    when {
                      isFailed -> MaterialTheme.colorScheme.onErrorContainer
                      isSuccess -> MaterialTheme.colorScheme.onPrimaryContainer
                      else -> MaterialTheme.colorScheme.onSurface
                    },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = statusDetail,
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    when {
                      isFailed -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                      isSuccess -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                      else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            if (isFlashing) {
              val frac = flashProgress?.fraction
              if (frac != null) {
                LinearProgressIndicator(
                  progress = { frac },
                  strokeCap = StrokeCap.Round,
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                )
              } else {
                LinearProgressIndicator(
                  strokeCap = StrokeCap.Round,
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                )
              }
            }
          }
        }

        // Clean Material You tonal terminal log card
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Output Log",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            SelectionContainer(
              modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
              Column(
                modifier =
                  Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    .testTag("flash_log_console"),
              ) {
                logs.forEach { line ->
                  val trimmed = line.trimStart()
                  val (lineColor, weight) =
                    when {
                      trimmed.startsWith("ERROR:") || trimmed.startsWith("Flash Failed") ->
                        MaterialTheme.colorScheme.error to FontWeight.Bold
                      line == "- Done!" ||
                        trimmed.startsWith("Backup saved:") ||
                        trimmed.endsWith("successfully") ->
                        MaterialTheme.colorScheme.primary to FontWeight.SemiBold
                      trimmed.startsWith("- ") ||
                        trimmed.startsWith("Partition :") ||
                        trimmed.startsWith("Slot      :") ||
                        trimmed.startsWith("Source    :") ||
                        trimmed.startsWith("Backup    :") ->
                        MaterialTheme.colorScheme.secondary to FontWeight.Medium
                      trimmed.startsWith("Hint:") || trimmed.startsWith("WARNING:") ->
                        MaterialTheme.colorScheme.tertiary to FontWeight.Medium
                      trimmed.startsWith("====") || trimmed.startsWith("****") ->
                        MaterialTheme.colorScheme.outline to FontWeight.Normal
                      else ->
                        MaterialTheme.colorScheme.onSurface to FontWeight.Normal
                    }
                  Text(
                    text = line,
                    style =
                      MaterialTheme.typography.bodySmall.copy(
                        fontFamily = AppMonoFont,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = weight,
                      ),
                    color = lineColor,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }

                if (isFlashing && flashProgress != null) {
                  Text(
                    text = "> ${flashProgress.stage} (${flashProgress.detail})",
                    style =
                      MaterialTheme.typography.bodySmall.copy(
                        fontFamily = AppMonoFont,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                      ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                  )
                }
              }
            }
          }
        }

        // Bottom Material You pill action bar
        AnimatedVisibility(
          visible = !isFlashing,
          enter = fadeIn(tween(durationMillis = 180)),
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
          Box(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Do not turn off your device while flashing",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
