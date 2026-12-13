package org.forestnav.app

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

object ProgressRun {
    /**
     * [work] runs on a worker thread and may call `report` to change the text; [onDone] runs on the main thread
     * unless the screen has gone. The box blocks taps so the same job cannot be started twice. Throwable, not
     * Exception: running out of memory has to arrive as a message, not close the app.
     */
    fun <T> run(
        activity: Activity,
        title: String,
        firstMessage: String,
        work: (report: (String) -> Unit) -> T,
        onDone: (Result<T>) -> Unit,
    ) {
        val d = activity.resources.displayMetrics.density
        val text = TextView(activity).apply {
            this.text = firstMessage
            textSize = 15f
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = (20 * d).toInt()
            setPadding(pad, pad, pad, pad)
            addView(ProgressBar(activity).apply { isIndeterminate = true })
            addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = (16 * d).toInt()
            })
        }
        val dialog = AlertDialog.Builder(activity).setTitle(title).setView(row).setCancelable(false).create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
        val report: (String) -> Unit = { msg ->
            android.util.Log.i("ProgressRun", "$title: $msg")
            activity.runOnUiThread { if (dialog.isShowing) text.text = msg }
        }
        Thread {
            val result = try {
                Result.success(work(report))
            } catch (t: Throwable) {
                android.util.Log.e("ProgressRun", "$title failed", t)
                Result.failure(t)
            }
            activity.runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                if (!activity.isFinishing && !activity.isDestroyed) onDone(result)
            }
        }.start()
    }
}
