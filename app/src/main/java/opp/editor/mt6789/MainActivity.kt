package opp.editor.mt6789

import android.animation.AnimatorSet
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
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.animation.doOnEnd
import opp.editor.mt6789.ui.OppEditorApp

class MainActivity : ComponentActivity() {
  private var homeLogoVisible by mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
  private var homeLogoBounds: Rect? = null
  private var pendingSplashExit: (() -> Unit)? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val useSplashMorph = savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    if (!useSplashMorph) {
      homeLogoVisible = true
    } else {
      splashScreen.setOnExitAnimationListener { splashScreenView ->
        var started = false
        val startExit: () -> Unit = {
          if (!started) {
            started = true
            runSplashMorphExit(splashScreenView)
          }
        }
        if (homeLogoBounds != null) {
          splashScreenView.post { startExit() }
        } else {
          pendingSplashExit = startExit
          splashScreenView.postDelayed({
            pendingSplashExit?.invoke()
            pendingSplashExit = null
          }, 300L)
        }
      }
      window.decorView.postDelayed({
        if (!homeLogoVisible && pendingSplashExit == null) {
          homeLogoVisible = true
        }
      }, 1000L)
    }
    setContent {
      OppEditorApp(
        showHomeLogo = homeLogoVisible,
        onHomeLogoPositioned = { rect ->
          homeLogoBounds = rect
          pendingSplashExit?.let { action ->
            pendingSplashExit = null
            window.decorView.post { action() }
          }
        },
      )
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun runSplashMorphExit(splashScreenView: android.window.SplashScreenView) {
    val iconView = splashScreenView.iconView
    val targetBounds = homeLogoBounds
    val interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)

    if (iconView == null || targetBounds == null || iconView.width <= 0 || targetBounds.width <= 0f) {
      homeLogoVisible = true
      ObjectAnimator.ofFloat(splashScreenView, View.ALPHA, 1f, 0f).apply {
        this.interpolator = interpolator
        duration = 200L
        doOnEnd { splashScreenView.remove() }
        start()
      }
      return
    }

    val imageView = iconView as? ImageView
    val drawable = imageView?.drawable
    val drawnWidthPx: Float
    val drawnCenterXInView: Float
    val drawnCenterYInView: Float
    if (imageView != null && drawable != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
      val mapped = RectF(0f, 0f, drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
      imageView.imageMatrix.mapRect(mapped)
      if (mapped.width() > 1f) {
        drawnWidthPx = mapped.width()
        drawnCenterXInView = imageView.paddingLeft + mapped.centerX()
        drawnCenterYInView = imageView.paddingTop + mapped.centerY()
      } else {
        drawnWidthPx = iconView.width.toFloat()
        drawnCenterXInView = iconView.width / 2f
        drawnCenterYInView = iconView.height / 2f
      }
    } else {
      drawnWidthPx = iconView.width.toFloat()
      drawnCenterXInView = iconView.width / 2f
      drawnCenterYInView = iconView.height / 2f
    }

    val splashCircleDiameterPx = drawnWidthPx * (72f / 108f)
    val targetScale = (targetBounds.width / splashCircleDiameterPx).coerceIn(0.45f, 2.5f)

    val iconLoc = IntArray(2)
    iconView.getLocationInWindow(iconLoc)
    val splashCenterX = iconLoc[0] + drawnCenterXInView
    val splashCenterY = iconLoc[1] + drawnCenterYInView
    val deltaX = targetBounds.center.x - splashCenterX
    val deltaY = targetBounds.center.y - splashCenterY

    iconView.pivotX = drawnCenterXInView
    iconView.pivotY = drawnCenterYInView

    val morphDuration = 260L
    val morphSet =
      AnimatorSet().apply {
        playTogether(
          ObjectAnimator.ofFloat(iconView, View.SCALE_X, iconView.scaleX, targetScale),
          ObjectAnimator.ofFloat(iconView, View.SCALE_Y, iconView.scaleY, targetScale),
          ObjectAnimator.ofFloat(iconView, View.TRANSLATION_X, iconView.translationX, deltaX),
          ObjectAnimator.ofFloat(iconView, View.TRANSLATION_Y, iconView.translationY, deltaY),
        )
        this.interpolator = interpolator
        duration = morphDuration
      }

    val bgDrawable = splashScreenView.background?.mutate()
    if (bgDrawable != null) {
      splashScreenView.background = bgDrawable
      ObjectAnimator.ofInt(bgDrawable, "alpha", 255, 0).apply {
        this.interpolator = interpolator
        duration = 180L
        start()
      }
    }

    splashScreenView.postDelayed({
      homeLogoVisible = true
      val fadeTarget: View = if (bgDrawable != null) iconView else splashScreenView
      ObjectAnimator.ofFloat(fadeTarget, View.ALPHA, 1f, 0f).apply {
        this.interpolator = interpolator
        duration = 110L
        doOnEnd { splashScreenView.remove() }
        start()
      }
    }, morphDuration - 60L)

    morphSet.start()
  }
}
