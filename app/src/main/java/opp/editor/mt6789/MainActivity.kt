package opp.editor.mt6789

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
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
      splashScreen.setOnExitAnimationListener { splashView ->
        val fadeOut = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f)
        val scaleX = ObjectAnimator.ofFloat(splashView, View.SCALE_X, 1f, 1.05f)
        val scaleY = ObjectAnimator.ofFloat(splashView, View.SCALE_Y, 1f, 1.05f)
        AnimatorSet().apply {
          playTogether(fadeOut, scaleX, scaleY)
          duration = 200L
          interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
          doOnEnd { splashView.remove() }
          start()
        }
      }
    }
    setContent { OppEditorApp() }
  }
}
