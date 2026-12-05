package opp.editor.mt6789.data

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import opp.editor.mt6789.binary.McupmParser
import opp.editor.mt6789.model.BackupFileInfo
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashProgress
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.ParseResult
import opp.editor.mt6789.util.Formatters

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

sealed interface FlashSource {
  val fileName: String
  val sizeBytes: Long

  data class Bytes(
    override val fileName: String,
    val bytes: ByteArray,
  ) : FlashSource {
    override val sizeBytes: Long
      get() = bytes.size.toLong()
  }

  data class SafUri(
    override val fileName: String,
    val uri: Uri,
    override val sizeBytes: Long,
  ) : FlashSource

  data class DeviceFile(
    override val fileName: String,
    val path: String,
    override val sizeBytes: Long,
  ) : FlashSource
}

enum class RebootTarget(
  val buttonLabel: String,
  val dialogTitle: String,
  val dialogBody: String,
  val rebootReason: String?,
) {
  SYSTEM(
    buttonLabel = "Reboot System",
    dialogTitle = "Reboot System?",
    dialogBody = "Your device will restart normally into Android.",
    rebootReason = null,
  ),
  RECOVERY(
    buttonLabel = "Recovery",
    dialogTitle = "Reboot to Recovery?",
    dialogBody = "Your device will restart directly into Recovery mode.",
    rebootReason = "recovery",
  ),
  BOOTLOADER(
    buttonLabel = "Bootloader",
    dialogTitle = "Reboot to Bootloader?",
    dialogBody = "Your device will restart directly into Fastboot / Bootloader mode.",
    rebootReason = "bootloader",
  ),
}

object RootFlasher {

  const val BACKUP_DIR_PATH = "/sdcard/Download/OPP_Editor_Backup"
  private const val CHUNK_BYTES = 64 * 1024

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

  suspend fun dumpActiveMcupm(deviceInfo: DeviceSlotInfo): Result<Pair<String, ByteArray>> =
    withContext(Dispatchers.IO) {
      val info = if (deviceInfo.hasProbed) deviceInfo else probeDevice()
      if (!info.isRootAvailable) {
        return@withContext Result.failure(
          IllegalStateException("Root access (su) is required to dump mcupm."),
        )
      }
      val spec =
        resolveTargetBlockSpecs(FlashPartition.MCUPM, FlashSlotTarget.ACTIVE_ONLY, info)
          .getOrElse { return@withContext Result.failure(it) }
          .first()

      val dumpRes =
        runShellBinary(
          "su",
          "-c",
          """
          if [ ! -e "${spec.resolvedBlockPath}" ]; then exit 2; fi
          BSIZE=$(blockdev --getsize64 "${spec.resolvedBlockPath}" 2>/dev/null || echo 0)
          if [ "${'$'}BSIZE" -gt 0 ] && [ "${'$'}BSIZE" -le 4194304 ]; then
            dd if="${spec.resolvedBlockPath}" bs=65536 2>/dev/null
          else
            dd if="${spec.resolvedBlockPath}" bs=65536 count=16 2>/dev/null
          fi
          """.trimIndent(),
        )
      if (dumpRes.exitCode != 0) {
        return@withContext Result.failure(
          IllegalStateException(
            dumpRes.stderr.ifBlank {
              "Failed to read ${spec.resolvedBlockPath} (exit ${dumpRes.exitCode})."
            },
          ),
        )
      }

      val bytes = dumpRes.stdoutBytes
      if (bytes.size < 4096) {
        return@withContext Result.failure(
          IllegalStateException(
            "Read only ${bytes.size} bytes from ${spec.partitionNodeName}; partition appears invalid or unreadable.",
          ),
        )
      }

      val suggestedName = "${spec.partitionNodeName}.img"
      when (val parsed = McupmParser.parse(suggestedName, bytes)) {
        is ParseResult.Error ->
          Result.failure(IllegalStateException("${parsed.title}: ${parsed.detail}"))
        is ParseResult.Success -> Result.success(suggestedName to bytes)
      }
    }

