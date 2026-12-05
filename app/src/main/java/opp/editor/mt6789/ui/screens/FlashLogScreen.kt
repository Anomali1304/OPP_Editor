package opp.editor.mt6789.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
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

  val titleText =
    when {
      isFlashing -> "Flashing Partition"
      lastFlashResult?.success == true -> "Flash Complete"
      lastFlashResult != null -> "Flash Failed"
      else -> "Flasher Output"
    }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
      TopAppBar(
        title = {
          Text(
            text = titleText,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (lastFlashResult?.success == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
            FilledTonalIconButton(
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
    floatingActionButton = {
      AnimatedVisibility(
        visible = !isFlashing && lastFlashResult?.success == true,
        enter = fadeIn(tween(durationMillis = 180)) + scaleIn(tween(durationMillis = 180), initialScale = 0.9f),
        exit = fadeOut(tween(durationMillis = 120)),
      ) {
        ExtendedFloatingActionButton(
          onClick = onReboot,
          icon = {
            Icon(
              imageVector = Icons.Rounded.RestartAlt,
              contentDescription = null,
            )
          },
          text = {
            Text(
              text = "Reboot Device",
              fontWeight = FontWeight.SemiBold,
            )
          },
          modifier = Modifier.testTag("flash_log_reboot_fab"),
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier
            .widthIn(max = 760.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Status Hero Banner
        when {
          isFlashing -> {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = flashProgress?.stage ?: "Writing Partition...",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = flashProgress?.detail ?: "Please do not disconnect or power off",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                val frac = flashProgress?.fraction
                if (frac != null) {
                  LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                  )
                } else {
                  LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                  )
                }
              }
            }
          }

          lastFlashResult?.success == true -> {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(36.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Partition Flashed Successfully",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = "${lastFlashResult.partition.partitionName} flashed to ${lastFlashResult.flashedSlots.joinToString(", ")}. Reboot to apply.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                  )
                }
              }
            }
          }

          lastFlashResult != null && !lastFlashResult.success -> {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ErrorOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(36.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = lastFlashResult.errorTitle ?: "Flash Failed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                  Text(
                    text = lastFlashResult.errorDetail ?: "An error occurred while writing partition.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                  )
                }
              }
            }
          }
        }

        // Material You Console Surface
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          SelectionContainer {
            Column(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(scrollState)
                  .padding(16.dp)
                  .padding(bottom = 80.dp)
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
                      MaterialTheme.colorScheme.primary to FontWeight.Bold
                    trimmed.startsWith("- ") ||
                      trimmed.startsWith("Partition :") ||
                      trimmed.startsWith("Slot      :") ->
                      MaterialTheme.colorScheme.secondary to FontWeight.Medium
                    trimmed.startsWith("Hint:") || trimmed.startsWith("WARNING:") ->
                      MaterialTheme.colorScheme.tertiary to FontWeight.Medium
                    trimmed.startsWith("====") ->
                      MaterialTheme.colorScheme.outline to FontWeight.Normal
                    else ->
                      MaterialTheme.colorScheme.onSurface to FontWeight.Normal
                  }
                Text(
                  text = line,
                  style =
                    MaterialTheme.typography.bodySmall.copy(
                      fontFamily = AppMonoFont,
                      fontSize = 13.sp,
                      lineHeight = 20.sp,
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
                      fontSize = 13.sp,
                      lineHeight = 20.sp,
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
    }
  }
}
