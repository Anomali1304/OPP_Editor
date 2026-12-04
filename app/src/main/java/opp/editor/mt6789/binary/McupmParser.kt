package opp.editor.mt6789.binary

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import opp.editor.mt6789.model.CertHashStatus
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.CpuOppEntry
import opp.editor.mt6789.model.CpuOppTable
import opp.editor.mt6789.model.MirrorIssue
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult

object McupmCodec {
  const val EXPECTED_FILE_SIZE = 126_976
  const val ENTRY_STRIDE_BYTES = 12
  const val MAX_FREQ_MHZ = 0xFFF // 4095
  const val MAX_VOLT_10UV = 0x1FFFF // 131071
  const val MIN_VALID_FREQ_MHZ = 100
  const val MIN_VALID_VOLT_10UV = 30_000
  const val MAX_POSDIV = 2
  const val GFH_MAGIC = 0x58881688L
  const val CERT1_START_OFFSET = 0x200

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

  private const val MIN_RUN_ENTRIES = 12
  private const val MIN_RUN_TABLES = 2
  private const val MIN_RUN_SCORE = 150
  private const val GROUP_COPY_MARKER = 0x30000L
  private const val RECORD_COPY_MARKER = 200_000L
  private const val SHA256_LEN = 32

  private val CERT_PREFIX_BYTES = "cert1".toByteArray(Charsets.US_ASCII)
  private val CERT_OID_PATTERN =
    byteArrayOf(
      0x06,
      0x07,
      0x60,
      0x86.toByte(),
      0x76,
      0x93.toByte(),
      0x16,
      0x02,
      0x01,
      0x03,
      0x21,
      0x00,
    )

  private data class RawScannedEntry(
    val offset: Int,
    val word0: Int,
    val pwrA: Int,
    val pwrB: Int,
    val freqMhz: Int,
    val volt: Int,
    val posdiv: Int,
  )

  private data class ScannedTable(
    val entries: List<RawScannedEntry>,
    val distinctFreqCount: Int,
  ) {
    val startOffset: Int get() = entries.first().offset
  }

  private data class ScanCandidate(
    val tables: List<ScannedTable>,
    val score: Int,
    val rawTableCount: Int,
    val totalEntries: Int,
  )

  fun parse(fileName: String, rawBytes: ByteArray): ParseResult {
    if (rawBytes.size < 0x100) {
      return ParseResult.Error(
        title = "Unsupported file",
        detail = "File is too small (${rawBytes.size} bytes) to be a valid mcupm image.",
      )
    }

    val buffer = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
    val hasGfhMagic = buffer.u32(0) == McupmCodec.GFH_MAGIC

    val scan =
      scanOppTables(rawBytes, buffer)
        ?: return ParseResult.Error(
          title = "Unsupported file",
          detail =
            "Could not locate valid tinysys-mcupm OPP tables " +
              "(requires >= $MIN_RUN_ENTRIES entries, >= $MIN_RUN_TABLES tables, score >= $MIN_RUN_SCORE).",
        )

    val clusterOrder = CpuCluster.entries
    val initialTables =
      scan.tables.take(clusterOrder.size).mapIndexed { tableIdx, scanned ->
        val cluster = clusterOrder[tableIdx]
        val rawEntries = scanned.entries
        val lastIsDup =
          rawEntries.size >= 2 && rawEntries.last().word0 == rawEntries[rawEntries.lastIndex - 1].word0
        val entries =
          rawEntries.mapIndexed { idx, raw ->
            CpuOppEntry(
              index = idx,
              fileOffset = raw.offset,
              freqMhz = raw.freqMhz,
              volt = raw.volt,
              posdiv = raw.posdiv,
              pwrA = raw.pwrA,
              pwrB = raw.pwrB,
              originalWord0 = raw.word0,
              isDup = lastIsDup && idx == rawEntries.lastIndex,
            )
          }
        val anchorMatchedStock =
          entries.firstOrNull()?.originalWord0 == cluster.stockAnchor &&
            scanned.startOffset == cluster.entry0Offset
        CpuOppTable(
          cluster = cluster,
          tableOffset = scanned.startOffset,
          entries = entries,
          anchorMatchedStock = anchorMatchedStock,
          origTopFreq = entries.firstOrNull()?.freqMhz ?: 0,
        )
      }

    val (tablesWithMirrors, mirrorIssues) = resolveTopFrequencyMirrors(rawBytes, buffer, initialTables)
    val certInfo = inspectCert1Hash(rawBytes, buffer)

    val allStockAnchorsMatch =
      tablesWithMirrors.size == CpuCluster.entries.size &&
        tablesWithMirrors.all { it.anchorMatchedStock }

    return ParseResult.Success(
      OppDocument.CpuMcupmDocument(
        fileName = fileName,
        originalBytes = rawBytes.copyOf(),
        tables = tablesWithMirrors,
        stockAnchorsMatched = allStockAnchorsMatch,
        hasGfhMagic = hasGfhMagic,
        cert1Offset = certInfo.cert1Offset,
        hashPos = certInfo.hashPos,
        certHashStatus = certInfo.status,
        mirrorIssues = mirrorIssues,
      )
    )
  }

