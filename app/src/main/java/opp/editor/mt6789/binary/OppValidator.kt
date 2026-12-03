package opp.editor.mt6789.binary

import kotlin.math.abs
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.model.OppDocument

data class ValidationResult(
  val isValid: Boolean,
  val errorMessage: String? = null,
  val warnings: List<String> = emptyList(),
)

object OppValidator {

  private const val MAX_U32 = 0xFFFF_FFFFL
  const val GPU_CUSTOM_MIN_FREQ_KHZ = 187_500L
  const val GPU_CUSTOM_MAX_FREQ_KHZ = 1_900_000L
  const val GPU_CUSTOM_MIN_VOLT_10UV = 50_000L
  const val GPU_CUSTOM_MAX_VOLT_10UV = 129_300L
  const val GPU_MAX_VSRAM_STEP_10UV = 20_000L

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
    if (freqMhz !in 1..McupmCodec.MAX_FREQ_MHZ) {
      return ValidationResult(
        false,
        "Frequency must fit in 12 bits (1–${McupmCodec.MAX_FREQ_MHZ} MHz).",
      )
    }
    if (volt !in 1..McupmCodec.MAX_VOLT_10UV) {
      return ValidationResult(
        false,
        "Voltage must fit in 17 bits (1–${McupmCodec.MAX_VOLT_10UV} in 10 µV units).",
      )
    }
    if (posdiv !in 0..McupmCodec.MAX_POSDIV) {
      return ValidationResult(false, "posdiv must be 0, 1, or 2.")
    }

    val entries = table.entries
    if (index > 0) {
      val prevFreq = entries[index - 1].freqMhz
      if (freqMhz > prevFreq) {
        return ValidationResult(
          false,
          "Frequency must be non-increasing: cannot exceed row #${index - 1} ($prevFreq MHz).",
        )
      }
    }
    val nextCheckIndex = if (index == entries.size - 2) entries.size else index + 1
    if (nextCheckIndex < entries.size) {
      val nextFreq = entries[nextCheckIndex].freqMhz
      if (freqMhz < nextFreq) {
        return ValidationResult(
          false,
          "Frequency must be non-increasing: cannot be below row #$nextCheckIndex ($nextFreq MHz).",
        )
      }
    }
    return ValidationResult(true)
  }

  fun collectGpuWarnings(
    freqKhz: Long,
    volt: Long,
    vsram: Long,
  ): List<String> {
    val warnings = ArrayList<String>(4)
    if (vsram < volt) {
      warnings += "vsram ($vsram) is below volt ($volt); driver expects vsram >= volt."
    }
    if (freqKhz !in GPU_CUSTOM_MIN_FREQ_KHZ..GPU_CUSTOM_MAX_FREQ_KHZ) {
      warnings +=
        "Frequency $freqKhz kHz is outside driver custom range ($GPU_CUSTOM_MIN_FREQ_KHZ–$GPU_CUSTOM_MAX_FREQ_KHZ kHz)."
    }
    if (volt !in GPU_CUSTOM_MIN_VOLT_10UV..GPU_CUSTOM_MAX_VOLT_10UV) {
      warnings +=
        "volt $volt is outside driver range ($GPU_CUSTOM_MIN_VOLT_10UV–$GPU_CUSTOM_MAX_VOLT_10UV)."
    }
    if (vsram !in GPU_CUSTOM_MIN_VOLT_10UV..GPU_CUSTOM_MAX_VOLT_10UV) {
      warnings +=
        "vsram $vsram is outside driver range ($GPU_CUSTOM_MIN_VOLT_10UV–$GPU_CUSTOM_MAX_VOLT_10UV)."
    }
    if (abs(vsram - volt) > GPU_MAX_VSRAM_STEP_10UV) {
      warnings +=
        "|vsram - volt| (${abs(vsram - volt)}) exceeds 20000 step limit (DTB regulator may also reject)."
    }
    return warnings
  }

  fun collectGpuEntryWarnings(entry: GpuOppEntry): List<String> =
    collectGpuWarnings(freqKhz = entry.freqKhz, volt = entry.volt, vsram = entry.vsram)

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
    if (freqKhz !in 0L..MAX_U32) {
      return ValidationResult(false, "Frequency (kHz) must fit in u32 (0–$MAX_U32).")
    }
    if (volt !in 0L..MAX_U32) {
      return ValidationResult(false, "volt must fit in u32 (0–$MAX_U32).")
    }
    if (vsram !in 0L..MAX_U32) {
      return ValidationResult(false, "vsram must fit in u32 (0–$MAX_U32).")
    }
    if (posdiv !in 0L..MAX_U32) {
      return ValidationResult(false, "posdiv must fit in u32 (0–$MAX_U32).")
    }
    if (vaging !in 0L..MAX_U32) {
      return ValidationResult(false, "vaging must fit in u32 (0–$MAX_U32).")
    }
    if (power !in 0L..MAX_U32) {
      return ValidationResult(false, "power must fit in u32 (0–$MAX_U32).")
    }

    if (index > 0) {
      val prevFreq = entries[index - 1].freqKhz
      if (freqKhz > prevFreq) {
        return ValidationResult(
          false,
          "Frequency must be non-increasing: cannot exceed row #${index - 1} ($prevFreq kHz).",
        )
      }
    }
    if (index + 1 < entries.size) {
      val nextFreq = entries[index + 1].freqKhz
      if (freqKhz < nextFreq) {
        return ValidationResult(
          false,
          "Frequency must be non-increasing: cannot be below row #${index + 1} ($nextFreq kHz).",
        )
      }
    }
    return ValidationResult(
      isValid = true,
      warnings = collectGpuWarnings(freqKhz = freqKhz, volt = volt, vsram = vsram),
    )
  }

  fun validateDocument(document: OppDocument): ValidationResult {
    return when (document) {
      is OppDocument.CpuMcupmDocument -> {
        for (table in document.tables) {
          val entries = table.entries
          for (i in entries.indices) {
            val e = entries[i]
            if (e.freqMhz !in 1..McupmCodec.MAX_FREQ_MHZ) {
              return ValidationResult(false, "${table.cluster.shortTitle} #$i: invalid freq.")
            }
            if (e.volt !in 1..McupmCodec.MAX_VOLT_10UV) {
              return ValidationResult(false, "${table.cluster.shortTitle} #$i: volt overflows 17 bits.")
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
          if (entries.size >= 2) {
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
        ValidationResult(true)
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
          val rowWarnings = collectGpuEntryWarnings(e)
          if (rowWarnings.isNotEmpty() && (e.isModified || i == 0)) {
            rowWarnings.forEach { msg -> allWarnings += "#${i.toString().padStart(2, '0')}: $msg" }
          }
        }
        ValidationResult(isValid = true, warnings = allWarnings.distinct())
      }
    }
  }
}
