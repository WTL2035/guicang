package io.github.wtl2035.guicang

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

/**
 * 单页保存界面：从创建到结束都停留在同一屏，
 * 每个文件的状态在原行内原地更新。
 */
class SaveActivity : Activity(), SaveEngine.Listener {

    private lateinit var root: View
    private lateinit var subtitle: TextView
    private lateinit var spinner: ProgressBar
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var action: TextView
    private lateinit var list: LinearLayout

    private val rowViews = ArrayList<Row>()
    private var engine: SaveEngine? = null
    private var saving = false
    private var sourcePackage = SourceResolver.FALLBACK

    private class Row(
        val dot: View,
        val meta: TextView,
        val state: TextView,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_save)

        root = findViewById(R.id.root)
        subtitle = findViewById(R.id.subtitle)
        spinner = findViewById(R.id.spinner)
        statusTitle = findViewById(R.id.statusTitle)
        statusDetail = findViewById(R.id.statusDetail)
        action = findViewById(R.id.action)
        list = findViewById(R.id.list)

        Ui.applyEdgeToEdge(this, root)

        val incoming = intent
        sourcePackage = SourceResolver.resolve(this, incoming)
        if (sourcePackage == SourceResolver.FALLBACK) {
            subtitle.setText(R.string.save_subtitle_unknown)
        } else {
            subtitle.text = getString(R.string.save_subtitle_known, sourcePackage)
        }

        val items = SharedFiles.collect(this, incoming)
        buildRows(items)

        action.setOnClickListener {
            if (saving) {
                cancelAndExit()
            } else {
                exit()
            }
        }

        if (items.isEmpty()) {
            saving = false
            spinner.visibility = View.GONE
            statusTitle.setText(R.string.summary_empty)
            statusDetail.visibility = View.GONE
            action.setText(R.string.action_done)
            return
        }

        saving = true
        action.setText(R.string.action_cancel)
        statusTitle.text = getString(R.string.status_saving_counter, 1, items.size)
        statusDetail.text = getString(R.string.status_current_file, items.first().displayName)

        SaveEngine(this, items, sourcePackage, this).also {
            engine = it
            it.start()
        }
    }

    private fun buildRows(items: List<SharedItem>) {
        val inflater = LayoutInflater.from(this)
        for (item in items) {
            val rowView = inflater.inflate(R.layout.item_file, list, false)
            val nameView = rowView.findViewById<TextView>(R.id.name)
            val metaView = rowView.findViewById<TextView>(R.id.meta)
            val stateView = rowView.findViewById<TextView>(R.id.state)
            nameView.text = item.displayName
            metaView.text = formatSize(item.size)
            stateView.setText(R.string.status_waiting)
            list.addView(rowView)
            rowViews.add(Row(rowView.findViewById(R.id.dot), metaView, stateView))
        }
    }

    override fun onFileStarted(index: Int, item: SharedItem) {
        if (!alive()) return
        rowViews.getOrNull(index)?.let { row ->
            row.dot.setBackgroundResource(R.drawable.dot_active)
            row.state.setText(R.string.status_in_progress)
            row.state.setTextColor(getColor(R.color.accent))
        }
        statusTitle.text = getString(R.string.status_saving_counter, index + 1, rowViews.size)
        statusDetail.text = getString(R.string.status_current_file, item.displayName)
    }

    override fun onFileSaved(index: Int, item: SharedItem, relativePath: String) {
        if (!alive()) return
        rowViews.getOrNull(index)?.let { row ->
            row.dot.setBackgroundResource(R.drawable.dot_saved)
            row.state.setText(R.string.status_saved)
            row.state.setTextColor(getColor(R.color.success))
            row.meta.text = getString(R.string.file_target, relativePath)
        }
    }

    override fun onFileFailed(index: Int, item: SharedItem, reason: String) {
        if (!alive()) return
        rowViews.getOrNull(index)?.let { row ->
            row.dot.setBackgroundResource(R.drawable.dot_error)
            row.state.text = getString(R.string.status_failed, reason)
            row.state.setTextColor(getColor(R.color.error))
        }
    }

    override fun onFinished(successCount: Int, failureCount: Int, cancelled: Boolean) {
        if (!alive()) return
        saving = false
        spinner.visibility = View.GONE
        action.setText(R.string.action_done)

        if (cancelled) {
            statusTitle.setText(R.string.summary_cancelled)
            statusDetail.visibility = View.GONE
            return
        }

        when {
            failureCount == 0 && successCount > 0 -> {
                statusTitle.text = getString(R.string.summary_success, successCount)
                statusDetail.visibility = View.VISIBLE
                statusDetail.text = getString(
                    R.string.summary_location,
                    "Download/$sourcePackage",
                )
            }

            successCount == 0 -> {
                statusTitle.setText(R.string.summary_failed)
                statusDetail.visibility = View.GONE
            }

            else -> {
                statusTitle.text = getString(
                    R.string.summary_partial,
                    successCount,
                    failureCount,
                )
                statusDetail.visibility = View.GONE
            }
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (saving) {
            cancelAndExit()
        } else {
            exit()
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            engine?.cancel()
        }
        super.onDestroy()
    }

    private fun cancelAndExit() {
        saving = false
        engine?.cancel()
        exit()
    }

    private fun exit() {
        finishAffinity()
    }

    private fun alive(): Boolean = !isFinishing && !isDestroyed

    private fun formatSize(bytes: Long): String {
        if (bytes < 0) return getString(R.string.file_size_unknown)
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
