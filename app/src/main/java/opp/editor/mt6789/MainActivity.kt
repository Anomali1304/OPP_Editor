package opp.editor.mt6789

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.animation.doOnEnd
import opp.editor.mt6789.ui.OppEditorApp

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      splashScreen.setOnExitAnimationListener { splashScreenView ->
        val iconView = splashScreenView.iconView
        val interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
        val iconAnim =
          ObjectAnimator.ofPropertyValuesHolder(
            iconView,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.06f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.06f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0f),
          ).apply {
            this.interpolator = interpolator
            duration = 260L
          }
        val viewAnim =
          ObjectAnimator.ofFloat(splashScreenView, View.ALPHA, 1f, 0f).apply {
            this.interpolator = interpolator
            duration = 260L
            doOnEnd { splashScreenView.remove() }
          }
        iconAnim.start()
        viewAnim.start()
      }
    }
    setContent { OppEditorApp() }
  }
}
