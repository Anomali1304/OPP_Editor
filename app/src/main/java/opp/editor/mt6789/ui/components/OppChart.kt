package opp.editor.mt6789.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import opp.editor.mt6789.util.Formatters

@Composable
fun OppLineChart(
  points: List<Pair<Float, Float>>, // Pair(freqMhz, voltMv)
  originalPoints: List<Pair<Float, Float>>?,
  modifier: Modifier = Modifier,
  xAxisLabel: String = "MHz",
  yAxisLabel: String = "V",
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val originalColor = MaterialTheme.colorScheme.outline
  val surfaceVariant = MaterialTheme.colorScheme.surfaceContainerHighest
  val textColor = MaterialTheme.colorScheme.onSurfaceVariant

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxWidth().height(160.dp),
  ) {
    if (points.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No chart data available", style = MaterialTheme.typography.bodySmall, color = textColor)
      }
      return@Surface
    }

    val minX = points.minOf { it.first }
    val maxX = points.maxOf { it.first }
    val minY = points.minOf { it.second }
    val maxY = points.maxOf { it.second }

    val rangeX = (maxX - minX).coerceAtLeast(1f)
    val rangeY = (maxY - minY).coerceAtLeast(1f)

    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Draw horizontal grid lines
        val stepsY = 4
        for (i in 0..stepsY) {
          val y = h * i / stepsY
          drawLine(
            color = surfaceVariant,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1.dp.toPx(),
          )
        }

        // Draw original points path if present
        if (!originalPoints.isNullOrEmpty() && originalPoints.size == points.size) {
          val origPath = Path()
          originalPoints.forEachIndexed { idx, pt ->
            val x = ((pt.first - minX) / rangeX) * w
            val y = h - ((pt.second - minY) / rangeY) * h
            if (idx == 0) origPath.moveTo(x, y) else origPath.lineTo(x, y)
          }
          drawPath(
            path = origPath,
            color = originalColor,
            style = Stroke(width = 1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))),
          )
        }

        // Draw current points path
        val path = Path()
        val coords = mutableListOf<Offset>()
        points.forEachIndexed { idx, pt ->
          val x = ((pt.first - minX) / rangeX) * w
          val y = h - ((pt.second - minY) / rangeY) * h
          coords.add(Offset(x, y))
          if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
          path = path,
          color = primaryColor,
          style = Stroke(width = 2.5.dp.toPx()),
        )

        // Draw points
        coords.forEach { pt ->
          drawCircle(
            color = primaryColor,
            radius = 3.5.dp.toPx(),
            center = pt,
          )
          drawCircle(
            color = Color.White,
            radius = 1.5.dp.toPx(),
            center = pt,
          )
        }
      }
    }
  }
}
