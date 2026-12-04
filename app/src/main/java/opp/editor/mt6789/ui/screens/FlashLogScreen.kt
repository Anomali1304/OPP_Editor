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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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

private val TerminalBackground = Color(0xFF000000)
private val TerminalTextNormal = Color(0xFFECEFF1)
private val TerminalActionColor = Color(0xFF00E5FF)
private val TerminalSuccessColor = Color(0xFF00E676)
private val TerminalErrorColor = Color(0xFFFF5252)
private val TerminalWarningColor = Color(0xFFFFD740)
private val TerminalMutedColor = Color(0xFF78909C)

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
      isFlashing -> "Flashing..."
      lastFlashResult?.success == true -> "Flash Complete"
      lastFlashResult != null -> "Flash Failed"
      else -> "Flasher Output"
    }

  Scaffold(
    containerColor = TerminalBackground,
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
            color = Color.White,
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
              tint = if (!isFlashing) Color.White else Color.White.copy(alpha = 0.38f),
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
                tint = Color.White,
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
            containerColor = TerminalBackground,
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
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
          icon = {
            Icon(
              imageVector = Icons.Rounded.RestartAlt,
              contentDescription = null,
            )
          },
          text = {
            Text(
              text = "Reboot",
              fontWeight = FontWeight.Bold,
            )
          },
          modifier = Modifier.testTag("flash_log_reboot_fab"),
        )
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().background(TerminalBackground).padding(innerPadding),
    ) {
      if (isFlashing) {
        val fraction = flashProgress?.fraction
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = TerminalSuccessColor,
            trackColor = TerminalMutedColor.copy(alpha = 0.3f),
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = TerminalSuccessColor,
            trackColor = TerminalMutedColor.copy(alpha = 0.3f),
          )
        }
      }

      SelectionContainer {
        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .verticalScroll(scrollState)
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .padding(bottom = 96.dp)
              .testTag("flash_log_console"),
        ) {
          logs.forEach { line ->
            val trimmed = line.trimStart()
            val lineColor =
              when {
                trimmed.startsWith("ERROR:") || trimmed.startsWith("Flash Failed") ->
                  TerminalErrorColor
                line == "- Done!" ||
                  trimmed.startsWith("Backup saved:") ||
                  trimmed.endsWith("successfully") ->
                  TerminalSuccessColor
                trimmed.startsWith("- ") || trimmed.startsWith("Partition :") || trimmed.startsWith("Slot      :") ->
                  TerminalActionColor
                trimmed.startsWith("Hint:") || trimmed.startsWith("WARNING:") ->
                  TerminalWarningColor
                trimmed.startsWith("====") ->
                  TerminalMutedColor
                else ->
                  TerminalTextNormal
              }
            val weight =
              if (line == "- Done!" || trimmed.startsWith("ERROR:") || trimmed.startsWith("- Flashing")) {
                FontWeight.Bold
              } else {
                FontWeight.Normal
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
                ),
              color = TerminalActionColor,
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
          }
        }
      }
    }
  }
}
