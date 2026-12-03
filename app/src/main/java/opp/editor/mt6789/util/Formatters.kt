package opp.editor.mt6789.util

import java.util.Locale

object Formatters {

  fun formatMv(volt10uV: Int): String = formatMv(volt10uV.toLong())

  fun formatMv(volt10uV: Long): String {
    val whole = volt10uV / 100L
    val frac = volt10uV % 100L
    return if (frac == 0L) {
      "$whole mV"
    } else {
      val trimmed = String.format(Locale.US, "%.2f", volt10uV / 100.0).trimEnd('0').trimEnd('.')
      "$trimmed mV"
    }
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

  fun formatKhzToMhz(freqKhz: Long): String {
    val whole = freqKhz / 1000L
    val rem = freqKhz % 1000L
    return if (rem == 0L) {
      "$whole MHz"
    } else {
      val trimmed = String.format(Locale.US, "%.3f", freqKhz / 1000.0).trimEnd('0').trimEnd('.')
      "$trimmed MHz"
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
}
