package opp.editor.mt6789.binary

import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.model.GpuOppEntry
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.model.RelatedSymbolInfo

object Elf64GpuParser {

  private const val ELF_HEADER_SIZE = 64
  private const val SECTION_HEADER_SIZE = 64
  private const val SYMBOL_ENTRY_SIZE = 24
  private const val GPU_OPP_ENTRY_SIZE = 24

  private const val EI_CLASS_64 = 2
  private const val EI_DATA_LSB = 1
  private const val EM_AARCH64 = 183

  private const val SHT_SYMTAB = 2
  private const val SHT_STRTAB = 3
  private const val SHT_NOBITS = 8

  const val EXPECTED_ENTRY_COUNT = 45
  const val EXPECTED_TABLE_SIZE = 1080L

  private const val TARGET_SYMBOL = "g_default_gpu"

  val RELATED_TABLE_SYMBOLS =
    listOf(
      "g_segment_adj",
      "g_mcl50_adj",
      "g_avs_adj",
      "g_aging_table",
      "g_gpu_limit_table",
      "g_stack_limit_table",
    )

  private data class SectionHeader(
    val index: Int,
    val nameOffset: Int,
    val type: Int,
    val offset: Long,
    val size: Long,
    val link: Int,
    val entSize: Long,
    var name: String = "",
  )

  private data class ElfSymbol(
    val name: String,
    val shndx: Int,
    val value: Long,
    val size: Long,
  )

