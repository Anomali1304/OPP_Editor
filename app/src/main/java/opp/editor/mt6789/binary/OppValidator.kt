package opp.editor.mt6789.binary

import kotlin.math.abs
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.util.Formatters

data class ValidationResult(
  val isValid: Boolean,
  val errorMessage: String? = null,
  val warnings: List<String> = emptyList(),
)

object OppValidator {

  private const val MAX_U32 = 0xFFFF_FFFFL
  const val VOLT_STEP_10UV = 625L
  const val GPU_HIGH_VOLT_WARN_10UV = 100_000L
  const val GPU_CUSTOM_MIN_FREQ_KHZ = 187_500L
  const val GPU_CUSTOM_MAX_FREQ_KHZ = 1_750_000L // 1750 MHz
  const val GPU_CUSTOM_MIN_VOLT_10UV = 50_000L
  const val GPU_CUSTOM_MAX_VOLT_10UV = 120_000L // 1200 mV
  const val GPU_MAX_VSRAM_STEP_10UV = 20_000L

  const val MAX_CPU_VOLT_10UV = 120_000 // 1200 mV
  const val MIN_CPU_VOLT_10UV = 45_000 // 450 mV
  const val MIN_CPU_FREQ_MHZ = 100

  fun roundVoltStep(volt10uV: Int): Int {
    if (volt10uV <= 0) return 0
    return (((volt10uV + 312) / 625) * 625).coerceIn(0, McupmCodec.MAX_VOLT_10UV)
  }

  fun roundVoltStep(volt10uV: Long): Long {
    if (volt10uV <= 0L) return 0L
    return ((volt10uV + 312L) / 625L) * 625L
  }

  fun getMaxFreqMhz(cluster: CpuCluster): Int = when (cluster) {
    CpuCluster.BUS -> 4000
    CpuCluster.LITTLE_CPU, CpuCluster.BIG_CPU -> 2725
  }

  fun getMinFreqMhz(table: CpuOppTable): Int {
    val last = table.visibleEntries.lastOrNull() ?: return MIN_CPU_FREQ_MHZ
    return McupmCodec.decodeWord0(last.originalWord0).freqMhz.coerceIn(1, getMaxFreqMhz(table.cluster))
  }

  fun getMinVolt10uV(table: CpuOppTable): Int {
    val last = table.visibleEntries.lastOrNull() ?: return MIN_CPU_VOLT_10UV
    return McupmCodec.decodeWord0(last.originalWord0).volt.coerceIn(1, MAX_CPU_VOLT_10UV)
  }

  fun validateCpuEdit(
    table: CpuOppTable,
    index: Int,
    freqMhz: Int,
    volt: Int,
    posdiv: Int,
  ): ValidationResult {
    if (index < 0 || index >= table.entries.size) {
      return ValidationResult(false, "Row index $index out of range.")
    }
    val minFreq = getMinFreqMhz(table)
    val maxFreq = getMaxFreqMhz(table.cluster)
    if (freqMhz < minFreq) {
      return ValidationResult(
        false,
        "Below lower limit: stock bottom OPP is $minFreq MHz.",
      )
    }
    if (freqMhz > maxFreq) {
      return ValidationResult(
        false,
        "Exceeds upper limit: maximum is $maxFreq MHz.",
      )
    }
    val minVolt = getMinVolt10uV(table)
    if (volt < minVolt) {
      return ValidationResult(
        false,
        "Below lower limit: stock bottom voltage is ${Formatters.formatMv(minVolt)}.",
      )
    }
    if (volt > MAX_CPU_VOLT_10UV) {
      return ValidationResult(
        false,
        "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(MAX_CPU_VOLT_10UV)}.",
      )
    }
    if (posdiv !in 0..McupmCodec.MAX_POSDIV) {
      return ValidationResult(false, "Invalid frequency divider.")
    }

    val entries = table.entries
    if (index > 0) {
      val prevFreq = entries[index - 1].freqMhz
      if (freqMhz > prevFreq) {
        return ValidationResult(
          false,
          "Cannot exceed row #${index - 1} ($prevFreq MHz).",
        )
      }
    }
    val skipLastDup = entries.lastOrNull()?.isDup == true && index == entries.size - 2
    val nextCheckIndex = if (skipLastDup) entries.size else index + 1
    if (nextCheckIndex < entries.size) {
      val nextFreq = entries[nextCheckIndex].freqMhz
      if (freqMhz < nextFreq) {
        return ValidationResult(
          false,
          "Cannot be lower than row #$nextCheckIndex ($nextFreq MHz).",
        )
      }
    }
    return ValidationResult(true)
  }