  suspend fun listBackups(): Result<List<BackupFileInfo>> =
    withContext(Dispatchers.IO) {
      val script =
        """
        if [ -d "$BACKUP_DIR_PATH" ]; then
          for f in "$BACKUP_DIR_PATH"/*.img; do
            if [ -f "${'$'}f" ]; then
              SZ=$(wc -c < "${'$'}f" 2>/dev/null || echo 0)
              echo "${'$'}SZ|${'$'}f"
            fi
          done
        fi
        """.trimIndent()
      val res = runShell("su", "-c", script)
      if (res.exitCode != 0) {
        return@withContext Result.failure(
          IllegalStateException(res.stderr.ifBlank { "Unable to read backup folder." }),
        )
      }
      val items =
        res.stdout
          .lines()
          .mapNotNull { line ->
            val sep = line.indexOf('|')
            if (sep <= 0) return@mapNotNull null
            val size = line.substring(0, sep).trim().toLongOrNull() ?: 0L
            val fullPath = line.substring(sep + 1).trim()
            val fileName = fullPath.substringAfterLast('/')
            if (fileName.isBlank()) return@mapNotNull null
            val hint =
              when {
                fileName.lowercase(Locale.US).contains("vendor_dlkm") -> FlashPartition.VENDOR_DLKM
                fileName.lowercase(Locale.US).contains("mcupm") -> FlashPartition.MCUPM
                else -> null
              }
            BackupFileInfo(
              fileName = fileName,
              fullPath = fullPath,
              sizeBytes = size,
              partitionHint = hint,
            )
          }
          .sortedByDescending { it.fileName }
      Result.success(items)
    }

  suspend fun backupAndFlash(
    context: Context,
    partition: FlashPartition,
    slotTarget: FlashSlotTarget,
    source: FlashSource,
    createBackup: Boolean,
    deviceInfo: DeviceSlotInfo,
    onProgress: (FlashProgress) -> Unit = {},
    onLog: (String) -> Unit = {},
  ): FlashExecutionResult =
    withContext(Dispatchers.IO) {
      val logs = mutableListOf<String>()
      fun appendLog(line: String) {
        logs += line
        onLog(line)
      }

      val backupFiles = mutableListOf<String>()
      val flashedSlots = mutableListOf<String>()

      val nameError = FlashPartition.validateImageFilename(source.fileName, partition)
      if (nameError != null) {
        appendLog("ERROR: $nameError")
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = logs,
          errorTitle = "Unsupported file",
          errorDetail = nameError,
        )
      }

