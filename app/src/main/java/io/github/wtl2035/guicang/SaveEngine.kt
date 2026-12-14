package io.github.wtl2035.guicang

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.FileNotFoundException
import java.io.IOException

/**
 * 顺序保存一批共享文件到 Download/<来源包名>/。
 * 全程使用 MediaStore 的 Downloads 集合 + RELATIVE_PATH + IS_PENDING，
 * 因此不需要任何存储权限，也不会与其它 App 的文件发生覆盖。
 */
internal class SaveEngine(
    context: Context,
    private val items: List<SharedItem>,
    private val sourcePackage: String,
    private val listener: Listener,
) {

    interface Listener {
        fun onFileStarted(index: Int, item: SharedItem)
        fun onFileSaved(index: Int, item: SharedItem, relativePath: String)
        fun onFileFailed(index: Int, item: SharedItem, reason: String)
        fun onFinished(successCount: Int, failureCount: Int, cancelled: Boolean)
    }

    private class SaveCancelled : Exception()

    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())
    private val thread = Thread({ run() }, "guicang-save")

    @Volatile
    private var cancelled = false

    @Volatile
    private var pendingTarget: Uri? = null

    fun start() {
        thread.start()
    }

    fun cancel() {
        cancelled = true
        pendingTarget?.let { target -> runCatching { resolver.delete(target, null, null) } }
        thread.interrupt()
    }

    private fun run() {
        val folder = sourcePackage
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$folder/"
        val existingNames = queryExistingNames(relativePath)
        var success = 0
        var failure = 0

        for ((index, item) in items.withIndex()) {
            if (cancelled) break
            post { listener.onFileStarted(index, item) }
            try {
                val name = uniqueName(item.displayName, existingNames)
                save(item, relativePath, name)
                existingNames.add(name.lowercase())
                success++
                post { listener.onFileSaved(index, item, "Download/$folder/$name") }
            } catch (cancelledError: SaveCancelled) {
                break
            } catch (error: Exception) {
                failure++
                post { listener.onFileFailed(index, item, describe(error)) }
            }
        }

        val wasCancelled = cancelled
        post { listener.onFinished(success, failure, wasCancelled) }
    }

    private fun save(item: SharedItem, relativePath: String, name: String) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException(appContext.getString(R.string.reason_no_target))

        pendingTarget = target
        try {
            copyStream(item.uri, target)
            if (cancelled) throw SaveCancelled()
            resolver.update(
                target,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (error: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw error
        } finally {
            pendingTarget = null
        }
    }

    private fun copyStream(source: Uri, target: Uri) {
        val input = resolver.openInputStream(source)
            ?: throw FileNotFoundException(appContext.getString(R.string.reason_no_stream))
        input.use { sourceStream ->
            val output = resolver.openOutputStream(target)
                ?: throw IOException(appContext.getString(R.string.reason_no_target_stream))
            output.use { targetStream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (cancelled) throw SaveCancelled()
                    val read = sourceStream.read(buffer)
                    if (read < 0) break
                    targetStream.write(buffer, 0, read)
                }
                targetStream.flush()
            }
        }
    }

    private fun uniqueName(rawName: String, existingNames: MutableSet<String>): String {
        val safeName = sanitize(rawName)
        val (base, extension) = splitExtension(safeName)
        var candidate = safeName
        var index = 1
        while (candidate.lowercase() in existingNames) {
            candidate = "$base ($index)$extension"
            index++
        }
        return candidate
    }

    private fun sanitize(rawName: String): String {
        var name = rawName
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
        if (name.isEmpty() || name == "." || name == "..") {
            name = "shared_file"
        }
        if (name.length > 180) {
            val (base, extension) = splitExtension(name)
            val keep = (180 - extension.length).coerceAtLeast(1)
            name = base.take(keep) + extension
        }
        return name
    }

    private fun splitExtension(name: String): Pair<String, String> {
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && dot < name.length - 1) {
            name.substring(0, dot) to name.substring(dot)
        } else {
            name to ""
        }
    }

    /**
     * 无存储权限时，这里能看到的是本 App 自己写入过的文件；
     * 用它来避免本 App 内部重名覆盖。不同 App 写入的同名文件由 MediaStore 各自保存，互不覆盖。
     */
    private fun queryExistingNames(relativePath: String): MutableSet<String> {
        val names = HashSet<String>()
        val normalized = relativePath.trimEnd('/')
        runCatching {
            val projection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH,
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(normalized, "$normalized/"),
                null,
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val pathIndex = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                if (nameIndex < 0 || pathIndex < 0) return@use
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathIndex)?.trimEnd('/')
                    if (path == normalized) {
                        cursor.getString(nameIndex)?.let { names.add(it.lowercase()) }
                    }
                }
            }
        }
        return names
    }

    private fun describe(error: Throwable): String = when (error) {
        is SecurityException -> appContext.getString(R.string.reason_permission)
        is FileNotFoundException -> appContext.getString(R.string.reason_source_missing)
        is IOException -> {
            val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
            if (detail == null) {
                appContext.getString(R.string.reason_io_plain)
            } else {
                appContext.getString(R.string.reason_io, detail)
            }
        }
        else -> error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.reason_unknown)
    }

    private fun post(block: () -> Unit) {
        mainHandler.post(block)
    }
}
