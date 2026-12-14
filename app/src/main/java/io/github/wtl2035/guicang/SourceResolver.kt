package io.github.wtl2035.guicang

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * 按可靠性从高到低尝试识别"是谁把文件分享过来的"。
 * 识别失败时返回 SharedUnknown，保存流程不受影响。
 */
internal object SourceResolver {

    const val FALLBACK = "SharedUnknown"
    private val invalidChars = Regex("[^A-Za-z0-9._-]")

    fun resolve(activity: Activity, intent: Intent?): String {
        if (intent == null) return FALLBACK
        val own = activity.packageName
        val candidates = ArrayList<String?>()

        if (Build.VERSION.SDK_INT >= 34) {
            candidates.add(activity.launchedFromPackage)
        }
        candidates.add(activity.callingPackage)
        candidates.add(intent.getStringExtra(Intent.EXTRA_REFERRER_NAME))
        candidates.add(packageFromUri(referrerOf(intent)))
        candidates.add(packageFromUri(activity.referrer))
        candidates.add(intent.`package`)
        candidates.add(intent.component?.packageName)

        for (raw in candidates) {
            val pkg = normalize(raw) ?: continue
            if (pkg == own || pkg == "android" || pkg == "com.android.systemui") continue
            return pkg
        }
        return FALLBACK
    }

    private fun referrerOf(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_REFERRER, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_REFERRER)
        }

    private fun packageFromUri(uri: Uri?): String? {
        if (uri == null) return null
        if (uri.scheme == "android-app") {
            return uri.host?.takeIf { it.isNotBlank() }
        }
        return null
    }

    /**
     * 只接受像 Android 包名的值：ASCII 字母开头、至少含一个点、只保留安全字符。
     * 这样既过滤掉空值与系统壳，也保证它可以直接用作下载目录名。
     */
    private fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var value = raw.trim()
        if (value.contains("://")) {
            value = runCatching { Uri.parse(value).host }.getOrNull().orEmpty()
        }
        if (value.isEmpty()) return null
        value = value.replace(invalidChars, "_").trim('.')
        if (value.isEmpty() || value.length > 120) return null
        if (!value.first().isLetter() || !value.contains('.')) return null
        return value
    }
}