      if (source.sizeBytes <= 0L) {
        appendLog("ERROR: Selected image file is empty (0 bytes).")
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = logs,
          errorTitle = "Invalid image",
          errorDetail = "The selected image file is 0 bytes.",
        )
      }

      if (!deviceInfo.isRootAvailable) {
        appendLog("ERROR: Root access (su) is unavailable.")
        return@withContext FlashExecutionResult(
          success = false,
          partition = partition,
          slotTarget = slotTarget,
          flashedSlots = emptyList(),
          backupFiles = emptyList(),
          logs = logs,
          errorTitle = "Root required",
          errorDetail = "Root access (su) is required to access partition block devices (Magisk/KernelSU/APatch).",
        )
      }

      if (partition == FlashPartition.MCUPM) {
        appendLog("- Verifying mcupm image...")
        val mcupmCheckError = validateMcupmSource(context, source)
        if (mcupmCheckError != null) {
          appendLog("ERROR: $mcupmCheckError")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = emptyList(),
            backupFiles = emptyList(),
            logs = logs,
            errorTitle = "Invalid mcupm image",
            errorDetail = mcupmCheckError,
          )
        }
      }

      val targetSpecs =
        resolveTargetBlockSpecs(partition, slotTarget, deviceInfo).getOrElse { err ->
          appendLog("ERROR: ${err.message}")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = emptyList(),
            backupFiles = emptyList(),
            logs = logs,
            errorTitle = "Invalid slot target",
            errorDetail = err.message ?: "This partition and slot combination is not supported.",
          )
        }

      appendLog("- Preparing image: ${source.fileName} (${Formatters.formatFileSize(source.sizeBytes)})")
      val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

      if (createBackup) {
        val mkdirRes = runShell("su", "-c", "mkdir -p '$BACKUP_DIR_PATH'")
        if (mkdirRes.exitCode != 0) {
          appendLog("ERROR: Failed to create backup directory $BACKUP_DIR_PATH: ${mkdirRes.stderr}")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = emptyList(),
            backupFiles = backupFiles,
            logs = logs,
            errorTitle = "Backup failed",
            errorDetail = "Failed to create backup directory at $BACKUP_DIR_PATH.",
          )
        }
      }

      for (spec in targetSpecs) {
        appendLog("- Checking ${spec.slotLabel} (${spec.resolvedBlockPath})...")
        onProgress(
          FlashProgress(
            stage = "Checking ${spec.slotLabel}",
            detail = spec.resolvedBlockPath,
            fraction = null,
          ),
        )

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
          appendLog("ERROR: Block device ${spec.resolvedBlockPath} not found.")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = flashedSlots,
            backupFiles = backupFiles,
            logs = logs,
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
        if (blockSize > 0L && source.sizeBytes > blockSize) {
          appendLog("ERROR: Image size (${source.sizeBytes} B) exceeds ${spec.partitionNodeName} capacity ($blockSize B).")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = flashedSlots,
            backupFiles = backupFiles,
            logs = logs,
            errorTitle = "Image too large",
            errorDetail =
              "Image size (${Formatters.formatFileSize(source.sizeBytes)}) exceeds partition ${spec.partitionNodeName} capacity (${Formatters.formatFileSize(blockSize)}).",
          )
        }

        if (createBackup) {
          val backupPath = "$BACKUP_DIR_PATH/${spec.partitionNodeName}_backup_$timestamp.img"
          appendLog("- Backing up ${spec.slotLabel} -> $backupPath")
          val backupRes =
            runBackupWithProgress(
              blockPath = spec.resolvedBlockPath,
              backupPath = backupPath,
              expectedBytes = blockSize,
              slotLabel = spec.slotLabel,
              onProgress = onProgress,
            )
          if (backupRes.exitCode != 0) {
            appendLog("ERROR: Backup failed: ${backupRes.stderr.ifBlank { backupRes.stdout }}")
            return@withContext FlashExecutionResult(
              success = false,
              partition = partition,
              slotTarget = slotTarget,
              flashedSlots = flashedSlots,
              backupFiles = backupFiles,
              logs = logs,
              errorTitle = "Backup failed",
              errorDetail =
                "Failed to back up ${spec.slotLabel}: ${backupRes.stderr.ifBlank { "exit code ${backupRes.exitCode}" }}",
            )
          }
          backupFiles += backupPath
          appendLog("  Backup saved: $backupPath")
        }

        appendLog("- Flashing ${spec.slotLabel} (${spec.resolvedBlockPath})...")
        val flashRes =
          when (source) {
            is FlashSource.Bytes ->
              streamInputToBlock(
                inputFactory = { source.bytes.inputStream() },
                totalBytes = source.sizeBytes,
                blockPath = spec.resolvedBlockPath,
                slotLabel = spec.slotLabel,
                onProgress = onProgress,
              )
            is FlashSource.SafUri ->
              streamInputToBlock(
                inputFactory = {
                  SafFileIo.openInputStream(context, source.uri)
                    ?: error("Unable to open ${source.fileName} stream.")
                },
                totalBytes = source.sizeBytes,
                blockPath = spec.resolvedBlockPath,
                slotLabel = spec.slotLabel,
                onProgress = onProgress,
              )
            is FlashSource.DeviceFile ->
              flashFromDevicePath(
                deviceFilePath = source.path,
                totalBytes = source.sizeBytes,
                blockPath = spec.resolvedBlockPath,
                slotLabel = spec.slotLabel,
                onProgress = onProgress,
              )
          }

        if (flashRes.exitCode != 0) {
          val rawMsg = flashRes.stderr.ifBlank { flashRes.stdout }
          val extraHint =
            if (partition == FlashPartition.VENDOR_DLKM &&
              (rawMsg.contains("Read-only", ignoreCase = true) || rawMsg.contains("Operation not permitted", ignoreCase = true))
            ) {
              "\nHint: vendor_dlkm may be locked by a mounted dynamic dm-linear device while Android is booted."
            } else {
              ""
            }
          appendLog("ERROR: Flash failed on ${spec.slotLabel}: $rawMsg$extraHint")
          return@withContext FlashExecutionResult(
            success = false,
            partition = partition,
            slotTarget = slotTarget,
            flashedSlots = flashedSlots,
            backupFiles = backupFiles,
            logs = logs,
            errorTitle = "Flash failed",
            errorDetail =
              "Failed to write to ${spec.resolvedBlockPath}: ${rawMsg.ifBlank { "exit code ${flashRes.exitCode}" }}$extraHint",
          )
        }
        flashedSlots += spec.slotLabel
        appendLog("  Flashed ${spec.slotLabel} successfully")
      }

      appendLog("- Done!")
      FlashExecutionResult(
        success = true,
        partition = partition,
        slotTarget = slotTarget,
        flashedSlots = flashedSlots,
        backupFiles = backupFiles,
        logs = logs,
      )
    }

  private fun validateMcupmSource(context: Context, source: FlashSource): String? {
    if (source.sizeBytes < 4096L || source.sizeBytes > 8L * 1024L * 1024L) {
      return "Unexpected mcupm image size (${Formatters.formatFileSize(source.sizeBytes)})."
    }
    val bytes =
      when (source) {
        is FlashSource.Bytes -> source.bytes
        is FlashSource.SafUri ->
          runCatching {
            SafFileIo.openInputStream(context, source.uri)?.use { it.readBytes() }
          }.getOrNull() ?: return "Unable to read ${source.fileName} for verification."
        is FlashSource.DeviceFile -> {
          val res = runShellBinary("su", "-c", "cat \"${source.path}\"")
          if (res.exitCode != 0) return "Unable to read ${source.fileName} for verification."
          res.stdoutBytes
        }
      }
    return when (val parsed = McupmParser.parse(source.fileName, bytes)) {
      is ParseResult.Success -> null
      is ParseResult.Error -> "${parsed.title}: ${parsed.detail}"
    }
  }

  private fun runBackupWithProgress(
    blockPath: String,
    backupPath: String,
    expectedBytes: Long,
    slotLabel: String,
    onProgress: (FlashProgress) -> Unit,
  ): ShellResult {
    onProgress(
      FlashProgress(
        stage = "Backing up $slotLabel",
        detail = backupPath.substringAfterLast('/'),
        fraction = if (expectedBytes > 0L) 0f else null,
      ),
    )

    val script =
      """
      rm -f "$backupPath"
      dd if="$blockPath" of="$backupPath" bs=65536 2>"$backupPath.err" &
      DD_PID=$!
      while kill -0 ${'$'}DD_PID 2>/dev/null; do
        SZ=$(wc -c < "$backupPath" 2>/dev/null || echo 0)
        echo "PROG:${'$'}SZ"
        sleep 0.25
      done
      wait ${'$'}DD_PID
      RC=${'$'}?
      if [ -f "$backupPath.err" ]; then
        cat "$backupPath.err" >&2
        rm -f "$backupPath.err"
      fi
      sync
      exit ${'$'}RC
      """.trimIndent()

    return try {
      val process = ProcessBuilder("su", "-c", script).start()
      val stdoutLines = mutableListOf<String>()
      process.inputStream.bufferedReader().useLines { lines ->
        lines.forEach { line ->
          if (line.startsWith("PROG:")) {
            val written = line.removePrefix("PROG:").trim().toLongOrNull() ?: 0L
            val fraction =
              if (expectedBytes > 0L) (written.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f)
              else null
            val detail =
              if (expectedBytes > 0L) {
                "${Formatters.formatFileSize(written)} / ${Formatters.formatFileSize(expectedBytes)}"
              } else {
                Formatters.formatFileSize(written)
              }
            onProgress(
              FlashProgress(
                stage = "Backing up $slotLabel",
                detail = detail,
                fraction = fraction,
              ),
            )
          } else {
            stdoutLines += line
          }
        }
      }
      val stderr = process.errorStream.bufferedReader().use { it.readText() }
      val exitCode = process.waitFor()
      ShellResult(exitCode = exitCode, stdout = stdoutLines.joinToString("\n"), stderr = stderr)
    } catch (t: Throwable) {
      ShellResult(exitCode = -1, stdout = "", stderr = t.message ?: "Backup error")
    }
  }

  private fun streamInputToBlock(
    inputFactory: () -> InputStream,
    totalBytes: Long,
    blockPath: String,
    slotLabel: String,
    onProgress: (FlashProgress) -> Unit,
  ): ShellResult {
    onProgress(
      FlashProgress(
        stage = "Flashing $slotLabel",
        detail = "0 B / ${Formatters.formatFileSize(totalBytes)}",
        fraction = 0f,
      ),
    )

    val flashCmd =
      """
      RO=$(blockdev --getro "$blockPath" 2>/dev/null || echo 0)
      if [ "${'$'}RO" = "1" ]; then
        blockdev --setrw "$blockPath" 2>/dev/null || true
      fi
      dd of="$blockPath" bs=65536 conv=fsync && sync
      """.trimIndent()

    return try {
      val process = ProcessBuilder("su", "-c", flashCmd).start()
      val buf = ByteArray(CHUNK_BYTES)
      var written = 0L
      var lastReported = 0L

      process.outputStream.use { out ->
        BufferedInputStream(inputFactory(), CHUNK_BYTES).use { input ->
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            out.write(buf, 0, read)
            written += read
            if (written == totalBytes || written - lastReported >= 256 * 1024 || totalBytes <= 256 * 1024) {
              lastReported = written
              val frac =
                if (totalBytes > 0L) (written.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                else null
              onProgress(
                FlashProgress(
                  stage = "Flashing $slotLabel",
                  detail = "${Formatters.formatFileSize(written)} / ${Formatters.formatFileSize(totalBytes)}",
                  fraction = frac,
                ),
              )
            }
          }
        }
        out.flush()
      }

      val stdout = process.inputStream.bufferedReader().use { it.readText() }
      val stderr = process.errorStream.bufferedReader().use { it.readText() }
      val exitCode = process.waitFor()
      ShellResult(exitCode = exitCode, stdout = stdout, stderr = stderr)
    } catch (t: Throwable) {
      ShellResult(exitCode = -1, stdout = "", stderr = t.message ?: "Flash stream error")
    }
  }

  private fun flashFromDevicePath(
    deviceFilePath: String,
    totalBytes: Long,
    blockPath: String,
    slotLabel: String,
    onProgress: (FlashProgress) -> Unit,
  ): ShellResult {
    onProgress(
      FlashProgress(
        stage = "Restoring $slotLabel",
        detail = "${deviceFilePath.substringAfterLast('/')} (${Formatters.formatFileSize(totalBytes)})",
        fraction = null,
      ),
    )

    val flashCmd =
      """
      RO=$(blockdev --getro "$blockPath" 2>/dev/null || echo 0)
      if [ "${'$'}RO" = "1" ]; then
        blockdev --setrw "$blockPath" 2>/dev/null || true
      fi
      dd if="$deviceFilePath" of="$blockPath" bs=65536 conv=fsync && sync
      """.trimIndent()
    return runShell("su", "-c", flashCmd)
  }

  private val androidRuntimeEnvKeys =
    listOf(
      "ANDROID_ROOT",
      "ANDROID_ASSETS",
      "ANDROID_DATA",
      "ANDROID_STORAGE",
      "ANDROID_RUNTIME_ROOT",
      "ANDROID_ART_ROOT",
      "ANDROID_I18N_ROOT",
      "ANDROID_TZDATA_ROOT",
      "EXTERNAL_STORAGE",
      "BOOTCLASSPATH",
      "DEX2OATBOOTCLASSPATH",
      "SYSTEMSERVERCLASSPATH",
    )

  internal fun buildGracefulRebootScript(
    target: RebootTarget,
    env: Map<String, String> = System.getenv(),
  ): String {
    val envExports =
      androidRuntimeEnvKeys.mapNotNull { key ->
        val rawVal = env[key]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val escaped = rawVal.replace("'", "'\"'\"'")
        "export $key='$escaped'"
      }.joinToString("\n")

    val svcArgs =
      if (target.rebootReason != null) "power reboot ${target.rebootReason}" else "power reboot"
    val rawRebootCmd =
      if (target.rebootReason != null) "/system/bin/reboot ${target.rebootReason}" else "/system/bin/reboot"

    val systemIntentFallback =
      if (target == RebootTarget.SYSTEM) {
        """
        AM_OUT=$(/system/bin/am start -a android.intent.action.REBOOT --ez android.intent.extra.KEY_CONFIRM false 2>&1)
        AM_RC=${'$'}?
        if [ "${'$'}AM_RC" -eq 0 ] && ! echo "${'$'}AM_OUT" | grep -qiE 'error|exception|unable|denied|permission|security'; then
          exit 0
        fi
        """.trimIndent()
      } else {
        ""
      }

    return buildString {
      appendLine("unset LD_PRELOAD LD_LIBRARY_PATH CLASSPATH")
      appendLine("export PATH=/system/bin:/system/xbin:/vendor/bin:/product/bin:/apex/com.android.art/bin:/apex/com.android.runtime/bin:\"\$PATH\"")
      if (envExports.isNotBlank()) {
        appendLine(envExports)
      }
      appendLine(
        """
        if [ -z "${'$'}BOOTCLASSPATH" ] || [ -z "${'$'}ANDROID_ART_ROOT" ]; then
          if [ -r /init.environ.rc ]; then
            while IFS= read -r line; do
              case "${'$'}line" in
                *"export "*)
                  kv="${'$'}{line#*export }"
                  k="${'$'}{kv%% *}"
                  v="${'$'}{kv#* }"
                  case "${'$'}k" in
                    BOOTCLASSPATH|SYSTEMSERVERCLASSPATH|DEX2OATBOOTCLASSPATH|ANDROID_*|EXTERNAL_STORAGE)
                      [ -n "${'$'}k" ] && [ -n "${'$'}v" ] && export "${'$'}k=${'$'}v"
                      ;;
                  esac
                  ;;
              esac
            done < /init.environ.rc
          fi
        fi
        sync
        if /system/bin/svc $svcArgs; then
          exit 0
        fi
        """.trimIndent(),
      )
      if (systemIntentFallback.isNotEmpty()) {
        appendLine(systemIntentFallback)
      }
      append(rawRebootCmd)
    }
  }

  suspend fun rebootDevice(target: RebootTarget = RebootTarget.SYSTEM): Result<Unit> =
    withContext(Dispatchers.IO) {
      val script = buildGracefulRebootScript(target)
      val res = runShell("su", "-c", script)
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

  private data class ShellBinaryResult(
    val exitCode: Int,
    val stdoutBytes: ByteArray,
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

  private fun runShellBinary(vararg command: String): ShellBinaryResult {
    return try {
      val process = ProcessBuilder(*command).start()
      val stdoutBytes = process.inputStream.use { it.readBytes() }
      val stderr = process.errorStream.bufferedReader().use { it.readText() }
      val exitCode = process.waitFor()
      ShellBinaryResult(exitCode = exitCode, stdoutBytes = stdoutBytes, stderr = stderr)
    } catch (t: Throwable) {
      ShellBinaryResult(
        exitCode = -1,
        stdoutBytes = ByteArray(0),
        stderr = t.message ?: "Shell execution error",
      )
    }
  }
}
