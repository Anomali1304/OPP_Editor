package opp.editor.mt6789.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget

data class DeviceSlotInfo(
  val hasProbed: Boolean = false,
  val isRootAvailable: Boolean = false,
  val isAbDevice: Boolean = true,
  val activeSlotSuffix: String = "",
  val mcupmActivePath: String? = null,
  val mcupmSlotAPath: String? = null,
  val mcupmSlotBPath: String? = null,
  val vendorDlkmActivePath: String? = null,
  val probeDetail: String = "Not checked",
) {
  val activeSlotDisplay: String
    get() =
      when {
        activeSlotSuffix == "_a" -> "Slot A"
        activeSlotSuffix == "_b" -> "Slot B"
        isAbDevice && activeSlotSuffix.isBlank() -> "Unknown"
        else -> "Non-A/B"
      }
}

data class BlockTargetSpec(
  val slotLabel: String,
  val partitionNodeName: String,
  val resolvedBlockPath: String,
)

data class FlashExecutionResult(
  val success: Boolean,
  val partition: FlashPartition,
  val slotTarget: FlashSlotTarget,
  val flashedSlots: List<String>,
  val backupFiles: List<String>,
  val logs: List<String>,
  val errorTitle: String? = null,
  val errorDetail: String? = null,
)

object RootFlasher {

  const val BACKUP_DIR_PATH = "/sdcard/Download/OPP_Editor_Backup"

  internal fun resolveTargetBlockSpecs(
    partition: FlashPartition,
    slotTarget: FlashSlotTarget,
    deviceInfo: DeviceSlotInfo,
  ): Result<List<BlockTargetSpec>> {
    if (partition == FlashPartition.VENDOR_DLKM && slotTarget != FlashSlotTarget.ACTIVE_ONLY) {
      return Result.failure(
        IllegalArgumentException(
          "The vendor_dlkm partition only supports flashing to the active slot.",
        ),
      )
    }

    return when (partition) {
      FlashPartition.MCUPM -> {
        when (slotTarget) {
          FlashSlotTarget.ACTIVE_ONLY -> {
            val suffix = deviceInfo.activeSlotSuffix
            val path =
              deviceInfo.mcupmActivePath
                ?: if (suffix.isNotEmpty()) "/dev/block/by-name/mcupm$suffix" else "/dev/block/by-name/mcupm"
            val label = if (suffix.isNotEmpty()) "Active Slot ($suffix)" else "mcupm"
            Result.success(listOf(BlockTargetSpec(label, "mcupm$suffix", path)))
          }
          FlashSlotTarget.BOTH_SLOTS -> {
            if (!deviceInfo.isAbDevice && deviceInfo.mcupmSlotAPath == null && deviceInfo.mcupmSlotBPath == null) {
              val path = deviceInfo.mcupmActivePath ?: "/dev/block/by-name/mcupm"
              Result.success(listOf(BlockTargetSpec("mcupm (Single Slot)", "mcupm", path)))
            } else {
              val pathA = deviceInfo.mcupmSlotAPath ?: "/dev/block/by-name/mcupm_a"
              val pathB = deviceInfo.mcupmSlotBPath ?: "/dev/block/by-name/mcupm_b"
              Result.success(
                listOf(
                  BlockTargetSpec("Slot A (_a)", "mcupm_a", pathA),
                  BlockTargetSpec("Slot B (_b)", "mcupm_b", pathB),
                ),
              )
            }
          }
        }
      }
      FlashPartition.VENDOR_DLKM -> {
        val suffix = deviceInfo.activeSlotSuffix
        val path =
          deviceInfo.vendorDlkmActivePath
            ?: if (suffix.isNotEmpty()) "/dev/block/mapper/vendor_dlkm$suffix" else "/dev/block/mapper/vendor_dlkm"
        val label = if (suffix.isNotEmpty()) "Active Slot ($suffix)" else "vendor_dlkm"
        Result.success(listOf(BlockTargetSpec(label, "vendor_dlkm$suffix", path)))
      }
    }
  }

