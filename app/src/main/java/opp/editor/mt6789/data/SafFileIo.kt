package opp.editor.mt6789.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LoadedSafFile(
  val displayName: String,
  val bytes: ByteArray,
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
