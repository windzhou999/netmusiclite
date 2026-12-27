package com.netmusiclite

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.netmusiclite.data.CrashLogger

class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = CrashLogger.pendingReport() ?: run { finish(); return }
        CrashLogger.step("CrashReportActivity.onCreate")
        val preview = runCatching { readPreview(report, 3000) }
            .getOrElse {
                com.netmusiclite.data.ReasonCode.append(
                    "崩溃日志读取失败：" + it.message, com.netmusiclite.data.ReasonCode.IO,
                )
            }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        root.addView(TextView(this).apply {
            text = "崩溃日志"
            setTextColor(Color.WHITE)
            textSize = 17f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)))
        root.addView(TextView(this).apply {
            text = "上次运行发生异常，完整日志可在下方复制。"
            setTextColor(Color.LTGRAY)
            textSize = 11f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)))
        val scroll = ScrollView(this).apply {
            addView(TextView(this@CrashReportActivity).apply {
                text = preview
                setTextColor(Color.WHITE)
                textSize = 10f
                typeface = android.graphics.Typeface.MONOSPACE
                setPadding(dp(4), dp(6), dp(4), dp(8))
            })
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        var copying = false
        val copy = Button(this).apply {
            text = "复制完整日志"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(35, 102, 190))
            setOnClickListener {
                if (copying) return@setOnClickListener
                copying = true
                isEnabled = false
                Thread {
                    val full = runCatching { report.readText() }
                        .getOrElse {
                            com.netmusiclite.data.ReasonCode.append(
                                "崩溃日志读取失败：" + it.message, com.netmusiclite.data.ReasonCode.IO,
                            )
                        }
                    runOnUiThread {
                        copying = false
                        isEnabled = true
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        if (clipboard == null) {
                            Toast.makeText(
                                this@CrashReportActivity,
                                com.netmusiclite.data.ReasonCode.append("复制失败", com.netmusiclite.data.ReasonCode.IO),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("WMusic 崩溃日志", full))
                            Toast.makeText(this@CrashReportActivity, "已复制完整日志", Toast.LENGTH_SHORT).show()
                        }
                    }
                }.start()
            }
        }
        val back = Button(this).apply {
            text = "返回"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(70, 74, 82))
            setOnClickListener { finish() }
        }
        buttons.addView(copy, LinearLayout.LayoutParams(0, dp(44), 1.6f).apply { rightMargin = dp(6) })
        buttons.addView(back, LinearLayout.LayoutParams(0, dp(44), 1f))
        root.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))

        setContentView(root)
        CrashLogger.markReportShown(report.name)
    }

     
    private fun readPreview(file: java.io.File, edge: Int): String {
        val text = file.readText()
        if (text.length <= edge * 2) return text
        return text.take(edge) +
            "\n\n……（中间省略 ${text.length - edge * 2} 字符，点下方按钮复制完整日志）……\n\n" +
            text.takeLast(edge)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
