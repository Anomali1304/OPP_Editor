package opp.editor.mt6789

import android.animation.ObjectAnimator
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.animation.doOnEnd
import kotlin.math.roundToInt
import opp.editor.mt6789.ui.OppEditorApp
import opp.editor.mt6789.ui.components.SplashIconMetrics

class MainActivity : ComponentActivity() {
  private var splashIconMetrics by mutableStateOf(SplashIconMetrics())
  private var splashExitStarted by mutableStateOf(false)
  private var onSplashReadyAction: (() -> Unit)? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val hasColdSplash = savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    splashExitStarted = !hasColdSplash

    if (hasColdSplash) {
      splashScreen.setOnExitAnimationListener { splashScreenView ->
        val iconView = splashScreenView.iconView
        if (iconView != null && iconView.width > 0 && splashScreenView.height > 0) {
          val imageView = iconView as? ImageView
          val drawable = imageView?.drawable
          val drawnWidthPx: Float
          val drawnCenterXInView: Float
          val drawnCenterYInView: Float
          if (imageView != null && drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            val mapped = RectF(0f, 0f, drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
            imageView.imageMatrix.mapRect(mapped)
            val dBounds = drawable.bounds
            if (mapped.width() > 1f && (!imageView.imageMatrix.isIdentity || dBounds.width() <= 0)) {
              drawnWidthPx = mapped.width() * iconView.scaleX
              drawnCenterXInView = (imageView.paddingLeft + mapped.centerX()) * iconView.scaleX
              drawnCenterYInView = (imageView.paddingTop + mapped.centerY()) * iconView.scaleY
            } else if (dBounds.width() > 1) {
              drawnWidthPx = dBounds.width().toFloat() * iconView.scaleX
              drawnCenterXInView = (imageView.paddingLeft + dBounds.exactCenterX()) * iconView.scaleX
              drawnCenterYInView = (imageView.paddingTop + dBounds.exactCenterY()) * iconView.scaleY
            } else {
              drawnWidthPx = (iconView.width - iconView.paddingLeft - iconView.paddingRight) * iconView.scaleX
              drawnCenterXInView = (iconView.width / 2f) * iconView.scaleX
              drawnCenterYInView = (iconView.height / 2f) * iconView.scaleY
            }
          } else {
            drawnWidthPx = iconView.width * iconView.scaleX
            drawnCenterXInView = (iconView.width / 2f) * iconView.scaleX
            drawnCenterYInView = (iconView.height / 2f) * iconView.scaleY
          }

          val iconLoc = IntArray(2)
          iconView.getLocationInWindow(iconLoc)

          // Match ic_splash_logo.xml (288dp canvas, 180dp centered hero circle)
          splashIconMetrics =
            SplashIconMetrics(
              circleSizePx = (drawnWidthPx * (180f / 288f)).roundToInt(),
              centerInWindowX = iconLoc[0] + drawnCenterXInView,
              centerInWindowY = iconLoc[1] + drawnCenterYInView,
            )
        }

        var started = false
        val startExitAnimation = {
          if (!started) {
            started = true
            onSplashReadyAction = null
            splashExitStarted = true
            val interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            ObjectAnimator.ofFloat(splashScreenView, View.ALPHA, 1f, 0f).apply {
              this.interpolator = interpolator
              duration = 280L
              doOnEnd { splashScreenView.remove() }
              start()
            }
          }
        }
        onSplashReadyAction = startExitAnimation
        splashScreenView.postDelayed({ startExitAnimation() }, 180L)
      }

      window.decorView.postDelayed(
        {
          if (!splashExitStarted) {
            splashExitStarted = true
          }
        },
        450L,
      )
    }

    setContent {
      OppEditorApp(
        splashIconMetrics = splashIconMetrics,
        splashExited = splashExitStarted,
        onSplashFrameReady = { onSplashReadyAction?.invoke() },
      )
    }
  }
}
