package opp.editor.mt6789.util

import java.util.Locale
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument

object Formatters {

  fun formatMv(volt10uV: Int): String = formatMv(volt10uV.toLong())

  fun formatMv(volt10uV: Long): String = "${formatMvValue(volt10uV)} mV"

  fun formatMvValue(volt10uV: Int): String = formatMvValue(volt10uV.toLong())

  fun formatMvValue(volt10uV: Long): String {
    val whole = volt10uV / 100L
    val frac = kotlin.math.abs(volt10uV % 100L)
    return if (frac == 0L) {
      whole.toString()
    } else {
      String.format(Locale.US, "%.2f", volt10uV / 100.0).trimEnd('0').trimEnd('.')
    }
  }

  fun formatSignedDeltaMv(current10uV: Long, orig10uV: Long): String {
    val diff = current10uV - orig10uV
    val sign = if (diff >= 0) "+" else ""
    return "$sign${formatMvValue(diff)} mV"
  }

  fun parseMvTo10uV(input: String): Long? {
    val normalized = input.trim().replace(',', '.')
    val mv = normalized.toDoubleOrNull() ?: return null
    if (!mv.isFinite() || mv < 0.0) return null
    return kotlin.math.round(mv * 100.0).toLong()
  }

  fun formatHex32(word: Int): String {
    val u = word.toLong() and 0xFFFF_FFFFL
    return "0x" + u.toString(16).uppercase(Locale.US).padStart(8, '0')
  }

  fun formatHex32(word: Long): String {
    val u = word and 0xFFFF_FFFFL
    return "0x" + u.toString(16).uppercase(Locale.US).padStart(8, '0')
  }

  fun formatHexOffset(offset: Long): String {
    return "0x" + offset.toString(16).uppercase(Locale.US).padStart(4, '0')
  }

  fun formatHexOffset(offset: Int): String = formatHexOffset(offset.toLong() and 0xFFFF_FFFFL)

  fun formatKhzToMhz(freqKhz: Long): String = "${formatMhzValueFromKhz(freqKhz)} MHz"

  fun formatMhzValueFromKhz(freqKhz: Long): String {
    val whole = freqKhz / 1000L
    val rem = freqKhz % 1000L
    return if (rem == 0L) {
      whole.toString()
    } else {
      String.format(Locale.US, "%.3f", freqKhz / 1000.0).trimEnd('0').trimEnd('.')
    }
  }

  fun parseMhzToKhz(input: String): Long? {
    val normalized = input.trim().replace(',', '.')
    val mhz = normalized.toDoubleOrNull() ?: return null
    if (!mhz.isFinite() || mhz < 0.0) return null
    return kotlin.math.round(mhz * 1000.0).toLong()
  }

  fun formatFileSize(bytes: Long): String {
    return when {
      bytes < 1024L -> "$bytes B"
      bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
      else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
  }

  fun formatLeU32Bytes(word: Long): String {
    val u = word and 0xFFFF_FFFFL
    val b0 = (u and 0xFFL).toInt()
    val b1 = ((u shr 8) and 0xFFL).toInt()
    val b2 = ((u shr 16) and 0xFFL).toInt()
    val b3 = ((u shr 24) and 0xFFL).toInt()
    return String.format(Locale.US, "%02X%02X%02X%02X", b0, b1, b2, b3)
  }

  fun formatGpuRawHex(
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long,
    vaging: Long,
    power: Long,
  ): String {
    return listOf(freqKhz, volt, vsram, posdiv, vaging, power)
      .joinToString(" ") { formatLeU32Bytes(it) }
  }

  fun buildModFilename(originalName: String): String {
    val trimmed = originalName.trim().ifEmpty { "opp_binary" }
    val dotIndex = trimmed.lastIndexOf('.')
    return if (dotIndex > 0 && dotIndex < trimmed.length - 1) {
      val base = trimmed.substring(0, dotIndex)
      val ext = trimmed.substring(dotIndex + 1)
      if (base.endsWith("_mod")) trimmed else "${base}_mod.$ext"
    } else {
      if (trimmed.endsWith("_mod")) trimmed else "${trimmed}_mod"
    }
  }

  fun buildFreqExportFilename(document: OppDocument): String {
    val ext =
      document.fileName
        .trim()
        .substringAfterLast('.', "")
        .takeIf { it.isNotEmpty() && !it.contains('/') }
    return when (document) {
      is OppDocument.CpuMcupmDocument -> {
        val littleMax =
          document.tables.firstOrNull { it.cluster == CpuCluster.LITTLE_CPU }
            ?.entries?.maxOfOrNull { it.freqMhz } ?: 0
        val bigMax =
          document.tables.firstOrNull { it.cluster == CpuCluster.BIG_CPU }
            ?.entries?.maxOfOrNull { it.freqMhz } ?: 0
        val busMax =
          document.tables.firstOrNull { it.cluster == CpuCluster.BUS }
            ?.entries?.maxOfOrNull { it.freqMhz } ?: 0
        val effectiveExt = ext ?: "img"
        "L${littleMax}_B${bigMax}_BUS${busMax}.$effectiveExt"
      }
      is OppDocument.GpuFreqDocument -> {
        val topEntry = document.entries.maxByOrNull { it.freqKhz }
        val gpuMaxKhz = topEntry?.freqKhz ?: 0L
        val gpuVolt10uV = topEntry?.volt ?: 0L
        val gpuMaxStr = formatMhzValueFromKhz(gpuMaxKhz)
        val gpuVoltStr = formatMvValue(gpuVolt10uV)
        val effectiveExt = ext ?: "ko"
        "GPU${gpuMaxStr}_${gpuVoltStr}mV.$effectiveExt"
      }
    }
  }
}