  private fun scanOppTables(rawBytes: ByteArray, buffer: ByteBuffer): ScanCandidate? {
    val limit = rawBytes.size - McupmCodec.ENTRY_STRIDE_BYTES
    if (limit < 0) return null

    var best: ScanCandidate? = null
    var off = 0
    while (off <= limit) {
      val firstWord0 = buffer.getInt(off)
      if (isValidWord0(firstWord0)) {
        var count = 1
        var cursor = off + McupmCodec.ENTRY_STRIDE_BYTES
        while (cursor <= limit && isValidWord0(buffer.getInt(cursor))) {
          count++
          cursor += McupmCodec.ENTRY_STRIDE_BYTES
        }

        if (count >= MIN_RUN_ENTRIES) {
          val built = buildCandidate(buffer, off, count)
          if (built != null) {
            if (isBetterCandidate(built, best)) {
              best = built
            }
          }
        }
      }
      off += 4
    }
    return best
  }

  private fun buildCandidate(
    buffer: ByteBuffer,
    startOffset: Int,
    entryCount: Int,
  ): ScanCandidate? {
    val tables = ArrayList<ScannedTable>(4)
    var currentEntries = ArrayList<RawScannedEntry>(32)
    val distinctFreqs = HashSet<Int>(32)
    var prevFreq: Int? = null

    for (i in 0 until entryCount) {
      val off = startOffset + i * McupmCodec.ENTRY_STRIDE_BYTES
      val word0 = buffer.getInt(off)
      val decoded = McupmCodec.decodeWord0(word0)
      if (prevFreq != null && decoded.freqMhz > prevFreq) {
        tables.add(
          ScannedTable(
            entries = currentEntries,
            distinctFreqCount = distinctFreqs.size,
          )
        )
        currentEntries = ArrayList(32)
        distinctFreqs.clear()
      }
      currentEntries.add(
        RawScannedEntry(
          offset = off,
          word0 = word0,
          pwrA = buffer.getInt(off + 4),
          pwrB = buffer.getInt(off + 8),
          freqMhz = decoded.freqMhz,
          volt = decoded.volt,
          posdiv = decoded.posdiv,
        )
      )
      distinctFreqs.add(decoded.freqMhz)
      prevFreq = decoded.freqMhz
    }
    if (currentEntries.isNotEmpty()) {
      tables.add(
        ScannedTable(
          entries = currentEntries,
          distinctFreqCount = distinctFreqs.size,
        )
      )
    }

    if (tables.size < MIN_RUN_TABLES) return null

    // Trim leading/trailing 1..3-entry accidental noise tables if more than 3 tables matched.
    val normalized = tables.toMutableList()
    while (normalized.size > CpuCluster.entries.size && normalized.first().distinctFreqCount < 4) {
      normalized.removeAt(0)
    }
    while (normalized.size > CpuCluster.entries.size && normalized.last().distinctFreqCount < 4) {
      normalized.removeAt(normalized.lastIndex)
    }

    val totalEntries = normalized.sumOf { it.entries.size }
    if (totalEntries < MIN_RUN_ENTRIES || normalized.size < MIN_RUN_TABLES) return null

    val score = normalized.sumOf { it.distinctFreqCount * it.distinctFreqCount }
    if (score < MIN_RUN_SCORE) return null

    return ScanCandidate(
      tables = normalized,
      score = score,
      rawTableCount = tables.size,
      totalEntries = totalEntries,
    )
  }

