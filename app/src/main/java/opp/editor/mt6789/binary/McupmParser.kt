package opp.editor.mt6789.binary

import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult

object McupmCodec {
  const val EXPECTED_FILE_SIZE = 126_976
  const val ENTRY_STRIDE_BYTES = 12
  const val MAX_FREQ_MHZ = 0xFFF // 4095
  const val MAX_VOLT_10UV = 0x1FFFF // 131071
  const val MAX_POSDIV = 2

  data class DecodedWord0(
    val freqMhz: Int,
    val volt: Int,
    val posdiv: Int,
  )

  fun decodeWord0(word0: Int): DecodedWord0 {
    val freqMhz = word0 and 0xFFF
    val volt = (word0 ushr 12) and 0x1FFFF
    val posdiv = (word0 ushr 29) and 0x7
    return DecodedWord0(freqMhz = freqMhz, volt = volt, posdiv = posdiv)
  }

  fun encodeWord0(freqMhz: Int, volt: Int, posdiv: Int): Int {
    return ((posdiv and 0x7) shl 29) or
      ((volt and 0x1FFFF) shl 12) or
      (freqMhz and 0xFFF)
  }
}

object McupmParser {

  fun parse(fileName: String, rawBytes: ByteArray): ParseResult {
    if (rawBytes.size != McupmCodec.EXPECTED_FILE_SIZE) {
      return ParseResult.Error(
        title = "Unsupported file",
        detail =
          "Expected ${McupmCodec.EXPECTED_FILE_SIZE} bytes for mcupm.img, " +
            "got ${rawBytes.size} bytes.",
      )
    }

    val buffer = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
    val tables = mutableListOf<CpuOppTable>()

    for (cluster in CpuCluster.entries) {
      val entries = ArrayList<CpuOppEntry>(cluster.entryCount)
      val tableAnchorWord0 = buffer.getInt(cluster.entry0Offset)
      val anchorMatchedStock = tableAnchorWord0 == cluster.stockAnchor

      for (i in 0 until cluster.entryCount) {
        val offset = cluster.entry0Offset + i * McupmCodec.ENTRY_STRIDE_BYTES
        val word0 = buffer.getInt(offset)
        val pwrA = buffer.getInt(offset + 4)
        val pwrB = buffer.getInt(offset + 8)
        val decoded = McupmCodec.decodeWord0(word0)

        entries.add(
          CpuOppEntry(
            index = i,
            fileOffset = offset,
            freqMhz = decoded.freqMhz,
            volt = decoded.volt,
            posdiv = decoded.posdiv,
            pwrA = pwrA,
            pwrB = pwrB,
            originalWord0 = word0,
            isDup = i == cluster.entryCount - 1,
          )
        )
      }

      tables.add(
        CpuOppTable(
          cluster = cluster,
          entries = entries,
          anchorMatchedStock = anchorMatchedStock,
        )
      )
    }

    val allStockAnchorsMatch = tables.all { it.anchorMatchedStock }
    if (!allStockAnchorsMatch && !matchesModdedMcupmStructure(tables)) {
      return ParseResult.Error(
        title = "Unsupported file",
        detail =
          "Anchor mismatch at 0x17370 / 0x1749C / 0x17568 and contents do not match " +
            "a valid tinysys-mcupm OPP table layout.",
      )
    }

    return ParseResult.Success(
      OppDocument.CpuMcupmDocument(
        fileName = fileName,
        originalBytes = rawBytes.copyOf(),
        tables = tables,
        stockAnchorsMatched = allStockAnchorsMatch,
      )
    )
  }

  private fun matchesModdedMcupmStructure(tables: List<CpuOppTable>): Boolean {
    for (table in tables) {
      val entries = table.entries
      if (entries.size < 2) return false
      for (i in entries.indices) {
        val entry = entries[i]
        if (entry.posdiv !in 0..McupmCodec.MAX_POSDIV) return false
        if (entry.freqMhz !in 100..McupmCodec.MAX_FREQ_MHZ) return false
        if (entry.volt !in 30_000..McupmCodec.MAX_VOLT_10UV) return false
        if (table.cluster.isBus && entry.pwrA != 0) return false
        if (i > 0 && entries[i - 1].freqMhz < entry.freqMhz) return false
      }
      val last = entries.last()
      val prev = entries[entries.size - 2]
      if (last.word0 != prev.word0) return false
    }
    return true
  }

  fun exportBytes(document: OppDocument.CpuMcupmDocument): ByteArray {
    val out = document.originalBytes.copyOf()
    val buffer = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    for (table in document.tables) {
      for (entry in table.entries) {
        if (entry.isModified) {
          buffer.putInt(entry.fileOffset, entry.word0)
        }
      }
    }
    return out
  }
}
