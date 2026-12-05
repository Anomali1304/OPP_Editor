package opp.editor.mt6789.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import opp.editor.mt6789.R

data class SplashIconMetrics(
  val circleSizePx: Int = 0,
  val centerInWindowX: Float = Float.NaN,
  val centerInWindowY: Float = Float.NaN,
) {
  val hasMeasuredIcon: Boolean
    get() = circleSizePx > 0 && !centerInWindowX.isNaN() && !centerInWindowY.isNaN()
}

@Composable
fun HomeTabContent(
  splashIconMetrics: SplashIconMetrics = SplashIconMetrics(),
  splashExited: Boolean = true,
  onSplashFrameReady: () -> Unit = {},
) {
  val density = LocalDensity.current
  val defaultCirclePx = with(density) { 135.dp.roundToPx() }
  val circleSizePx =
    if (splashIconMetrics.circleSizePx > 0) splashIconMetrics.circleSizePx else defaultCirclePx
  val circleSizeDp = with(density) { circleSizePx.toDp() }
  // Exact ic_splash_logo.xml glyph-to-circle ratio (86.4 / 135 = 0.64 -> 1.152x of circle)
  val vectorSizeDp = circleSizeDp * 1.152f
  val titleGapPx = with(density) { 20.dp.roundToPx() }

  var homeOriginInWindow by remember { mutableStateOf<Offset?>(null) }
  var homeSizePx by remember { mutableStateOf(IntSize.Zero) }
  var titleHeightPx by remember { mutableIntStateOf(0) }

  val centerOffsetX: Int
  val centerOffsetY: Int
  val origin = homeOriginInWindow
  if (splashIconMetrics.hasMeasuredIcon && origin != null && homeSizePx.width > 0 && homeSizePx.height > 0) {
    val homeCenterX = origin.x + (homeSizePx.width / 2f)
    val homeCenterY = origin.y + (homeSizePx.height / 2f)
    centerOffsetX = (splashIconMetrics.centerInWindowX - homeCenterX).roundToInt()
    centerOffsetY = (splashIconMetrics.centerInWindowY - homeCenterY).roundToInt()
  } else {
    centerOffsetX = 0
    centerOffsetY = 0
  }

  LaunchedEffect(splashIconMetrics, homeOriginInWindow, homeSizePx) {
    if (splashIconMetrics.hasMeasuredIcon && homeOriginInWindow != null && homeSizePx.width > 0) {
      withFrameNanos { }
      withFrameNanos { }
      onSplashFrameReady()
    }
  }

  val titleProgress by
    animateFloatAsState(
      targetValue = if (splashExited) 1f else 0f,
      animationSpec = tween(durationMillis = 340, delayMillis = 40, easing = FastOutSlowInEasing),
      label = "home_title_entrance",
    )
  val titleSlidePx = with(density) { 14.dp.toPx() }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .onGloballyPositioned { coords ->
          homeOriginInWindow = coords.positionInWindow()
          homeSizePx = coords.size
        }
        .testTag("home_screen_container"),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = CircleShape,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier =
        Modifier
          .align(Alignment.Center)
          .offset { IntOffset(centerOffsetX, centerOffsetY) }
          .size(circleSizeDp)
          .testTag("home_app_logo"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          painter = painterResource(id = R.drawable.ic_launcher_foreground),
          contentDescription = stringResource(R.string.app_name),
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.requiredSize(vectorSizeDp),
        )
      }
    }

    val titleOffsetY = centerOffsetY + (circleSizePx / 2) + titleGapPx + (titleHeightPx / 2)
    Box(
      modifier =
        Modifier
          .align(Alignment.Center)
          .offset { IntOffset(centerOffsetX, titleOffsetY) }
          .onSizeChanged { titleHeightPx = it.height }
          .graphicsLayer {
            alpha = titleProgress
            translationY = (1f - titleProgress) * titleSlidePx
          },
    ) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("home_app_name"),
      )
    }
  }
}