  suspend fun probeDevice(): DeviceSlotInfo =
    withContext(Dispatchers.IO) {
      val rootCheck = runShell("su", "-c", "id")
      if (rootCheck.exitCode != 0 || !rootCheck.stdout.contains("uid=0")) {
        return@withContext DeviceSlotInfo(
          hasProbed = true,
          isRootAvailable = false,
          isAbDevice = true,
          activeSlotSuffix = "",
          probeDetail = "Root access (su) unavailable or denied.",
        )
      }

      val probeScript =
        """
        SLOT=$(getprop ro.boot.slot_suffix 2>/dev/null)
        if [ -z "${'$'}SLOT" ]; then
          ALT=$(getprop ro.boot.slot 2>/dev/null)
          if [ -n "${'$'}ALT" ]; then
            SLOT="_${'$'}ALT"
          fi
        fi
        AB=$(getprop ro.build.ab_update 2>/dev/null)
        echo "SLOT=${'$'}SLOT"
        echo "AB=${'$'}AB"
        for p in /dev/block/by-name/mcupm_a /dev/block/by-name/mcupm_b /dev/block/by-name/mcupm; do
          if [ -e "${'$'}p" ]; then
            echo "FOUND_MCUPM=${'$'}p"
          fi
        done
        for p in "/dev/block/by-name/vendor_dlkm${'$'}SLOT" "/dev/block/mapper/vendor_dlkm${'$'}SLOT" /dev/block/mapper/vendor_dlkm /dev/block/by-name/vendor_dlkm; do
          if [ -e "${'$'}p" ]; then
            echo "FOUND_VDLKM=${'$'}p"
            break
          fi
        done
        """.trimIndent()

      val res = runShell("su", "-c", probeScript)
      val lines = res.stdout.lines()
      val slotSuffix =
        lines.firstOrNull { it.startsWith("SLOT=") }?.removePrefix("SLOT=")?.trim().orEmpty()
      val abProp =
        lines.firstOrNull { it.startsWith("AB=") }?.removePrefix("AB=")?.trim().orEmpty()
      val foundMcupm =
        lines.filter { it.startsWith("FOUND_MCUPM=") }.map { it.removePrefix("FOUND_MCUPM=").trim() }
      val foundVdlkm =
        lines.firstOrNull { it.startsWith("FOUND_VDLKM=") }?.removePrefix("FOUND_VDLKM=")?.trim()

      val pathA = foundMcupm.firstOrNull { it.endsWith("_a") }
      val pathB = foundMcupm.firstOrNull { it.endsWith("_b") }
      val pathSingle = foundMcupm.firstOrNull { it.endsWith("/mcupm") }
      val isAb = abProp == "true" || slotSuffix.isNotEmpty() || pathA != null || pathB != null
      val mcupmActive =
        when (slotSuffix) {
          "_a" -> pathA ?: pathSingle
          "_b" -> pathB ?: pathSingle
          else -> pathSingle ?: pathA
        }

      DeviceSlotInfo(
        hasProbed = true,
        isRootAvailable = true,
        isAbDevice = isAb,
        activeSlotSuffix = slotSuffix,
        mcupmActivePath = mcupmActive,
        mcupmSlotAPath = pathA,
        mcupmSlotBPath = pathB,
        vendorDlkmActivePath = foundVdlkm,
        probeDetail = "Root active (uid=0)",
      )
    }

  suspend fun backupAndFlash(
    context: Context,
    partition: FlashPartition,
    slotTarget: FlashSlotTarget,
    imageBytes: ByteArray,
    sourceFileName: String,
    createBackup: Boolean,
    deviceInfo: DeviceSlotInfo,
  ): FlashExecutionResult =
    withContext(Dispatchers.IO) {
      val logs = mutableListOf<String>()
      val backupFiles = mutableListOf<String>()
      val flashedSlots = mutableListOf<String>()

      val nameError = FlashPartition.validateImageFilename(sourceFileName, partition)
      if (nameError != null) {
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = listOf("ERROR: $nameError"),
          errorTitle = "Unsupported file",
          errorDetail = nameError,
        )
      }