  fun collectGpuWarnings(
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    nextRowVolt: Long? = null,
  ): List<String> {
    val warnings = ArrayList<String>(6)
    if (vsram < volt) {
      warnings += "VSRAM (${Formatters.formatMv(vsram)}) is below voltage (${Formatters.formatMv(volt)})."
    }
    if (freqKhz !in GPU_CUSTOM_MIN_FREQ_KHZ..GPU_CUSTOM_MAX_FREQ_KHZ) {
      warnings +=
        "Frequency ${Formatters.formatKhzToMhz(freqKhz)} is outside recommended range (${Formatters.formatKhzToMhz(GPU_CUSTOM_MIN_FREQ_KHZ)}–${Formatters.formatKhzToMhz(GPU_CUSTOM_MAX_FREQ_KHZ)})."
    }
    if (volt !in GPU_CUSTOM_MIN_VOLT_10UV..GPU_CUSTOM_MAX_VOLT_10UV) {
      warnings +=
        "Voltage ${Formatters.formatMv(volt)} is outside recommended range (${Formatters.formatMv(GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(GPU_CUSTOM_MAX_VOLT_10UV)})."
    }
    if (vsram !in GPU_CUSTOM_MIN_VOLT_10UV..GPU_CUSTOM_MAX_VOLT_10UV) {
      warnings +=
        "VSRAM ${Formatters.formatMv(vsram)} is outside recommended range (${Formatters.formatMv(GPU_CUSTOM_MIN_VOLT_10UV)}–${Formatters.formatMv(GPU_CUSTOM_MAX_VOLT_10UV)})."
    }
    if (volt > GPU_HIGH_VOLT_WARN_10UV) {
      warnings += "High voltage (> 1000 mV): heat and chip risk."
    }
    if (nextRowVolt != null && volt < nextRowVolt) {
      warnings +=
        "Voltage (${Formatters.formatMv(volt)}) is lower than next lower-frequency level (${Formatters.formatMv(nextRowVolt)})."
    }
    if (abs(vsram - volt) > GPU_MAX_VSRAM_STEP_10UV) {
      warnings +=
        "Voltage difference exceeds 200 mV safety limit."
    }
    return warnings
  }

  fun collectGpuEntryWarnings(entry: GpuOppEntry, nextRowVolt: Long? = null): List<String> =
    collectGpuWarnings(
      freqKhz = entry.freqKhz,
      volt = entry.volt,
      vsram = entry.vsram,
      nextRowVolt = nextRowVolt,
    )

  fun validateGpuEdit(
    entries: List<GpuOppEntry>,
    index: Int,
    freqKhz: Long,
    volt: Long,
    vsram: Long,
    posdiv: Long,
    vaging: Long,
    power: Long = 0L,
  ): ValidationResult {
    if (entries.size != Elf64GpuParser.EXPECTED_ENTRY_COUNT) {
      return ValidationResult(
        false,
        "GPU entry count must stay ${Elf64GpuParser.EXPECTED_ENTRY_COUNT} (found ${entries.size}).",
      )
    }
    if (index < 0 || index >= entries.size) {
      return ValidationResult(false, "Row index $index out of range.")
    }
    if (freqKhz < GPU_CUSTOM_MIN_FREQ_KHZ) {
      return ValidationResult(
        false,
        "Below lower limit: minimum is ${Formatters.formatKhzToMhz(GPU_CUSTOM_MIN_FREQ_KHZ)}.",
      )
    }
    if (freqKhz > GPU_CUSTOM_MAX_FREQ_KHZ) {
      return ValidationResult(
        false,
        "Exceeds upper limit: maximum is ${Formatters.formatKhzToMhz(GPU_CUSTOM_MAX_FREQ_KHZ)}.",
      )
    }
    if (volt < GPU_CUSTOM_MIN_VOLT_10UV) {
      return ValidationResult(
        false,
        "Below lower limit: minimum voltage is ${Formatters.formatMv(GPU_CUSTOM_MIN_VOLT_10UV)}.",
      )
    }
    if (volt > GPU_CUSTOM_MAX_VOLT_10UV) {
      return ValidationResult(
        false,
        "Exceeds upper limit: maximum voltage is ${Formatters.formatMv(GPU_CUSTOM_MAX_VOLT_10UV)}.",
      )
    }
    if (vsram < GPU_CUSTOM_MIN_VOLT_10UV) {
      return ValidationResult(
        false,
        "Below lower limit: minimum VSRAM is ${Formatters.formatMv(GPU_CUSTOM_MIN_VOLT_10UV)}.",
      )
    }
    if (vsram > GPU_CUSTOM_MAX_VOLT_10UV) {
      return ValidationResult(
        false,
        "Exceeds upper limit: maximum VSRAM is ${Formatters.formatMv(GPU_CUSTOM_MAX_VOLT_10UV)}.",
      )
    }
    if (posdiv !in 0L..MAX_U32) {
      return ValidationResult(false, "Divider value is out of range.")
    }
    if (vaging !in 0L..MAX_U32) {
      return ValidationResult(false, "Aging offset is out of range.")
    }
    if (power !in 0L..MAX_U32) {
      return ValidationResult(false, "Power value is out of range.")
    }

    if (index > 0) {
      val prevFreq = entries[index - 1].freqKhz
      if (freqKhz > prevFreq) {
        return ValidationResult(
          false,
          "Cannot exceed row #${index - 1} (${Formatters.formatKhzToMhz(prevFreq)}).",
        )
      }
    }
    if (index + 1 < entries.size) {
      val nextFreq = entries[index + 1].freqKhz
      if (freqKhz < nextFreq) {
        return ValidationResult(
          false,
          "Cannot be lower than row #${index + 1} (${Formatters.formatKhzToMhz(nextFreq)}).",
        )
      }
    }
    val nextRowVolt = entries.getOrNull(index + 1)?.volt
    return ValidationResult(
      isValid = true,
      warnings =
        collectGpuWarnings(
          freqKhz = freqKhz,
          volt = volt,
          vsram = vsram,
          nextRowVolt = nextRowVolt,
        ),
    )
  }