  fun parse(fileName: String, rawBytes: ByteArray): ParseResult {
    if (rawBytes.size < ELF_HEADER_SIZE) {
      return ParseResult.Error("Unsupported file", "File is smaller than an ELF64 header.")
    }

    if (
      rawBytes[0] != 0x7F.toByte() ||
        rawBytes[1] != 'E'.code.toByte() ||
        rawBytes[2] != 'L'.code.toByte() ||
        rawBytes[3] != 'F'.code.toByte()
    ) {
      return ParseResult.Error("Unsupported file", "Invalid ELF magic bytes.")
    }

    val eiClass = rawBytes[4].toInt() and 0xFF
    val eiData = rawBytes[5].toInt() and 0xFF
    if (eiClass != EI_CLASS_64 || eiData != EI_DATA_LSB) {
      return ParseResult.Error(
        "Unsupported file",
        "Expected 64-bit little-endian ELF (class=$eiClass, data=$eiData).",
      )
    }

    val buffer = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
    val eMachine = buffer.getShort(0x12).toInt() and 0xFFFF
    if (eMachine != EM_AARCH64) {
      return ParseResult.Error(
        "Unsupported file",
        "Expected AArch64 ELF (e_machine=$EM_AARCH64, got $eMachine).",
      )
    }

    val eShoff = buffer.getLong(0x28)
    val eShentsize = buffer.getShort(0x3A).toInt() and 0xFFFF
    var eShnum = buffer.getShort(0x3C).toInt() and 0xFFFF
    val eShstrndx = buffer.getShort(0x3E).toInt() and 0xFFFF

    if (eShoff <= 0L || eShentsize < SECTION_HEADER_SIZE) {
      return ParseResult.Error("Unsupported file", "Missing ELF64 section headers.")
    }

    if (eShnum == 0 && eShoff + SECTION_HEADER_SIZE <= rawBytes.size) {
      eShnum = buffer.getLong(eShoff.toInt() + 0x20).toInt()
    }

    if (eShnum <= 0 || eShoff + eShnum.toLong() * eShentsize.toLong() > rawBytes.size.toLong()) {
      return ParseResult.Error("Unsupported file", "ELF64 section header table out of bounds.")
    }

    val sections = ArrayList<SectionHeader>(eShnum)
    for (i in 0 until eShnum) {
      val off = (eShoff + i.toLong() * eShentsize.toLong()).toInt()
      sections.add(
        SectionHeader(
          index = i,
          nameOffset = buffer.getInt(off),
          type = buffer.getInt(off + 0x04),
          offset = buffer.getLong(off + 0x18),
          size = buffer.getLong(off + 0x20),
          link = buffer.getInt(off + 0x28),
          entSize = buffer.getLong(off + 0x38),
        )
      )
    }

    if (eShstrndx in sections.indices) {
      val shstrtab = sections[eShstrndx]
      for (section in sections) {
        section.name = readCString(rawBytes, shstrtab.offset, shstrtab.size, section.nameOffset)
      }
    }

    val symtab =
      sections.firstOrNull { it.type == SHT_SYMTAB }
        ?: return ParseResult.Error(
          "Unsupported file",
          "No .symtab section found (module may be stripped).",
        )

    val strtab =
      sections.getOrNull(symtab.link)?.takeIf { it.type == SHT_STRTAB }
        ?: sections.firstOrNull { it.name == ".strtab" && it.type == SHT_STRTAB }
        ?: return ParseResult.Error("Unsupported file", "No .strtab section found.")

    val symEntSize = if (symtab.entSize >= SYMBOL_ENTRY_SIZE) symtab.entSize else SYMBOL_ENTRY_SIZE.toLong()
    if (symtab.offset < 0 || symtab.offset + symtab.size > rawBytes.size.toLong()) {
      return ParseResult.Error("Unsupported file", ".symtab bounds exceed file size.")
    }

    val symbolCount = (symtab.size / symEntSize).toInt()
    val symbolsByName = HashMap<String, ElfSymbol>(symbolCount)
    for (i in 0 until symbolCount) {
      val off = (symtab.offset + i.toLong() * symEntSize).toInt()
      if (off + SYMBOL_ENTRY_SIZE > rawBytes.size) break
      val stName = buffer.getInt(off)
      val stShndx = buffer.getShort(off + 0x06).toInt() and 0xFFFF
      val stValue = buffer.getLong(off + 0x08)
      val stSize = buffer.getLong(off + 0x10)
      val name = readCString(rawBytes, strtab.offset, strtab.size, stName)
      if (name.isNotEmpty()) {
        symbolsByName[name] = ElfSymbol(name = name, shndx = stShndx, value = stValue, size = stSize)
      }
    }

    val targetSym =
      symbolsByName[TARGET_SYMBOL]
        ?: return ParseResult.Error("Unsupported file", "Symbol '$TARGET_SYMBOL' not found.")

    val dataSection =
      sections.getOrNull(targetSym.shndx)
        ?.takeIf { targetSym.shndx in 1 until sections.size }
        ?: return ParseResult.Error(
          "Unsupported file",
          "Invalid section index (${targetSym.shndx}) for '$TARGET_SYMBOL'.",
        )

    if (dataSection.type == SHT_NOBITS) {
      return ParseResult.Error(
        "Unsupported file",
        "Symbol '$TARGET_SYMBOL' is in NOBITS section '${dataSection.name}'.",
      )
    }

    val tableSize = targetSym.size
    if (tableSize != EXPECTED_TABLE_SIZE) {
      return ParseResult.Error(
        "Unsupported file",
        "Expected '$TARGET_SYMBOL' size $EXPECTED_TABLE_SIZE bytes (45 entries), got $tableSize.",
      )
    }

    val tableOffset = dataSection.offset + targetSym.value
    if (tableOffset < 0L || tableOffset + tableSize > rawBytes.size.toLong()) {
      return ParseResult.Error(
        "Unsupported file",
        "Invalid '$TARGET_SYMBOL' bounds (offset=$tableOffset, size=$tableSize).",
      )
    }

    val entryCount = EXPECTED_ENTRY_COUNT
    val entries = ArrayList<GpuOppEntry>(entryCount)
    for (i in 0 until entryCount) {
      val entryOffset = tableOffset + i.toLong() * GPU_OPP_ENTRY_SIZE.toLong()
      val base = entryOffset.toInt()
      val freqKhz = buffer.getInt(base).toLong() and 0xFFFFFFFFL
      val volt = buffer.getInt(base + 4).toLong() and 0xFFFFFFFFL
      val vsram = buffer.getInt(base + 8).toLong() and 0xFFFFFFFFL
      val posdiv = buffer.getInt(base + 12).toLong() and 0xFFFFFFFFL
      val vaging = buffer.getInt(base + 16).toLong() and 0xFFFFFFFFL
      val power = buffer.getInt(base + 20).toLong() and 0xFFFFFFFFL
      entries.add(
        GpuOppEntry(
          index = i,
          fileOffset = entryOffset,
          freqKhz = freqKhz,
          volt = volt,
          vsram = vsram,
          posdiv = posdiv,
          vaging = vaging,
          power = power,
          origFreqKhz = freqKhz,
          origVolt = volt,
          origVsram = vsram,
          origPosdiv = posdiv,
          origVaging = vaging,
          origPower = power,
        )
      )
    }

    val related =
      RELATED_TABLE_SYMBOLS.map { symName ->
        val sym = symbolsByName[symName]
        if (sym == null) {
          RelatedSymbolInfo(
            name = symName,
            found = false,
            sectionName = "-",
            fileOffset = null,
            sizeBytes = 0L,
          )
        } else {
          val sec = sections.getOrNull(sym.shndx)
          val fileOff =
            if (sec != null && sec.type != SHT_NOBITS) {
              sec.offset + sym.value
            } else {
              null
            }
          RelatedSymbolInfo(
            name = symName,
            found = true,
            sectionName = sec?.name?.ifBlank { "sec#${sym.shndx}" } ?: "sec#${sym.shndx}",
            fileOffset = fileOff,
            sizeBytes = sym.size,
          )
        }
      }

    return ParseResult.Success(
      OppDocument.GpuFreqDocument(
        fileName = fileName,
        originalBytes = rawBytes.copyOf(),
        entries = entries,
        tableOffset = tableOffset,
        tableSize = tableSize,
        dataSectionOffset = dataSection.offset,
        symbolValue = targetSym.value,
        relatedTables = related,
      )
    )
  }

