package opp.editor.mt6789

import java.nio.ByteBuffer
import java.nio.ByteOrder
import opp.editor.mt6789.binary.Elf64GpuParser
import opp.editor.mt6789.binary.McupmCodec
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.data.DeviceSlotInfo
import opp.editor.mt6789.data.RebootTarget
import opp.editor.mt6789.data.RootFlasher
import opp.editor.mt6789.model.BackupFileInfo
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.util.Formatters
import opp.editor.mt6789.viewmodel.OppEditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OppEditorViewModelTest {

  @Test
  fun `initial tab is Home, visibleEntries hides dup row, and sync update works with undo`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    assertEquals(MainTab.HOME, vm.uiState.value.selectedTab)

    vm.loadParsedDocument(parsed)
    assertEquals(MainTab.CPU, vm.uiState.value.selectedTab)

    val loadedDoc = vm.uiState.value.cpuDocument!!
    val littleTable = loadedDoc.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    assertEquals(25, littleTable.entries.size)
    assertEquals(24, littleTable.visibleEntries.size)
    assertFalse(littleTable.visibleEntries.any { it.isDup })

    val origTopFreq = littleTable.entries[0].freqMhz
    val origTopVolt = littleTable.entries[0].volt
    val err = vm.updateCpuEntry(
      cluster = CpuCluster.LITTLE_CPU,
      index = 0,
      freqMhz = origTopFreq,
      volt = origTopVolt - 2500,
      posdiv = littleTable.entries[0].posdiv,
      sync = true,
    )
    assertNull(err)
    assertEquals(1, vm.uiState.value.undoStackSize)

    val afterSync = vm.uiState.value.cpuDocument!!
    val updatedLittle = afterSync.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    assertEquals(origTopVolt - 2500, updatedLittle.entries[0].volt)
    assertEquals(updatedLittle.entries[23].word0, updatedLittle.entries[24].word0)

    vm.undo()
    assertEquals(0, vm.uiState.value.undoStackSize)
    assertEquals(0, vm.uiState.value.cpuDocument!!.modifiedCount)
  }

  @Test
  fun `viewModel mirrors dup row, supports undo, and resets to original`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)

    // Bottom OPP (index 23) cannot go below stock (500 MHz / 712.5 mV in buildStockMcupm)
    assertNotNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = 475, volt = 71_250, posdiv = 2))
    assertNotNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = 500, volt = 70_000, posdiv = 2))

    // Raising bottom OPP (index 23) up to <= row 22 mirrors dup row 24 and stays undoable
    val row22Freq = parsed.tables.first { it.cluster == CpuCluster.LITTLE_CPU }.entries[22].freqMhz
    val bumpedFreq = minOf(row22Freq, 525)
    val err = vm.updateCpuEntry(CpuCluster.LITTLE_CPU, index = 23, freqMhz = bumpedFreq, volt = 72_500, posdiv = 2)
    assertNull(err)

    val afterEdit = vm.uiState.value.document as OppDocument.CpuMcupmDocument
    val smallAfter = afterEdit.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    assertEquals(bumpedFreq, smallAfter.entries[23].freqMhz)
    assertEquals(bumpedFreq, smallAfter.entries[24].freqMhz)
    assertEquals(72_500, smallAfter.entries[24].volt)
    assertEquals(smallAfter.entries[23].word0, smallAfter.entries[24].word0)
    assertEquals(2, afterEdit.modifiedCount)
    assertEquals(1, afterEdit.visibleModifiedCount)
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
  fun `flasher enforces mcupm dual-slot vs vendor_dlkm active-slot-only, rejects vendor, and supports backup restore`() {
    val vm = OppEditorViewModel()
    vm.setFlashPartition(FlashPartition.MCUPM)
    vm.setFlashSlotTarget(FlashSlotTarget.BOTH_SLOTS)
    assertEquals(FlashSlotTarget.BOTH_SLOTS, vm.uiState.value.flashSlotTarget)

    vm.setFlashPartition(FlashPartition.VENDOR_DLKM)
    assertEquals(FlashSlotTarget.ACTIVE_ONLY, vm.uiState.value.flashSlotTarget)
    vm.setFlashSlotTarget(FlashSlotTarget.BOTH_SLOTS)
    assertEquals(FlashSlotTarget.ACTIVE_ONLY, vm.uiState.value.flashSlotTarget)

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

    vm.setFlashPartition(FlashPartition.VENDOR_DLKM)
    vm.requestFlashConfirm(withBackup = false)
    assertEquals("No image selected", vm.uiState.value.errorDialog?.title)
    vm.dismissErrorDialog()

    // Selecting a backup stages restore source and opens confirmation dialog
    val backup =
      BackupFileInfo(
        fileName = "mcupm_a_backup_20261203_100000.img",
        fullPath = "/sdcard/Download/OPP_Editor_Backup/mcupm_a_backup_20261203_100000.img",
        sizeBytes = 126_976L,
        partitionHint = FlashPartition.MCUPM,
      )
    vm.selectBackupForRestore(backup)
    assertEquals(FlashPartition.MCUPM, vm.uiState.value.flashPartition)
    assertEquals(backup.fullPath, vm.uiState.value.flashSelectedBackupPath)
    assertFalse(vm.uiState.value.pendingFlashWithBackup)
    assertTrue(vm.uiState.value.showFlashConfirmDialog)
    vm.dismissFlashConfirmDialog()

    assertNotNull(FlashPartition.validateImageFilename("vendor.img", FlashPartition.VENDOR_DLKM))
    assertNotNull(FlashPartition.validateImageFilename("vendor_a.img", FlashPartition.MCUPM))
    assertNull(FlashPartition.validateImageFilename("vendor_dlkm.img", FlashPartition.VENDOR_DLKM))
    assertNull(FlashPartition.validateImageFilename("mcupm.img", FlashPartition.MCUPM))

    assertEquals("124.0 KB", Formatters.formatFileSize(126_976L))
    assertEquals("-25 mV", Formatters.formatSignedDeltaMv(97_500L, 100_000L))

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

  @Test
  fun `cpu sync mode allows negative freq and volt adjustments and preserves ordering`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)

    val docBefore = vm.uiState.value.cpuDocument!!
    val littleBefore = docBefore.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    val origRow0Freq = littleBefore.entries[0].freqMhz
    val origRow0Volt = littleBefore.entries[0].volt
    val origRow1Freq = littleBefore.entries[1].freqMhz
    val origRow1Volt = littleBefore.entries[1].volt

    // Step down by 25 MHz and 6.25 mV (625 in 10uV) with sync = true
    val err = vm.updateCpuEntry(
      cluster = CpuCluster.LITTLE_CPU,
      index = 0,
      freqMhz = origRow0Freq - 25,
      volt = origRow0Volt - 625,
      posdiv = 0,
      sync = true,
    )
    assertNull(err)

    val docAfter = vm.uiState.value.cpuDocument!!
    val littleAfter = docAfter.tables.first { it.cluster == CpuCluster.LITTLE_CPU }
    assertEquals(origRow0Freq - 25, littleAfter.entries[0].freqMhz)
    assertEquals(origRow0Volt - 625, littleAfter.entries[0].volt)
    assertEquals(origRow1Freq - 25, littleAfter.entries[1].freqMhz)
    assertEquals(origRow1Volt - 625, littleAfter.entries[1].volt)

    // Verify ordering
    for (i in 1 until littleAfter.entries.size) {
      assertTrue(littleAfter.entries[i].freqMhz <= littleAfter.entries[i - 1].freqMhz)
    }
    // Verify last row duplicate mirroring
    assertEquals(littleAfter.entries[littleAfter.entries.size - 2].freqMhz, littleAfter.entries.last().freqMhz)
    assertEquals(littleAfter.entries[littleAfter.entries.size - 2].volt, littleAfter.entries.last().volt)
  }

  @Test
  fun `viewModel enforces updated cpu and bus hardware limits`() {
    val bytes = buildStockMcupm()
    val parsed = (McupmParser.parse("mcupm.img", bytes) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)

    // Little CPU: max 2725 MHz, 1200 mV (120000 10uV)
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, 2725, 120_000, 0))
    assertNotNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, 2726, 120_000, 0))
    assertNotNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, 2725, 120_625, 0))

    // Big CPU: max 2725 MHz, 1200 mV
    assertNull(vm.updateCpuEntry(CpuCluster.BIG_CPU, 0, 2725, 120_000, 0))
    assertNotNull(vm.updateCpuEntry(CpuCluster.BIG_CPU, 0, 2750, 120_000, 0))

    // BUS: max 4000 MHz, 1200 mV
    assertNull(vm.updateCpuEntry(CpuCluster.BUS, 0, 4000, 120_000, 0))
    assertNotNull(vm.updateCpuEntry(CpuCluster.BUS, 0, 4025, 120_000, 0))
    assertNotNull(vm.updateCpuEntry(CpuCluster.BUS, 0, 4000, 120_625, 0))

    // Voltage input rounds to nearest 6.25 mV step (625)
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, 2500, 101_000, 0))
    val rounded = vm.uiState.value.cpuDocument!!.tables.first { it.cluster == CpuCluster.LITTLE_CPU }.entries[0].volt
    assertEquals(101_250, rounded)
  }

  @Test
  fun `gpu dual sync shifts frequencies proportionally and syncs vsram with volt`() {
    val bytes = OppBinaryParserTest().buildSyntheticGpuKo()
    val parsed = (Elf64GpuParser.parse("mtk_gpufreq.ko", bytes) as ParseResult.Success).document
      as OppDocument.GpuFreqDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)
    assertEquals(MainTab.GPU, vm.uiState.value.selectedTab)

    val doc = vm.uiState.value.gpuDocument!!
    val entry0 = doc.entries[0]
    val entry1 = doc.entries[1]

    // 1. Shift frequency with sync = true
    val errFreq = vm.updateGpuEntry(
      index = 0,
      freqKhz = entry0.freqKhz - 25_000L,
      volt = entry0.volt,
      vsram = entry0.vsram,
      posdiv = entry0.posdiv,
      vaging = entry0.vaging,
      sync = true,
      syncVsram = false,
    )
    assertNull(errFreq)
    val docAfterFreq = vm.uiState.value.gpuDocument!!
    assertEquals(entry0.freqKhz - 25_000L, docAfterFreq.entries[0].freqKhz)
    assertEquals(entry1.freqKhz - 25_000L, docAfterFreq.entries[1].freqKhz)

    // 2. Adjust volt with sync = true and syncVsram = true: shifts volt and vsram across all OPPs
    val voltDelta = 80_000L - entry0.volt
    val errVsram = vm.updateGpuEntry(
      index = 0,
      freqKhz = docAfterFreq.entries[0].freqKhz,
      volt = 80_000L,
      vsram = 85_000L,
      posdiv = entry0.posdiv,
      vaging = entry0.vaging,
      sync = true,
      syncVsram = true,
    )
    assertNull(errVsram)
    val docAfterVsram = vm.uiState.value.gpuDocument!!
    assertEquals(80_000L, docAfterVsram.entries[0].volt)
    assertEquals(80_000L, docAfterVsram.entries[0].vsram)
    assertEquals(docAfterFreq.entries[1].volt + voltDelta, docAfterVsram.entries[1].volt)
    assertEquals(maxOf(docAfterFreq.entries[1].vsram + voltDelta, maxOf(docAfterVsram.entries[1].volt, 75_000L)), docAfterVsram.entries[1].vsram)
  }

  @Test
  fun `power reboot cancel returns to options popup and all targets use graceful framework reboot`() {
    assertEquals("Reboot System", RebootTarget.SYSTEM.buttonLabel)
    assertEquals("Reboot System?", RebootTarget.SYSTEM.dialogTitle)

    val vm = OppEditorViewModel()
    assertFalse(vm.uiState.value.showRebootVariantsDialog)
    assertNull(vm.uiState.value.pendingPowerRebootTarget)

    vm.openPowerOptions()
    assertTrue(vm.uiState.value.showRebootVariantsDialog)

    vm.requestPowerReboot(RebootTarget.SYSTEM)
    assertFalse(vm.uiState.value.showRebootVariantsDialog)
    assertEquals(RebootTarget.SYSTEM, vm.uiState.value.pendingPowerRebootTarget)

    // Cancel or tap outside confirmation dialog must return to RebootVariantsDialog
    vm.dismissPowerRebootDialog()
    assertNull(vm.uiState.value.pendingPowerRebootTarget)
    assertTrue(vm.uiState.value.showRebootVariantsDialog)

    vm.requestPowerReboot(RebootTarget.RECOVERY)
    vm.dismissPowerRebootDialog()
    assertNull(vm.uiState.value.pendingPowerRebootTarget)
    assertTrue(vm.uiState.value.showRebootVariantsDialog)

    vm.dismissPowerOptions()
    assertFalse(vm.uiState.value.showRebootVariantsDialog)

    val testEnv =
      mapOf(
        "BOOTCLASSPATH" to "/apex/com.android.art/javalib/core-oj.jar",
        "ANDROID_ART_ROOT" to "/apex/com.android.art",
      )
    val sysScript = RootFlasher.buildGracefulRebootScript(RebootTarget.SYSTEM, testEnv)
    assertTrue(sysScript.contains("unset LD_PRELOAD LD_LIBRARY_PATH CLASSPATH"))
    assertTrue(sysScript.contains("export BOOTCLASSPATH='/apex/com.android.art/javalib/core-oj.jar'"))
    assertTrue(sysScript.contains("/system/bin/svc power reboot"))
    assertTrue(sysScript.contains("android.intent.action.REBOOT"))

    val recScript = RootFlasher.buildGracefulRebootScript(RebootTarget.RECOVERY, testEnv)
    assertTrue(recScript.contains("/system/bin/svc power reboot recovery"))

    val blScript = RootFlasher.buildGracefulRebootScript(RebootTarget.BOOTLOADER, testEnv)
    assertTrue(blScript.contains("/system/bin/svc power reboot bootloader"))
  }

  @Test
  fun `suggestedExportFilename reflects top frequencies for cpu and gpu documents`() {
    val vm = OppEditorViewModel()
    val cpuDoc = (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    vm.loadParsedDocument(cpuDoc)

    assertEquals("L2000_B2200_BUS1540.img", vm.suggestedExportFilename())

    vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, 2300, 105_000, 0)
    vm.updateCpuEntry(CpuCluster.BIG_CPU, 0, 2600, 108_750, 0)
    vm.updateCpuEntry(CpuCluster.BUS, 0, 1200, 90_000, 1, sync = true)
    assertEquals("L2300_B2600_BUS1200.img", vm.suggestedExportFilename())

    val gpuDoc = (Elf64GpuParser.parse("mtk_gpufreq_mt6789.ko", OppBinaryParserTest().buildSyntheticGpuKo()) as ParseResult.Success).document
      as OppDocument.GpuFreqDocument
    vm.loadParsedDocument(gpuDoc)
    val topGpuEntry = gpuDoc.entries.maxBy { it.freqKhz }
    val expectedGpuMax = Formatters.formatMhzValueFromKhz(topGpuEntry.freqKhz)
    val expectedGpuVolt = Formatters.formatMvValue(topGpuEntry.volt)
    assertEquals("GPU${expectedGpuMax}_${expectedGpuVolt}mV.ko", vm.suggestedExportFilename())
  }

  @Test
  fun `stock bottom opp floor is enforced across all cpu tables and sync mode`() {
    val parsed = (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    val vm = OppEditorViewModel()
    vm.loadParsedDocument(parsed)

    for (cluster in CpuCluster.entries) {
      val table = vm.uiState.value.cpuDocument!!.tables.first { it.cluster == cluster }
      val bottomEntry = table.visibleEntries.last()
      val bottomIdx = bottomEntry.index
      assertNotNull(
        vm.updateCpuEntry(cluster, bottomIdx, bottomEntry.freqMhz - 25, bottomEntry.volt, bottomEntry.posdiv, sync = false),
      )
      assertNotNull(
        vm.updateCpuEntry(cluster, bottomIdx, bottomEntry.freqMhz, bottomEntry.volt - 625, bottomEntry.posdiv, sync = false),
      )
      assertNotNull(
        vm.updateCpuEntry(cluster, bottomIdx, bottomEntry.freqMhz - 25, bottomEntry.volt, bottomEntry.posdiv, sync = true),
      )

      // Even when adjusting top row downward with sync=true, bottom row stays >= stock floor
      assertNull(
        vm.adjustCpuEntry(cluster, index = 0, freqDeltaMhz = -100, voltDelta10uV = -5000, sync = true),
      )
      val updatedTable = vm.uiState.value.cpuDocument!!.tables.first { it.cluster == cluster }
      val updatedBottom = updatedTable.visibleEntries.last()
      assertTrue(updatedBottom.freqMhz >= bottomEntry.freqMhz)
      assertTrue(updatedBottom.volt >= bottomEntry.volt)
    }
  }

  @Test
  fun `cpu sync toggle persists across clusters and undo stays isolated between cpu and gpu`() {
    val cpuDoc = (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    val gpuDoc = (Elf64GpuParser.parse("mtk_gpufreq_mt6789.ko", OppBinaryParserTest().buildSyntheticGpuKo()) as ParseResult.Success).document
      as OppDocument.GpuFreqDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(cpuDoc)
    vm.setCpuSyncEnabled(true)
    assertTrue(vm.uiState.value.cpuSyncEnabled)

    vm.selectCpuCluster(CpuCluster.BIG_CPU)
    assertTrue(vm.uiState.value.cpuSyncEnabled)
    vm.selectCpuCluster(CpuCluster.BUS)
    assertTrue(vm.uiState.value.cpuSyncEnabled)

    // Edit CPU row and verify no-op edit does not push duplicate undo entries
    val topCpuFreq = vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz
    val topCpuVolt = vm.uiState.value.cpuDocument!!.tables.first().entries[0].volt
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, topCpuFreq + 50, topCpuVolt, 0))
    assertEquals(1, vm.uiState.value.cpuUndoStackSize)
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, topCpuFreq + 50, topCpuVolt, 0))
    assertEquals(1, vm.uiState.value.cpuUndoStackSize)

    // Load GPU and edit GPU row
    vm.loadParsedDocument(gpuDoc)
    assertTrue(vm.uiState.value.cpuSyncEnabled)
    val topGpu = vm.uiState.value.gpuDocument!!.entries[0]
    assertNull(vm.updateGpuEntry(0, topGpu.freqKhz + 25_000L, topGpu.volt, topGpu.vsram, topGpu.posdiv, topGpu.vaging))
    assertEquals(1, vm.uiState.value.gpuUndoStackSize)
    assertEquals(1, vm.uiState.value.cpuUndoStackSize)

    // Explicit undo on CPU while GPU tab is selected only undoes CPU
    vm.undo(MainTab.CPU)
    assertEquals(0, vm.uiState.value.cpuUndoStackSize)
    assertEquals(0, vm.uiState.value.cpuDocument!!.modifiedCount)
    assertEquals(1, vm.uiState.value.gpuUndoStackSize)
    assertTrue(vm.uiState.value.gpuDocument!!.modifiedCount > 0)

    // Switching back and undoing GPU works cleanly
    vm.selectTab(MainTab.GPU)
    vm.undo(MainTab.GPU)
    assertEquals(0, vm.uiState.value.gpuUndoStackSize)
    assertEquals(0, vm.uiState.value.gpuDocument!!.modifiedCount)
  }

  @Test
  fun `redo restores undone cpu and gpu edits and clears on new edits`() {
    val cpuDoc = (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    val gpuDoc = (Elf64GpuParser.parse("mtk_gpufreq_mt6789.ko", OppBinaryParserTest().buildSyntheticGpuKo()) as ParseResult.Success).document
      as OppDocument.GpuFreqDocument

    val vm = OppEditorViewModel()
    vm.loadParsedDocument(cpuDoc)

    val topCpuFreq = vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz
    val topCpuVolt = vm.uiState.value.cpuDocument!!.tables.first().entries[0].volt
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, topCpuFreq + 50, topCpuVolt, 0))
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, topCpuFreq + 100, topCpuVolt, 0))
    assertEquals(2, vm.uiState.value.cpuUndoStackSize)
    assertEquals(0, vm.uiState.value.cpuRedoStackSize)

    vm.undo(MainTab.CPU)
    assertEquals(topCpuFreq + 50, vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz)
    assertEquals(1, vm.uiState.value.cpuUndoStackSize)
    assertEquals(1, vm.uiState.value.cpuRedoStackSize)

    vm.redo(MainTab.CPU)
    assertEquals(topCpuFreq + 100, vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz)
    assertEquals(2, vm.uiState.value.cpuUndoStackSize)
    assertEquals(0, vm.uiState.value.cpuRedoStackSize)

    // Undo then apply a brand-new edit: redo stack must clear
    vm.undo(MainTab.CPU)
    assertEquals(1, vm.uiState.value.cpuRedoStackSize)
    assertNull(vm.updateCpuEntry(CpuCluster.LITTLE_CPU, 0, topCpuFreq + 75, topCpuVolt, 0))
    assertEquals(0, vm.uiState.value.cpuRedoStackSize)

    // GPU undo + redo works independently
    vm.loadParsedDocument(gpuDoc)
    val topGpu = vm.uiState.value.gpuDocument!!.entries[0]
    assertNull(vm.updateGpuEntry(0, topGpu.freqKhz + 75_000L, topGpu.volt, topGpu.vsram, topGpu.posdiv, topGpu.vaging))
    assertEquals(1, vm.uiState.value.gpuUndoStackSize)
    assertEquals(0, vm.uiState.value.gpuRedoStackSize)

    vm.undo(MainTab.GPU)
    assertEquals(topGpu.freqKhz, vm.uiState.value.gpuDocument!!.entries[0].freqKhz)
    assertEquals(0, vm.uiState.value.gpuUndoStackSize)
    assertEquals(1, vm.uiState.value.gpuRedoStackSize)

    vm.redo(MainTab.GPU)
    assertEquals(topGpu.freqKhz + 75_000L, vm.uiState.value.gpuDocument!!.entries[0].freqKhz)
    assertEquals(1, vm.uiState.value.gpuUndoStackSize)
    assertEquals(0, vm.uiState.value.gpuRedoStackSize)
  }

  @Test
  fun `frequency step selection supports 25 50 75 100 and persists across clusters and tabs`() {
    val vm = OppEditorViewModel()
    assertEquals(25, vm.uiState.value.freqStepMhz)

    for (step in listOf(50, 75, 100, 25)) {
      vm.setFreqStepMhz(step)
      assertEquals(step, vm.uiState.value.freqStepMhz)
    }

    // Unsupported step is ignored
    vm.setFreqStepMhz(33)
    assertEquals(25, vm.uiState.value.freqStepMhz)

    vm.setFreqStepMhz(75)
    val cpuDoc = (McupmParser.parse("mcupm.img", buildStockMcupm()) as ParseResult.Success).document
      as OppDocument.CpuMcupmDocument
    vm.loadParsedDocument(cpuDoc)
    assertEquals(75, vm.uiState.value.freqStepMhz)

    val topBefore = vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz
    assertNull(vm.adjustCpuEntry(CpuCluster.LITTLE_CPU, index = 0, freqDeltaMhz = 75, voltDelta10uV = 0, sync = false))
    assertEquals(topBefore + 75, vm.uiState.value.cpuDocument!!.tables.first().entries[0].freqMhz)

    vm.selectCpuCluster(CpuCluster.BIG_CPU)
    assertEquals(75, vm.uiState.value.freqStepMhz)
    vm.selectTab(MainTab.GPU)
    assertEquals(75, vm.uiState.value.freqStepMhz)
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
