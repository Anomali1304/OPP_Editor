package opp.editor.mt6789

import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.data.DeviceSlotInfo
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.viewmodel.OppEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OppEditorViewModelTest {

  @Test
  fun `initial tab is Home and inline edits coalesce undo per row`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    assertEquals(MainTab.HOME, vm.uiState.value.selectedTab)

    vm.loadParsedDocument(parsed)
    assertEquals(MainTab.CPU, vm.uiState.value.selectedTab)

    // Consecutive inline edits on the same row create a single undo snapshot
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = 480, volt = 64000, posdiv = 2))
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = 475, volt = 63750, posdiv = 2))
    assertEquals(1, vm.uiState.value.undoStackSize)

    // Editing a different row pushes a new undo snapshot
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 22, freqMhz = 520, volt = 66000, posdiv = 2))
    assertEquals(2, vm.uiState.value.undoStackSize)

    // Undo restores the pre-edit state of row 22 while keeping row 23's coalesced edit
    vm.undo()
    assertEquals(1, vm.uiState.value.undoStackSize)
    val midDoc = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    assertEquals(475, midDoc.tables.first().entries[23].freqMhz)
    assertEquals(1, midDoc.tables.first().entries.dropLast(1).count { it.isModified })

    // Second undo restores back to completely original row 23
    vm.undo()
    assertEquals(0, vm.uiState.value.undoStackSize)
    val origDoc = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    assertEquals(0, origDoc.modifiedCount)
  }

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

  @Test
  fun `flasher enforces mcupm dual-slot vs vendor_dlkm active-slot-only and rejects vendor`() {
    val vm = OppEditorViewModel()
    vm.setFlashPartition(FlashPartition.MCUPM)
    vm.setFlashSlotTarget(FlashSlotTarget.BOTH_SLOTS)
    assertEquals(FlashSlotTarget.BOTH_SLOTS, vm.uiState.value.flashSlotTarget)

    // Switching to vendor_dlkm forces ACTIVE_ONLY and disallows BOTH_SLOTS
    vm.setFlashPartition(FlashPartition.VENDOR_DLKM)
    assertEquals(FlashSlotTarget.ACTIVE_ONLY, vm.uiState.value.flashSlotTarget)
    vm.setFlashSlotTarget(FlashSlotTarget.BOTH_SLOTS)
    assertEquals(FlashSlotTarget.ACTIVE_ONLY, vm.uiState.value.flashSlotTarget)

    // Requesting flash with/without backup records the chosen mode cleanly
    vm.loadParsedDocument(
      (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document,
    )
    vm.setFlashPartition(FlashPartition.MCUPM)
    vm.requestFlashConfirm(withBackup = false)
    assertFalse(vm.uiState.value.pendingFlashWithBackup)
    assertTrue(vm.uiState.value.showFlashConfirmDialog)
    vm.dismissFlashConfirmDialog()
    vm.requestFlashConfirm(withBackup = true)
    assertTrue(vm.uiState.value.pendingFlashWithBackup)
    assertTrue(vm.uiState.value.showFlashConfirmDialog)
    vm.dismissFlashConfirmDialog()

    // Switching to vendor_dlkm without an image triggers English error dialog
    vm.setFlashPartition(FlashPartition.VENDOR_DLKM)
    vm.requestFlashConfirm(withBackup = false)
    assertEquals("No image selected", vm.uiState.value.errorDialog?.title)
    vm.dismissErrorDialog()

    // Vendor image is rejected while mcupm and vendor_dlkm images are accepted
    assertNotNull(FlashPartition.validateImageFilename("vendor.img", FlashPartition.VENDOR_DLKM))
    assertNotNull(FlashPartition.validateImageFilename("vendor_a.img", FlashPartition.MCUPM))
    assertNull(FlashPartition.validateImageFilename("vendor_dlkm.img", FlashPartition.VENDOR_DLKM))
    assertNull(FlashPartition.validateImageFilename("mcupm.img", FlashPartition.MCUPM))

    val deviceInfo =
      DeviceSlotInfo(
        isRootAvailable = true,
        isAbDevice = true,
        activeSlotSuffix = "_a",
        mcupmActivePath = "/dev/block/by-name/mcupm_a",
        mcupmSlotAPath = "/dev/block/by-name/mcupm_a",
        mcupmSlotBPath = "/dev/block/by-name/mcupm_b",
        vendorDlkmActivePath = "/dev/block/mapper/vendor_dlkm_a",
      )

    val mcupmBoth =
      RootFlasher.resolveTargetBlockSpecs(
        FlashPartition.MCUPM,
        FlashSlotTarget.BOTH_SLOTS,
        deviceInfo,
      ).getOrThrow()
    assertEquals(listOf("mcupm_a", "mcupm_b"), mcupmBoth.map { it.partitionNodeName })

    val mcupmActive =
      RootFlasher.resolveTargetBlockSpecs(
        FlashPartition.MCUPM,
        FlashSlotTarget.ACTIVE_ONLY,
        deviceInfo,
      ).getOrThrow()
    assertEquals(listOf("mcupm_a"), mcupmActive.map { it.partitionNodeName })

    val vdlkmActive =
      RootFlasher.resolveTargetBlockSpecs(
        FlashPartition.VENDOR_DLKM,
        FlashSlotTarget.ACTIVE_ONLY,
        deviceInfo,
      ).getOrThrow()
    assertEquals(listOf("vendor_dlkm_a"), vdlkmActive.map { it.partitionNodeName })

    val vdlkmBoth =
      RootFlasher.resolveTargetBlockSpecs(
        FlashPartition.VENDOR_DLKM,
        FlashSlotTarget.BOTH_SLOTS,
        deviceInfo,
      )
    assertTrue(vdlkmBoth.isFailure)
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
