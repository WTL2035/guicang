package io.github.wtl2035.guicang

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast

/**
 * 桌面图标入口：一个极简的关于页，包含作者与 GitHub 主页链接。
 */
class AboutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        Ui.applyEdgeToEdge(this, findViewById(R.id.root))

        findViewById<TextView>(R.id.version).text =
            getString(R.string.about_version, versionName())

        findViewById<View>(R.id.githubRow).setOnClickListener { openGitHub() }
    }

    private fun versionName(): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName
    }.getOrNull() ?: "1.0.0"

    private fun openGitHub() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val GITHUB_URL = "https://github.com/WTL2035"
    }
}
