package opp.editor.mt6789.model

enum class TargetFileType(
  val defaultSuggestedName: String,
) {
  MCUPM_IMG("mcupm.img"),
  GPUFREQ_KO("mtk_gpufreq_mt6789.ko"),
}

enum class CpuCluster(
  val title: String,
  val shortTitle: String,
  val entryCount: Int,
  val entry0Offset: Int,
  val stockAnchor: Int,
  val isBus: Boolean,
) {
  LITTLE_CPU(
    title = "Little CPU (Cluster 0)",
    shortTitle = "Little CPU",
    entryCount = 25,
    entry0Offset = 0x17370,
    stockAnchor = 0x186A07D0,
    isBus = false,
  ),
  BIG_CPU(
    title = "Big CPU (Cluster 1)",
    shortTitle = "Big CPU",
    entryCount = 17,
    entry0Offset = 0x1749C,
    stockAnchor = 0x186A0898,
    isBus = false,
  ),
  BUS(
    title = "Bus (Cluster 2)",
    shortTitle = "Bus",
    entryCount = 18,
    entry0Offset = 0x17568,
    stockAnchor = 0x186A0604,
    isBus = true,
  ),
}

data class CpuOppEntry(
  val index: Int,
  val fileOffset: Int,
  val freqMhz: Int,
  val volt: Int,
  val posdiv: Int,
  val pwrA: Int,
  val pwrB: Int,
  val originalWord0: Int,
  val isDup: Boolean,
) {
  val word0: Int
    get() =
      ((posdiv and 0x7) shl 29) or
        ((volt and 0x1FFFF) shl 12) or
        (freqMhz and 0xFFF)

  val isModified: Boolean
    get() = word0 != originalWord0
}

data class CpuOppTable(
  val cluster: CpuCluster,
  val tableOffset: Int = cluster.entry0Offset,
  val entries: List<CpuOppEntry>,
  val anchorMatchedStock: Boolean,
  val origTopFreq: Int = entries.firstOrNull()?.freqMhz ?: 0,
  val groupMirrorOffset: Int? = null,
  val recordMirrorOffset: Int? = null,
) {
  val visibleEntries: List<CpuOppEntry>
    get() =
      if (entries.size > 1 && entries.last().isDup) {
        entries.dropLast(1)
      } else {
        entries
      }

  val visibleModifiedCount: Int
    get() = visibleEntries.count { it.isModified }

  val modifiedCount: Int
    get() = entries.count { it.isModified }
}

enum class CertHashStatus {
  OK,
  MISMATCH,
  NOT_FOUND,
}

data class MirrorIssue(
  val clusterSet: Set<CpuCluster>,
  val message: String,
  val hasCandidates: Boolean,
)

data class GpuOppEntry(
  val index: Int,
  val fileOffset: Long,
  val freqKhz: Long,
  val volt: Long,
  val vsram: Long,
  val posdiv: Long,
  val vaging: Long,
  val power: Long,
  val origFreqKhz: Long,
  val origVolt: Long,
  val origVsram: Long,
  val origPosdiv: Long,
  val origVaging: Long,
  val origPower: Long,
) {
  val effectiveVolt: Long
    get() = volt - vaging

  val effectiveVsram: Long
    get() = maxOf(volt - vaging, 75_000L)

  val isModified: Boolean
    get() =
      freqKhz != origFreqKhz ||
        volt != origVolt ||
        vsram != origVsram ||
        posdiv != origPosdiv ||
        vaging != origVaging ||
        power != origPower
}

data class RelatedSymbolInfo(
  val name: String,
  val found: Boolean,
  val sectionName: String,
  val fileOffset: Long?,
  val sizeBytes: Long,
)

sealed interface OppDocument {
  val fileName: String
  val originalBytes: ByteArray
  val modifiedCount: Int
  val targetType: TargetFileType

  data class CpuMcupmDocument(
    override val fileName: String,
    override val originalBytes: ByteArray,
    val tables: List<CpuOppTable>,
    val stockAnchorsMatched: Boolean,
    val hasGfhMagic: Boolean = false,
    val cert1Offset: Int? = null,
    val hashPos: Int? = null,
    val certHashStatus: CertHashStatus = CertHashStatus.NOT_FOUND,
    val mirrorIssues: List<MirrorIssue> = emptyList(),
  ) : OppDocument {
    override val targetType: TargetFileType = TargetFileType.MCUPM_IMG
    override val modifiedCount: Int
      get() = tables.sumOf { it.modifiedCount }

    val visibleModifiedCount: Int
      get() = tables.sumOf { it.visibleModifiedCount }
  }

  data class GpuFreqDocument(
    override val fileName: String,
    override val originalBytes: ByteArray,
    val entries: List<GpuOppEntry>,
    val tableOffset: Long,
    val tableSize: Long,
    val dataSectionOffset: Long,
    val symbolValue: Long,
    val relatedTables: List<RelatedSymbolInfo>,
  ) : OppDocument {
    override val targetType: TargetFileType = TargetFileType.GPUFREQ_KO
    override val modifiedCount: Int
      get() = entries.count { it.isModified }
  }
}

sealed interface ParseResult {
  data class Success(val document: OppDocument) : ParseResult
  data class Error(val title: String, val detail: String) : ParseResult
}

enum class MainTab(val label: String) {
  HOME("Home"),
  CPU("CPU"),
  GPU("GPU"),
  FLASHER("Flash"),
}

enum class FlashPartition(
  val partitionName: String,
  val displayName: String,
  val supportsBothSlots: Boolean,
  val slotPolicyNote: String,
) {
  MCUPM(
    partitionName = "mcupm",
    displayName = "mcupm",
    supportsBothSlots = true,
    slotPolicyNote = "Active slot or A & B",
  ),
  VENDOR_DLKM(
    partitionName = "vendor_dlkm",
    displayName = "vendor_dlkm",
    supportsBothSlots = false,
    slotPolicyNote = "Active slot only",
  );

  companion object {
    fun validateImageFilename(fileName: String, targetPartition: FlashPartition): String? {
      val lower = fileName.lowercase()
      val isRawVendor =
        (lower == "vendor.img" ||
          lower.startsWith("vendor.") ||
          lower.startsWith("vendor_") ||
          lower.contains("/vendor.img") ||
          lower.contains("vendor_a") ||
          lower.contains("vendor_b") ||
          lower.contains("vendor_boot")) &&
          !lower.contains("vendor_dlkm")
      if (isRawVendor) {
        return "The 'vendor' partition is not supported. Only mcupm and vendor_dlkm are supported."
      }
      if (targetPartition == VENDOR_DLKM && lower.contains("mcupm")) {
        return "File '$fileName' looks like an mcupm image, not vendor_dlkm."
      }
      if (targetPartition == MCUPM && lower.contains("vendor_dlkm")) {
        return "File '$fileName' looks like a vendor_dlkm image, not mcupm."
      }
      return null
    }
  }
}

enum class FlashSlotTarget(val label: String) {
  ACTIVE_ONLY("Active slot"),
  BOTH_SLOTS("Both slots (Slot A & B)"),
}

data class FlashProgress(
  val stage: String,
  val detail: String,
  val fraction: Float? = null,
)

data class BackupFileInfo(
  val fileName: String,
  val fullPath: String,
  val sizeBytes: Long,
  val partitionHint: FlashPartition?,
)
