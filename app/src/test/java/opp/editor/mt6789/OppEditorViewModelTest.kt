package opp.editor.mt6789

import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.viewmodel.OppEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OppEditorViewModelTest {

  @Test
  fun `viewModel mirrors dup row, supports undo, and resets to original`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)

    val err = vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = 475, volt = 63750, posdiv = 2)
    assertNull(err)

    val afterEdit = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    val smallAfter = afterEdit.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    assertEquals(475, smallAfter.entries[23].freqMhz)
    assertEquals(475, smallAfter.entries[24].freqMhz)
    assertEquals(63750, smallAfter.entries[24].volt)
    assertEquals(smallAfter.entries[23].word0, smallAfter.entries[24].word0)
    assertEquals(2, afterEdit.modifiedCount)
    assertEquals(1, vm.uiState.value.undoStackSize)

    val invalidErr = vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 1, freqMhz = 2100, volt = 98000, posdiv = 0)
    assertNotNull(invalidErr)

    vm.undo()
    val afterUndo = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    assertEquals(0, afterUndo.modifiedCount)
    assertEquals(0, vm.uiState.value.undoStackSize)

    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 0, freqMhz = 2150, volt = 102500, posdiv = 0))
    assertEquals(1, vm.uiState.value.document?.modifiedCount)
    vm.confirmResetToOriginal()
    val afterReset = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    assertEquals(0, afterReset.modifiedCount)
    assertEquals(2000, afterReset.tables.first().entries[0].freqMhz)
  }

  @Test
  fun `cpu codec encodes and decodes all cluster anchors`() {
    val smallAnchor = McupmCodec.decodeWord0(CpuCluster.LITTLE_CPU.stockAnchor)
    assertEquals(2000, smallAnchor.freqMhz)
    assertEquals(100000, smallAnchor.volt)
    assertEquals(0, smallAnchor.posdiv)

    val bigAnchor = McupmCodec.decodeWord0(CpuCluster.BIG_CPU.stockAnchor)
    assertEquals(2200, bigAnchor.freqMhz)
    assertEquals(100000, bigAnchor.volt)
    assertEquals(0, bigAnchor.posdiv)

    val busAnchor = McupmCodec.decodeWord0(CpuCluster.BUS.stockAnchor)
    assertEquals(1540, busAnchor.freqMhz)
    assertEquals(100000, busAnchor.volt)
    assertEquals(0, busAnchor.posdiv)
  }

  private fun buildStockMcupm(): ByteArray {
    val bytes = ByteArray(McupmCodec.EXPECTED_FILE_SIZE)
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    for (cluster in CpuCluster.entries) {
      val top = when (cluster) {
        CpuCluster.LITTLE_CPU -> 2000
        CpuCluster.BIG_CPU -> 2200
        CpuCluster.BUS -> 1540
      }
      val min = when (cluster) {
        CpuCluster.LITTLE_CPU -> 500
        CpuCluster.BIG_CPU -> 725
        CpuCluster.BUS -> 450
      }
      for (i in 0 until cluster.entryCount) {
        val eff = if (i == cluster.entryCount - 1) cluster.entryCount - 2 else i
        val freq = if (eff == cluster.entryCount - 2) min else top - eff * ((top - min) / (cluster.entryCount - 2))
        val volt = (100000 - eff * 1250).coerceAtLeast(65000)
        val posdiv = if (freq >= 1500) 0 else if (freq >= 800) 1 else 2
        val off = cluster.entry0Offset + i * 12
        buf.putInt(off, McupmCodec.encodeWord0(freq, volt, posdiv))
        buf.putInt(off + 4, if (cluster.isBus) 0 else 1234)
        buf.putInt(off + 8, 5678)
      }
    }
    return bytes
  }
}