  private fun readCString(
    bytes: ByteArray,
    tableOffset: Long,
    tableSize: Long,
    strOffset: Int,
  ): String {
    if (strOffset < 0 || tableOffset < 0) return ""
    val start = tableOffset + strOffset.toLong()
    val endLimit = minOf(bytes.size.toLong(), tableOffset + tableSize)
    if (start >= endLimit) return ""
    var cursor = start.toInt()
    val limit = endLimit.toInt()
    while (cursor < limit && bytes[cursor] != 0.toByte()) {
      cursor++
    }
    return String(bytes, start.toInt(), cursor - start.toInt(), Charsets.UTF_8)
  }

  fun exportBytes(document: OppDocument.GpuFreqDocument): ByteArray {
    val out = document.originalBytes.copyOf()
    val buffer = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    for (entry in document.entries) {
      val base = entry.fileOffset.toInt()
      if (entry.freqKhz != entry.origFreqKhz) {
        buffer.putInt(base, entry.freqKhz.toInt())
      }
      if (entry.volt != entry.origVolt) {
        buffer.putInt(base + 4, entry.volt.toInt())
      }
      if (entry.vsram != entry.origVsram) {
        buffer.putInt(base + 8, entry.vsram.toInt())
      }
      if (entry.posdiv != entry.origPosdiv) {
        buffer.putInt(base + 12, entry.posdiv.toInt())
      }
      if (entry.vaging != entry.origVaging) {
        buffer.putInt(base + 16, entry.vaging.toInt())
      }
      if (entry.power != entry.origPower) {
        buffer.putInt(base + 20, entry.power.toInt())
      }
    }
    return out
  }
}
