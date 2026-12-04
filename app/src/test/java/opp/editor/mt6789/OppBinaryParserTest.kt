package opp.editor.mt6789

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.binary.Elf64GpuParser
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.binary.OppValidator
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.util.Formatters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OppBinaryParserTest {

  @Test
  fun `mcupm codec matches stock test vectors`() {
    assertEquals(0x186A07D0, McupmCodec.encodeWord0(2000, 100000, 0))
    assertEquals(0x186A0898, McupmCodec.encodeWord0(2200, 100000, 0))
    assertEquals(0x186A0604, McupmCodec.encodeWord0(1540, 100000, 0))

    val w1 = McupmCodec.encodeWord0(1450, 86250, 1)
    val d1 = McupmCodec.decodeWord0(w1)
    assertEquals(1450, d1.freqMhz)
    assertEquals(86250, d1.volt)
    assertEquals(1, d1.posdiv)

    val w2 = McupmCodec.encodeWord0(700, 66875, 2)
    val d2 = McupmCodec.decodeWord0(w2)
    assertEquals(700, d2.freqMhz)
    assertEquals(66875, d2.volt)
    assertEquals(2, d2.posdiv)
  }

  @Test
  fun `mcupm parser accepts stock and modded images and rejects bad files`() {
    val stockBytes = buildSyntheticMcupm(smallTop = 2000, bigTop = 2200, busTop = 1540)
    val parsed = McupmParser.parse("mcupm.img", stockBytes)
    assertTrue(parsed is ParseResult.Success)
    val doc = (parsed as ParseResult.Success).document as OppDocument.CpuMcupmDocument
    assertTrue(doc.stockAnchorsMatched)
    assertEquals(3, doc.tables.size)
    assertEquals(25, doc.tables[0].entries.size)
    assertEquals(17, doc.tables[1].entries.size)
    assertEquals(18, doc.tables[2].entries.size)
    assertTrue(doc.tables[0].entries.last().isDup)

    val moddedBytes = buildSyntheticMcupm(smallTop = 2500, bigTop = 2700, busTop = 1700)
    val parsedMod = McupmParser.parse("mcupm_oc.img", moddedBytes)
    assertTrue(parsedMod is ParseResult.Success)
    val modDoc = (parsedMod as ParseResult.Success).document as OppDocument.CpuMcupmDocument
    assertFalse(modDoc.stockAnchorsMatched)
    assertEquals(2500, modDoc.tables[0].entries[0].freqMhz)

    val wrongSize = McupmParser.parse("bad.img", ByteArray(1024))
    assertTrue(wrongSize is ParseResult.Error)
    assertEquals("Unsupported file", (wrongSize as ParseResult.Error).title)

    val zeroed = McupmParser.parse("zero.img", ByteArray(McupmCodec.EXPECTED_FILE_SIZE))
    assertTrue(zeroed is ParseResult.Error)
  }

  @Test
  fun `mcupm export writes only changed word0 and preserves power words and size`() {
    val stockBytes = buildSyntheticMcupm(smallTop = 2000, bigTop = 2200, busTop = 1540)
    val doc = (McupmParser.parse("mcupm.img", stockBytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val updatedTables =
      doc.tables.map { tbl ->
        if (tbl.cluster != CpuCluster.LITTLE_CPU) tbl
        else {
          tbl.copy(
            entries =
              tbl.entries.mapIndexed { idx, entry ->
                if (idx == 0) entry.copy(freqMhz = 2100, volt = 102500) else entry
              }
          )
        }
      }
    val exported = McupmParser.exportBytes(doc.copy(tables = updatedTables))
    assertEquals(stockBytes.size, exported.size)

    val buf = ByteBuffer.wrap(exported).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(McupmCodec.encodeWord0(2100, 102500, 0), buf.getInt(CpuCluster.LITTLE_CPU.entry0Offset))
    assertEquals(0x11223344, buf.getInt(CpuCluster.LITTLE_CPU.entry0Offset + 4))
    assertEquals(0x55667788, buf.getInt(CpuCluster.LITTLE_CPU.entry0Offset + 8))
    assertArrayEquals(
      stockBytes.copyOfRange(CpuCluster.LITTLE_CPU.entry0Offset + 12, stockBytes.size),
      exported.copyOfRange(CpuCluster.LITTLE_CPU.entry0Offset + 12, exported.size),
    )
  }

  @Test
  fun `elf64 gpu parser locates g_default_gpu and related tables and selectively exports`() {
    val koBytes = buildSyntheticGpuKo()
    val parsed = Elf64GpuParser.parse("mtk_gpufreq_mt6789.ko", koBytes)
    assertTrue(parsed is ParseResult.Success)
    val doc = (parsed as ParseResult.Success).document as OppDocument.GpuFreqDocument
    assertEquals(0x1E10L, doc.tableOffset)
    assertEquals(1080L, doc.tableSize)
    assertEquals(45, doc.entries.size)

    val e0 = doc.entries[0]
    assertEquals(1_100_000L, e0.freqKhz)
    assertEquals(85_000L, e0.volt)
    assertEquals(85_000L, e0.vsram)
    assertEquals(1L, e0.posdiv)
    assertEquals(1875L, e0.vaging)

    val e44 = doc.entries[44]
    assertEquals(390_000L, e44.freqKhz)
    assertEquals(62_500L, e44.volt)
    assertEquals(75_000L, e44.vsram)
    assertEquals(2L, e44.posdiv)
    assertEquals(625L, e44.vaging)

    assertEquals(6, doc.relatedTables.size)
    assertTrue(doc.relatedTables.all { it.found })

    val updatedEntries =
      doc.entries.mapIndexed { idx, entry ->
        if (idx == 0) entry.copy(volt = 82_500L) else entry
      }
    val exported = Elf64GpuParser.exportBytes(doc.copy(entries = updatedEntries))
    assertEquals(koBytes.size, exported.size)
    val buf = ByteBuffer.wrap(exported).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(1_100_000, buf.getInt(0x1E10))
    assertEquals(82_500, buf.getInt(0x1E14))
    assertEquals(0, buf.getInt(0x1E24))

    assertEquals(85_000L - 1875L, e0.effectiveVolt)
    assertEquals(85_000L - 1875L, e0.effectiveVsram)
    assertEquals(62_500L - 625L, e44.effectiveVolt)
    assertEquals(75_000L, e44.effectiveVsram)

    // Entry with wrong st_size (!= 1080) must be rejected as "Unsupported file"
    val badSizeKo = buildSyntheticGpuKo(overrideGpuSize = 44 * 24)
    val badParsed = Elf64GpuParser.parse("bad_gpu.ko", badSizeKo)
    assertTrue(badParsed is ParseResult.Error)
    assertEquals("Unsupported file", (badParsed as ParseResult.Error).title)

    // Out-of-bounds GPU limits (max 1750 MHz / 1200 mV) must be rejected
    val outOfBoundsGpu =
      OppValidator.validateGpuEdit(
        entries = doc.entries,
        index = 0,
        freqKhz = 2_000_000L,
        volt = 135_000L,
        vsram = 110_000L,
        posdiv = 1L,
        vaging = 1875L,
        power = 0L,
      )
    assertFalse(outOfBoundsGpu.isValid)

    // Within custom bounds (1750 MHz, 1200 mV) with vsram < volt produces non-blocking warning
    val warnRes =
      OppValidator.validateGpuEdit(
        entries = doc.entries,
        index = 0,
        freqKhz = 1_750_000L,
        volt = 120_000L,
        vsram = 90_000L,
        posdiv = 1L,
        vaging = 1875L,
        power = 0L,
      )
    assertTrue(warnRes.isValid)
    assertTrue(warnRes.warnings.isNotEmpty())

    val errU32 =
      OppValidator.validateGpuEdit(
        entries = doc.entries,
        index = 0,
        freqKhz = 1_100_000L,
        volt = 0x1_0000_0000L,
        vsram = 85_000L,
        posdiv = 1L,
        vaging = 1875L,
        power = 0L,
      )
    assertFalse(errU32.isValid)

    val errOrder =
      OppValidator.validateGpuEdit(
        entries = doc.entries,
        index = 1,
        freqKhz = 1_200_000L,
        volt = 85_000L,
        vsram = 85_000L,
        posdiv = 1L,
        vaging = 1875L,
        power = 0L,
      )
    assertFalse(errOrder.isValid)
  }

  @Test
  fun `validator enforces non-increasing frequency and bit widths`() {
    val stockBytes = buildSyntheticMcupm(smallTop = 2000, bigTop = 2200, busTop = 1540)
    val doc = (McupmParser.parse("mcupm.img", stockBytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    val small = doc.tables.first()

    val invalidFreq = OppValidator.validateCpuEdit(small, 1, 2050, 98000, 0)
    assertFalse(invalidFreq.isValid)

    val invalidVolt = OppValidator.validateCpuEdit(small, 0, 2000, 140000, 0)
    assertFalse(invalidVolt.isValid)

    val valid = OppValidator.validateCpuEdit(small, 0, 2100, 100000, 0)
    assertTrue(valid.isValid)
  }

  @Test
  fun `formatters produce exact mV and _mod filenames`() {
    assertEquals("1000 mV", Formatters.formatMv(100000))
    assertEquals("862.5 mV", Formatters.formatMv(86250))
    assertEquals("668.75 mV", Formatters.formatMv(66875))
    assertEquals("862.5", Formatters.formatMvValue(86250))
    assertEquals(86250L, Formatters.parseMvTo10uV("862.5"))
    assertEquals(100000L, Formatters.parseMvTo10uV("1000"))
    assertEquals("1100 MHz", Formatters.formatKhzToMhz(1_100_000L))
    assertEquals("850.5", Formatters.formatMhzValueFromKhz(850_500L))
    assertEquals(850_500L, Formatters.parseMhzToKhz("850.5"))
    assertEquals("mcupm_mod.img", Formatters.buildModFilename("mcupm.img"))
    assertEquals("mtk_gpufreq_mt6789_mod.ko", Formatters.buildModFilename("mtk_gpufreq_mt6789.ko"))
  }

  private fun buildSyntheticMcupm(smallTop: Int, bigTop: Int, busTop: Int): ByteArray {
    val bytes = ByteArray(McupmCodec.EXPECTED_FILE_SIZE)
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    fun writeTable(cluster: CpuCluster, topFreq: Int, minFreq: Int) {
      val count = cluster.entryCount
      for (i in 0 until count) {
        val effectiveIdx = if (i == count - 1) count - 2 else i
        val freq =
          when {
            effectiveIdx == 0 -> topFreq
            effectiveIdx == count - 2 -> minFreq
            else -> topFreq - effectiveIdx * ((topFreq - minFreq) / (count - 2))
          }
        val volt = if (effectiveIdx == 0) 100000 else (100000 - effectiveIdx * 1250).coerceAtLeast(65000)
        val posdiv =
          when {
            freq >= 1500 -> 0
            freq >= 800 -> 1
            else -> 2
          }
        val off = cluster.entry0Offset + i * 12
        buf.putInt(off, McupmCodec.encodeWord0(freq, volt, posdiv))
        buf.putInt(off + 4, if (cluster.isBus) 0 else 0x11223344)
        buf.putInt(off + 8, 0x55667788)
      }
    }

    writeTable(CpuCluster.LITTLE_CPU, smallTop, 500)
    writeTable(CpuCluster.BIG_CPU, bigTop, 725)
    writeTable(CpuCluster.BUS, busTop, 450)
    return bytes
  }

  private fun buildSyntheticGpuKo(overrideGpuSize: Int = 45 * 24): ByteArray {
    val shstrtab = StringTableBuilder()
    val strtab = StringTableBuilder()

    val secNullName = shstrtab.add("")
    val secDataName = shstrtab.add(".data")
    val secSymtabName = shstrtab.add(".symtab")
    val secStrtabName = shstrtab.add(".strtab")
    val secShstrtabName = shstrtab.add(".shstrtab")

    val dataOffset = 0x17F0
    val gpuSymValue = 0x620
    val gpuSize = 45 * 24
    val dataSize = gpuSymValue + gpuSize + 256

    val symtabOffset = dataOffset + dataSize
    val symbols = mutableListOf<Triple<Int, Int, Int>>()
    symbols.add(Triple(strtab.add(""), 0, 0))
    symbols.add(Triple(strtab.add("g_default_gpu"), gpuSymValue, overrideGpuSize))

    var extraOff = gpuSymValue + gpuSize
    for (name in Elf64GpuParser.RELATED_TABLE_SYMBOLS) {
      symbols.add(Triple(strtab.add(name), extraOff, 32))
      extraOff += 32
    }

    val symtabSize = symbols.size * 24
    val strtabBytes = strtab.toByteArray()
    val strtabOffset = symtabOffset + symtabSize
    val shstrtabBytes = shstrtab.toByteArray()
    val shstrtabOffset = strtabOffset + strtabBytes.size
    val shoff = (shstrtabOffset + shstrtabBytes.size + 7) and 7.inv()
    val shnum = 5
    val totalSize = shoff + shnum * 64

    val out = ByteArray(totalSize)
    val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

    out[0] = 0x7F
    out[1] = 'E'.code.toByte()
    out[2] = 'L'.code.toByte()
    out[3] = 'F'.code.toByte()
    out[4] = 2
    out[5] = 1
    out[6] = 1
    buf.putShort(0x10, 1)
    buf.putShort(0x12, 183)
    buf.putInt(0x14, 1)
    buf.putLong(0x28, shoff.toLong())
    buf.putShort(0x34, 64)
    buf.putShort(0x3A, 64)
    buf.putShort(0x3C, shnum.toShort())
    buf.putShort(0x3E, 4)

    for (i in 0 until 45) {
      val off = 0x1E10 + i * 24
      val freq = 1_100_000 - i * ((1_100_000 - 390_000) / 44)
      val finalFreq = if (i == 44) 390_000 else freq
      val volt = if (i == 0) 85_000 else if (i == 44) 62_500 else 85_000 - i * 500
      val vsram = if (i <= 21) volt else 75_000
      val posdiv = if (i <= 10) 1 else 2
      val vaging = when {
        i <= 19 -> 1875
        i <= 35 -> 1250
        else -> 625
      }
      buf.putInt(off, finalFreq)
      buf.putInt(off + 4, volt)
      buf.putInt(off + 8, vsram)
      buf.putInt(off + 12, posdiv)
      buf.putInt(off + 16, vaging)
      buf.putInt(off + 20, 0)
    }

    symbols.forEachIndexed { idx, (nameOff, value, size) ->
      val off = symtabOffset + idx * 24
      buf.putInt(off, nameOff)
      buf.putShort(off + 6, if (idx == 0) 0 else 1)
      buf.putLong(off + 8, value.toLong())
      buf.putLong(off + 16, size.toLong())
    }

    System.arraycopy(strtabBytes, 0, out, strtabOffset, strtabBytes.size)
    System.arraycopy(shstrtabBytes, 0, out, shstrtabOffset, shstrtabBytes.size)

    fun writeShdr(
      idx: Int,
      name: Int,
      type: Int,
      offset: Long,
      size: Long,
      link: Int = 0,
      entSize: Long = 0,
    ) {
      val off = shoff + idx * 64
      buf.putInt(off, name)
      buf.putInt(off + 0x04, type)
      buf.putLong(off + 0x18, offset)
      buf.putLong(off + 0x20, size)
      buf.putInt(off + 0x28, link)
      buf.putLong(off + 0x38, entSize)
    }

    writeShdr(0, secNullName, 0, 0L, 0L)
    writeShdr(1, secDataName, 1, dataOffset.toLong(), dataSize.toLong())
    writeShdr(2, secSymtabName, 2, symtabOffset.toLong(), symtabSize.toLong(), link = 3, entSize = 24L)
    writeShdr(3, secStrtabName, 3, strtabOffset.toLong(), strtabBytes.size.toLong())
    writeShdr(4, secShstrtabName, 3, shstrtabOffset.toLong(), shstrtabBytes.size.toLong())

    return out
  }

  private class StringTableBuilder {
    private val out = ByteArrayOutputStream().apply { write(0) }

    fun add(s: String): Int {
      if (s.isEmpty()) return 0
      val pos = out.size()
      out.write(s.toByteArray(Charsets.UTF_8))
      out.write(0)
      return pos
    }

    fun toByteArray(): ByteArray = out.toByteArray()
  }
}
