package opp.editor.mt6789

import android.animation.ObjectAnimator
import android.os.Build
import android.os.Bundle
import android.view.View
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
        ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
          duration = 150L
          doOnEnd { splashView.remove() }
          start()
        }
      }
    }
    setContent { OppEditorApp() }
  }
}