      if (imageBytes.isEmpty()) {
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = listOf("ERROR: Selected image file is empty (0 bytes)."),
          errorTitle = "Invalid image",
          errorDetail = "The selected image file is 0 bytes.",
        )
      }

      if (!deviceInfo.isRootAvailable) {
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = listOf("ERROR: Root access (su) is unavailable."),
          errorTitle = "Root required",
          errorDetail = "Root access (su) is required to access partition block devices (Magisk/KernelSU/APatch).",
        )
      }

      val targetSpecs =
        resolveTargetBlockSpecs(partition, slotTarget, deviceInfo).getOrElse { err ->
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = emptyList(),
            backupFiles = emptyList(),
            logs = listOf("ERROR: ${err.message}"),
            errorTitle = "Invalid slot target",
            errorDetail = err.message ?: "This partition and slot combination is not supported.",
          )
        }

      val stagedFile = File(context.cacheDir, "opp_flash_stage_${partition.partitionName}.img")
      try {
        stagedFile.writeBytes(imageBytes)
        logs += "Preparing image: $sourceFileName (${imageBytes.size} bytes)"
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        if (createBackup) {
          val mkdirRes = runShell("su", "-c", "mkdir -p '$BACKUP_DIR_PATH'")
          if (mkdirRes.exitCode != 0) {
            return@withContext FlashExecutionResult(
              success = false,
              partition = partition,
              slotTarget = slotTarget,
              flashedSlots = emptyList(),
              backupFiles = backupFiles,
              logs = logs + "ERROR: Failed to create backup directory $BACKUP_DIR_PATH: ${mkdirRes.stderr}",
              errorTitle = "Backup failed",
              errorDetail = "Failed to create backup directory at $BACKUP_DIR_PATH.",
            )
          }
        }

        for (spec in targetSpecs) {
          val verifyRes =
            runShell(
              "su",
              "-c",
              """
              if [ ! -e "${spec.resolvedBlockPath}" ]; then
                echo "MISSING"
                exit 2
              fi
              BSIZE=$(blockdev --getsize64 "${spec.resolvedBlockPath}" 2>/dev/null || echo 0)
              echo "BSIZE=${'$'}BSIZE"
              """.trimIndent(),
            )
          if (verifyRes.exitCode != 0 || verifyRes.stdout.contains("MISSING")) {
            return@withContext FlashExecutionResult(
              success = false,
              partition = partition,
              slotTarget = slotTarget,
              flashedSlots = flashedSlots,
              backupFiles = backupFiles,
              logs = logs + "ERROR: Block device ${spec.resolvedBlockPath} not found.",
              errorTitle = "Partition not found",
              errorDetail =
                "Partition path ${spec.resolvedBlockPath} (${spec.slotLabel}) was not found on this device.",
            )
          }

          val blockSize =
            verifyRes.stdout
              .lines()
              .firstOrNull { it.startsWith("BSIZE=") }
              ?.removePrefix("BSIZE=")
              ?.trim()
              ?.toLongOrNull() ?: 0L
          if (blockSize > 0L && imageBytes.size.toLong() > blockSize) {
            return@withContext FlashExecutionResult(
              success = false,
              partition = partition,
              slotTarget = slotTarget,
              flashedSlots = flashedSlots,
              backupFiles = backupFiles,
              logs =
                logs +
                  "ERROR: Image size (${imageBytes.size} B) exceeds ${spec.partitionNodeName} capacity ($blockSize B).",
              errorTitle = "Image too large",
              errorDetail =
                "Image size (${imageBytes.size} bytes) exceeds partition ${spec.partitionNodeName} size ($blockSize bytes).",
            )
          }

          if (createBackup) {
            val backupPath = "$BACKUP_DIR_PATH/${spec.partitionNodeName}_backup_$timestamp.img"
            logs += "Backing up ${spec.slotLabel} -> $backupPath..."
            val backupRes =
              runShell(
                "su",
                "-c",
                "dd if=\"${spec.resolvedBlockPath}\" of=\"$backupPath\" bs=4096 && sync",
              )
            if (backupRes.exitCode != 0) {
              return@withContext FlashExecutionResult(
                success = false,
                partition = partition,
                slotTarget = slotTarget,
                flashedSlots = flashedSlots,
                backupFiles = backupFiles,
                logs = logs + "ERROR: Backup failed: ${backupRes.stderr.ifBlank { backupRes.stdout }}",
                errorTitle = "Backup failed",
                errorDetail =
                  "Failed to back up ${spec.slotLabel}: ${backupRes.stderr.ifBlank { "exit code ${backupRes.exitCode}" }}",
              )
            }
            backupFiles += backupPath
            logs += "Backup saved: $backupPath"
          }

          logs += "Flashing ${spec.slotLabel} (${spec.resolvedBlockPath})..."
          val flashCmd =
            """
            RO=$(blockdev --getro "${spec.resolvedBlockPath}" 2>/dev/null || echo 0)
            if [ "${'$'}RO" = "1" ]; then
              blockdev --setrw "${spec.resolvedBlockPath}" 2>/dev/null || true
            fi
            dd if="${stagedFile.absolutePath}" of="${spec.resolvedBlockPath}" bs=4096 conv=fsync && sync
            """.trimIndent()
          val flashRes = runShell("su", "-c", flashCmd)
          if (flashRes.exitCode != 0) {
            return@withContext FlashExecutionResult(
              success = false,
              partition = partition,
              slotTarget = slotTarget,
              flashedSlots = flashedSlots,
              backupFiles = backupFiles,
              logs = logs + "ERROR: Flash failed on ${spec.slotLabel}: ${flashRes.stderr.ifBlank { flashRes.stdout }}",
              errorTitle = "Flash failed",
              errorDetail =
                "Failed to write to ${spec.resolvedBlockPath}: ${flashRes.stderr.ifBlank { "exit code ${flashRes.exitCode}" }}",
            )
          }
          flashedSlots += spec.slotLabel
          logs += "Flashed ${spec.slotLabel} successfully"
        }

        FlashExecutionResult(
          success = true,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = flashedSlots,
          backupFiles = backupFiles,
          logs = logs,
        )
      } finally {
        runCatching { stagedFile.delete() }
      }
    }

  suspend fun rebootDevice(): Result<Unit> =
    withContext(Dispatchers.IO) {
      val res = runShell("su", "-c", "sync && (svc power reboot || reboot)")
      if (res.exitCode == 0) {
        Result.success(Unit)
      } else {
        Result.failure(
          IllegalStateException(
            res.stderr.ifBlank { "Failed to run reboot command (exit ${res.exitCode})." },
          ),
        )
      }
    }

  private data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
  )

  private fun runShell(vararg command: String): ShellResult {
    return try {
      val process = ProcessBuilder(*command).start()
      val stdout = process.inputStream.bufferedReader().use { it.readText() }
      val stderr = process.errorStream.bufferedReader().use { it.readText() }
      val exitCode = process.waitFor()
      ShellResult(exitCode = exitCode, stdout = stdout, stderr = stderr)
    } catch (t: Throwable) {
      ShellResult(exitCode = -1, stdout = "", stderr = t.message ?: "Shell execution error")
    }
  }
}
