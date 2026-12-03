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
  val entries: List<CpuOppEntry>,
  val anchorMatchedStock: Boolean,
) {
  val modifiedCount: Int
    get() = entries.count { it.isModified }
}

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
  ) : OppDocument {
    override val targetType: TargetFileType = TargetFileType.MCUPM_IMG
    override val modifiedCount: Int
      get() = tables.sumOf { it.modifiedCount }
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