  private fun isBetterCandidate(candidate: ScanCandidate, currentBest: ScanCandidate?): Boolean {
    if (currentBest == null) return true
    if (candidate.score != currentBest.score) {
      return candidate.score > currentBest.score
    }
    val candClean = candidate.rawTableCount == candidate.tables.size
    val bestClean = currentBest.rawTableCount == currentBest.tables.size
    if (candClean != bestClean) return candClean
    if (candidate.tables.size != currentBest.tables.size) {
      return candidate.tables.size == CpuCluster.entries.size
    }
    return candidate.totalEntries > currentBest.totalEntries
  }

  private fun isValidWord0(word0: Int): Boolean {
    val freq = word0 and 0xFFF
    val volt = (word0 ushr 12) and 0x1FFFF
    return freq in McupmCodec.MIN_VALID_FREQ_MHZ..McupmCodec.MAX_FREQ_MHZ &&
      volt in McupmCodec.MIN_VALID_VOLT_10UV..McupmCodec.MAX_VOLT_10UV
  }

  private fun resolveTopFrequencyMirrors(
    rawBytes: ByteArray,
    buffer: ByteBuffer,
    tables: List<CpuOppTable>,
  ): Pair<List<CpuOppTable>, List<MirrorIssue>> {
    if (tables.isEmpty()) return tables to emptyList()

    val firstTableOffset = tables.minOf { it.tableOffset }
    val tableRanges =
      tables.map { table ->
        table.tableOffset until (table.tableOffset + table.entries.size * McupmCodec.ENTRY_STRIDE_BYTES)
      }

    fun isInsideTable(offset: Int): Boolean = tableRanges.any { range -> offset in range }

    val groupAssignments = HashMap<CpuCluster, Int>()
    val recordAssignments = HashMap<CpuCluster, Int>()
    val issues = ArrayList<MirrorIssue>()

    // Group copies: one per table, located before the tables
    val tablesByTopFreq = tables.groupBy { it.origTopFreq }
    for ((topFreq, matchingTables) in tablesByTopFreq) {
      val candidates = ArrayList<Int>(matchingTables.size)
      var o = 0
      val scanEnd = minOf(firstTableOffset, rawBytes.size - 20)
      while (o <= scanEnd) {
        val w = buffer.u32(o)
        val low16 = (w and 0xFFFFL).toInt()
        val high16 = (w ushr 16).toInt()
        if (low16 == topFreq && high16 >= 100) {
          val w4 = buffer.u32(o + 4)
          val w8 = buffer.u32(o + 8)
          val w16 = buffer.u32(o + 16)
          if (w4 in 100L..4000L && w8 == 0L && w16 == GROUP_COPY_MARKER) {
            candidates.add(o)
          }
        }
        o += 4
      }
      if (candidates.size == matchingTables.size) {
        matchingTables.forEachIndexed { idx, table ->
          groupAssignments[table.cluster] = candidates[idx]
        }
      } else {
        issues.add(
          MirrorIssue(
            clusterSet = matchingTables.map { it.cluster }.toSet(),
            message =
              "Group top-frequency mirror mismatch for $topFreq MHz " +
                "(found ${candidates.size}, expected ${matchingTables.size}); skipped group mirror update.",
            hasCandidates = candidates.isNotEmpty(),
          )
        )
      }
    }

    // Record copies: present for small and big CPU tables only
    val cpuOnlyTablesByTopFreq = tables.filter { !it.cluster.isBus }.groupBy { it.origTopFreq }
    for ((topFreq, matchingTables) in cpuOnlyTablesByTopFreq) {
      val candidates = ArrayList<Int>(matchingTables.size)
      var o = 0
      val scanEnd = rawBytes.size - 16
      while (o <= scanEnd) {
        if (!isInsideTable(o)) {
          val w0 = buffer.u32(o)
          if (w0 == topFreq.toLong()) {
            val w4 = buffer.u32(o + 4)
            val w8 = buffer.u32(o + 8)
            val w12 = buffer.u32(o + 12)
            val sumMod32 = (w4 + w8) and 0xFFFF_FFFFL
            if (w8 != 0L && sumMod32 == 0L && w12 == RECORD_COPY_MARKER) {
              candidates.add(o)
            }
          }
        }
        o += 4
      }
      if (candidates.size == matchingTables.size) {
        matchingTables.forEachIndexed { idx, table ->
          recordAssignments[table.cluster] = candidates[idx]
        }
      } else {
        issues.add(
          MirrorIssue(
            clusterSet = matchingTables.map { it.cluster }.toSet(),
            message =
              "Record top-frequency mirror mismatch for $topFreq MHz " +
                "(found ${candidates.size}, expected ${matchingTables.size}); skipped record mirror update.",
            hasCandidates = candidates.isNotEmpty(),
          )
        )
      }
    }

    val updatedTables =
      tables.map { table ->
        table.copy(
          groupMirrorOffset = groupAssignments[table.cluster],
          recordMirrorOffset = recordAssignments[table.cluster],
        )
      }
    return updatedTables to issues
  }

