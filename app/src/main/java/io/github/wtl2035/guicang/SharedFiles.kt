package io.github.wtl2035.guicang

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns

data class SharedItem(
    val uri: Uri,
    val displayName: String,
    val size: Long,
    val mimeType: String,
)

internal object SharedFiles {

    fun collect(context: Context, intent: Intent?): List<SharedItem> {
        if (intent == null) return emptyList()
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(singleUri(intent))
            Intent.ACTION_SEND_MULTIPLE -> multipleUris(intent)
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            else -> emptyList()
        }

        val seen = HashSet<String>()
        val result = ArrayList<SharedItem>(uris.size)
        for (uri in uris) {
            if (uri.scheme.isNullOrBlank()) continue
            if (!seen.add(uri.toString())) continue
            result.add(toItem(context, intent, uri))
        }
        return result
    }

    private fun singleUri(intent: Intent): Uri? {
        parcelableUri(intent)?.let { return it }
        intent.clipData?.let { clip ->
            if (clip.itemCount > 0) return clip.getItemAt(0).uri
        }
        return intent.data
    }

    private fun multipleUris(intent: Intent): List<Uri> {
        val result = ArrayList<Uri>()
        parcelableUriList(intent)?.filterNotNull()?.let { result.addAll(it) }
        if (result.isEmpty()) {
            intent.clipData?.let { clip ->
                for (index in 0 until clip.itemCount) {
                    clip.getItemAt(index).uri?.let { result.add(it) }
                }
            }
        }
        return result
    }

    private fun parcelableUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private fun parcelableUriList(intent: Intent): ArrayList<Uri>? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }

    private fun toItem(context: Context, intent: Intent, uri: Uri): SharedItem {
        var name: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        name = cursor.getString(nameIndex)
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        size = cursor.getLong(sizeIndex)
                    }
                }
            }
        }

        val fallbackName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
            ?: "shared_file"

        val declared = intent.type?.takeIf { it.isNotBlank() && it != "*/*" }
        val resolved = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }

        return SharedItem(
            uri = uri,
            displayName = name?.takeIf { it.isNotBlank() } ?: fallbackName,
            size = size,
            mimeType = declared ?: resolved ?: "application/octet-stream",
        )
    }
}