  fun validateDocument(document: OppDocument): ValidationResult {
    return when (document) {
      is OppDocument.CpuMcupmDocument -> {
        for (table in document.tables) {
          val entries = table.entries
          val minFreq = getMinFreqMhz(table)
          val maxFreq = getMaxFreqMhz(table.cluster)
          val minVolt = getMinVolt10uV(table)
          for (i in entries.indices) {
            val e = entries[i]
            if (e.freqMhz !in minFreq..maxFreq) {
              return ValidationResult(
                false,
                "${table.cluster.shortTitle} #$i: freq must stay between $minFreq and $maxFreq MHz.",
              )
            }
            if (e.volt !in minVolt..MAX_CPU_VOLT_10UV) {
              return ValidationResult(
                false,
                "${table.cluster.shortTitle} #$i: volt must stay between ${Formatters.formatMv(minVolt)} and ${Formatters.formatMv(MAX_CPU_VOLT_10UV)}.",
              )
            }
            if (e.posdiv !in 0..McupmCodec.MAX_POSDIV) {
              return ValidationResult(false, "${table.cluster.shortTitle} #$i: invalid posdiv.")
            }
            if (i > 0 && entries[i - 1].freqMhz < e.freqMhz) {
              return ValidationResult(
                false,
                "${table.cluster.shortTitle} #$i: frequency increases (${entries[i - 1].freqMhz} -> ${e.freqMhz}).",
              )
            }
          }
          if (entries.size >= 2 && entries.last().isDup) {
            val last = entries.last()
            val prev = entries[entries.size - 2]
            if (last.word0 != prev.word0) {
              return ValidationResult(
                false,
                "${table.cluster.shortTitle}: last dup row must mirror row #${entries.size - 2}.",
              )
            }
          }
        }
        ValidationResult(
          isValid = true,
          warnings = McupmParser.collectMirrorWarnings(document),
        )
      }
      is OppDocument.GpuFreqDocument -> {
        val entries = document.entries
        if (entries.size != Elf64GpuParser.EXPECTED_ENTRY_COUNT) {
          return ValidationResult(
            false,
            "GPU entry count must stay ${Elf64GpuParser.EXPECTED_ENTRY_COUNT} (found ${entries.size}).",
          )
        }
        val allWarnings = ArrayList<String>()
        for (i in entries.indices) {
          val e = entries[i]
          if (
            e.freqKhz !in 0L..MAX_U32 ||
              e.volt !in 0L..MAX_U32 ||
              e.vsram !in 0L..MAX_U32 ||
              e.posdiv !in 0L..MAX_U32 ||
              e.vaging !in 0L..MAX_U32 ||
              e.power !in 0L..MAX_U32
          ) {
            return ValidationResult(false, "GPU #$i: value out of u32 bounds.")
          }
          if (i > 0 && entries[i - 1].freqKhz < e.freqKhz) {
            return ValidationResult(
              false,
              "GPU #$i: frequency increases (${entries[i - 1].freqKhz} -> ${e.freqKhz}).",
            )
          }
          val rowWarnings = collectGpuEntryWarnings(e, entries.getOrNull(i + 1)?.volt)
          if (rowWarnings.isNotEmpty() && (e.isModified || i == 0)) {
            rowWarnings.forEach { msg -> allWarnings += "#${i.toString().padStart(2, '0')}: $msg" }
          }
        }
        ValidationResult(isValid = true, warnings = allWarnings.distinct())
      }
    }
  }
}