  private data class CertInspection(
    val cert1Offset: Int?,
    val hashPos: Int?,
    val status: CertHashStatus,
  )

  private fun inspectCert1Hash(rawBytes: ByteArray, buffer: ByteBuffer): CertInspection {
    var cert1: Int? = null
    var o = McupmCodec.CERT1_START_OFFSET
    while (o + 16 <= rawBytes.size) {
      if (buffer.u32(o) == McupmCodec.GFH_MAGIC && matchesBytesAt(rawBytes, o + 8, CERT_PREFIX_BYTES)) {
        cert1 = o
        break
      }
      o += 16
    }
    if (cert1 == null) {
      return CertInspection(cert1Offset = null, hashPos = null, status = CertHashStatus.NOT_FOUND)
    }

    val oidIndex = findPattern(rawBytes, CERT_OID_PATTERN, cert1)
    if (oidIndex < 0) {
      return CertInspection(cert1Offset = cert1, hashPos = null, status = CertHashStatus.NOT_FOUND)
    }

    val hashPos = oidIndex + CERT_OID_PATTERN.size
    if (hashPos + SHA256_LEN > rawBytes.size || cert1 <= McupmCodec.CERT1_START_OFFSET) {
      return CertInspection(cert1Offset = cert1, hashPos = null, status = CertHashStatus.NOT_FOUND)
    }

    val computed = computeSha256(rawBytes, McupmCodec.CERT1_START_OFFSET, cert1)
    val storedMatches =
      (0 until SHA256_LEN).all { idx -> rawBytes[hashPos + idx] == computed[idx] }
    return CertInspection(
      cert1Offset = cert1,
      hashPos = hashPos,
      status = if (storedMatches) CertHashStatus.OK else CertHashStatus.MISMATCH,
    )
  }

  fun collectMirrorWarnings(document: OppDocument.CpuMcupmDocument): List<String> {
    if (document.mirrorIssues.isEmpty()) return emptyList()
    val topFreqChangedClusters =
      document.tables
        .filter { table ->
          val currentTop = table.entries.firstOrNull()?.freqMhz ?: table.origTopFreq
          currentTop != table.origTopFreq
        }
        .map { it.cluster }
        .toSet()

    return document.mirrorIssues
      .filter { issue ->
        issue.hasCandidates || issue.clusterSet.any { it in topFreqChangedClusters }
      }
      .map { it.message }
  }

