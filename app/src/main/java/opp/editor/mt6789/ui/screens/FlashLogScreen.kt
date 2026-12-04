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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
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
      isFlashing -> "Flashing"
      lastFlashResult?.success == true -> "Flash Complete"
      lastFlashResult != null -> "Flash Failed"
      else -> "Flash"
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
              text = "Reboot",
              fontWeight = FontWeight.SemiBold,
            )
          },
          modifier = Modifier.testTag("flash_log_reboot_fab"),
        )
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      if (isFlashing) {
        val fraction = flashProgress?.fraction
        if (fraction != null) {
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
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
              .padding(bottom = 88.dp)
              .testTag("flash_log_console"),
        ) {
          logs.forEach { line ->
            val trimmed = line.trimStart()
            val lineColor =
              when {
                trimmed.startsWith("ERROR:") || trimmed.startsWith("Hint:") ->
                  MaterialTheme.colorScheme.error
                line == "- Done!" ||
                  trimmed.startsWith("Backup saved:") ||
                  trimmed.endsWith("successfully") ->
                  MaterialTheme.colorScheme.primary
                trimmed.startsWith("====") ->
                  MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                else ->
                  MaterialTheme.colorScheme.onSurface
              }
            val weight =
              if (line == "- Done!" || trimmed.startsWith("ERROR:")) {
                FontWeight.SemiBold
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
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
          }
        }
      }
    }
  }
}
