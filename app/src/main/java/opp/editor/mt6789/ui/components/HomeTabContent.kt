package opp.editor.mt6789.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.R

@Composable
fun HomeTabContent(
  showLogo: Boolean = true,
  onLogoPositioned: (Rect) -> Unit = {},
  bottomPadding: androidx.compose.ui.unit.Dp = 80.dp,
) {
  val density = LocalDensity.current
  val logoSizeDp = 136.dp
  val logoSizePx = with(density) { logoSizeDp.roundToPx() }
  // Match ic_splash_logo.xml glyph-to-circle ratio (46.08 / 72 = 0.64 -> 1.152x of circle)
  val vectorSizeDp = logoSizeDp * 1.152f
  val titleGapPx = with(density) { 20.dp.roundToPx() }

  var titleHeightPx by remember { mutableIntStateOf(0) }
  var titleVisible by remember { mutableStateOf(false) }

  val logoAlpha by
    animateFloatAsState(
      targetValue = if (showLogo) 1f else 0f,
      animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
      label = "home_logo_alpha",
    )

  LaunchedEffect(Unit) {
    titleVisible = true
  }

  Box(
    modifier = Modifier.fillMaxSize().testTag("home_screen_container"),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = CircleShape,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier =
        Modifier
          .align(Alignment.Center)
          .size(logoSizeDp)
          .onGloballyPositioned { coordinates ->
            onLogoPositioned(coordinates.boundsInWindow())
          }
          .graphicsLayer { alpha = logoAlpha }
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

    val titleOffsetY = (logoSizePx / 2) + titleGapPx + (titleHeightPx / 2)
    Box(
      modifier =
        Modifier
          .align(Alignment.Center)
          .offset { IntOffset(0, titleOffsetY) }
          .onSizeChanged { titleHeightPx = it.height },
    ) {
      AnimatedVisibility(
        visible = titleVisible,
        enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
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
}
