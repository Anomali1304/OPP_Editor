package opp.editor.mt6789.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LoadedSafFile(
  val displayName: String,
  val bytes: ByteArray,
)

data class SafFileMetadata(
  val displayName: String,
  val sizeBytes: Long,
)

object SafFileIo {

  suspend fun readUri(
    context: Context,
    uri: Uri,
    fallbackName: String,
  ): Result<LoadedSafFile> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(context, uri) ?: fallbackName
        val bytes =
          resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected file stream.")
        LoadedSafFile(displayName = displayName, bytes = bytes)
      }
    }

  suspend fun readFileMetadata(
    context: Context,
    uri: Uri,
    fallbackName: String,
  ): Result<SafFileMetadata> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        var displayName = fallbackName
        var sizeBytes = -1L

        resolver.query(
          uri,
          arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0) {
              cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
              sizeBytes = cursor.getLong(sizeIdx)
            }
          }
        }

        if (sizeBytes < 0L) {
          sizeBytes =
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }
        if (sizeBytes < 0L) {
          sizeBytes =
            resolver.openInputStream(uri)?.use { stream ->
              val buf = ByteArray(16 * 1024)
              var total = 0L
              while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
              }
              total
            } ?: error("Unable to open selected file.")
        }

        SafFileMetadata(displayName = displayName, sizeBytes = sizeBytes)
      }
    }

  fun openInputStream(context: Context, uri: Uri): InputStream? =
    context.contentResolver.openInputStream(uri)

  suspend fun writeUri(
    context: Context,
    uri: Uri,
    bytes: ByteArray,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        resolver.openOutputStream(uri, "wt")?.use { stream ->
          stream.write(bytes)
          stream.flush()
        } ?: error("Unable to open output stream for export.")
        resolveDisplayName(context, uri) ?: "exported binary"
      }
    }

  private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(
          uri,
          arrayOf(OpenableColumns.DISPLAY_NAME),
          null,
          null,
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else {
            null
          }
        }
      }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
  }
}