  fun exportBytes(document: OppDocument.CpuMcupmDocument): ByteArray {
    val out = document.originalBytes.copyOf()
    val buffer = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
    val allowedChangedOffsets = HashSet<Int>()

    for (table in document.tables) {
      for (entry in table.entries) {
        if (entry.isModified) {
          buffer.putInt(entry.fileOffset, entry.word0)
          for (b in entry.fileOffset until entry.fileOffset + 4) {
            allowedChangedOffsets.add(b)
          }
        }
      }

      val newTopFreq = table.entries.firstOrNull()?.freqMhz
      if (newTopFreq != null && newTopFreq != table.origTopFreq) {
        table.groupMirrorOffset?.let { off ->
          val origWord = buffer.getInt(off)
          val patchedWord = (origWord and -0x10000) or (newTopFreq and 0xFFFF)
          buffer.putInt(off, patchedWord)
          for (b in off until off + 4) {
            allowedChangedOffsets.add(b)
          }
        }
        table.recordMirrorOffset?.let { off ->
          buffer.putInt(off, newTopFreq)
          for (b in off until off + 4) {
            allowedChangedOffsets.add(b)
          }
        }
      }
    }

    val cert1 = document.cert1Offset
    val hashPos = document.hashPos
    if (cert1 != null && hashPos != null && cert1 > McupmCodec.CERT1_START_OFFSET && hashPos + SHA256_LEN <= out.size) {
      val digest = computeSha256(out, McupmCodec.CERT1_START_OFFSET, cert1)
      System.arraycopy(digest, 0, out, hashPos, SHA256_LEN)
      for (b in hashPos until hashPos + SHA256_LEN) {
        allowedChangedOffsets.add(b)
      }
    }

    verifyExport(document, out, allowedChangedOffsets)
    return out
  }

  private fun verifyExport(
    originalDoc: OppDocument.CpuMcupmDocument,
    outBytes: ByteArray,
    allowedChangedOffsets: Set<Int>,
  ) {
    check(outBytes.size == originalDoc.originalBytes.size) {
      "Export verification failed: file size changed (${outBytes.size} != ${originalDoc.originalBytes.size})."
    }
    for (i in outBytes.indices) {
      if (outBytes[i] != originalDoc.originalBytes[i] && i !in allowedChangedOffsets) {
        error("Export verification failed: unexpected byte change at offset 0x${i.toString(16).uppercase()}.")
      }
    }
    val reparsed = parse(originalDoc.fileName, outBytes)
    if (reparsed !is ParseResult.Success || reparsed.document !is OppDocument.CpuMcupmDocument) {
      val detail = (reparsed as? ParseResult.Error)?.detail ?: "re-parse returned non-CPU document"
      error("Export verification failed: output image failed re-parse ($detail).")
    }
    val reDoc = reparsed.document
    check(reDoc.tables.size == originalDoc.tables.size) {
      "Export verification failed: table count changed (${reDoc.tables.size} != ${originalDoc.tables.size})."
    }
    for (tIdx in originalDoc.tables.indices) {
      val origTable = originalDoc.tables[tIdx]
      val reTable = reDoc.tables[tIdx]
      check(reTable.tableOffset == origTable.tableOffset && reTable.entries.size == origTable.entries.size) {
        "Export verification failed: ${origTable.cluster.shortTitle} layout shifted after patch."
      }
      for (i in origTable.entries.indices) {
        val oEntry = origTable.entries[i]
        val rEntry = reTable.entries[i]
        check(
          rEntry.word0 == oEntry.word0 &&
            rEntry.pwrA == oEntry.pwrA &&
            rEntry.pwrB == oEntry.pwrB,
        ) {
          "Export verification failed: ${origTable.cluster.shortTitle} #$i mismatch after re-parse."
        }
      }
    }
    if (originalDoc.cert1Offset != null && originalDoc.hashPos != null) {
      check(reDoc.certHashStatus == CertHashStatus.OK) {
        "Export verification failed: recomputed cert1 SHA-256 hash verification failed."
      }
    }
  }

  private fun computeSha256(bytes: ByteArray, start: Int, endExclusive: Int): ByteArray {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(bytes, start, endExclusive - start)
    return md.digest()
  }

  private fun findPattern(bytes: ByteArray, pattern: ByteArray, startIndex: Int): Int {
    if (pattern.isEmpty() || startIndex < 0) return -1
    val maxStart = bytes.size - pattern.size
    var i = startIndex
    while (i <= maxStart) {
      if (matchesBytesAt(bytes, i, pattern)) return i
      i++
    }
    return -1
  }

  private fun matchesBytesAt(bytes: ByteArray, offset: Int, target: ByteArray): Boolean {
    if (offset < 0 || offset + target.size > bytes.size) return false
    for (i in target.indices) {
      if (bytes[offset + i] != target[i]) return false
    }
    return true
  }

  private fun ByteBuffer.u32(offset: Int): Long = getInt(offset).toLong() and 0xFFFF_FFFFL
}
