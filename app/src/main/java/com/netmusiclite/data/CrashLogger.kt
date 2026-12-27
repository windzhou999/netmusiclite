package com.netmusiclite.data

import android.app.ActivityManager
import android.content.ContentValues
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object CrashLogger {

    private const val TAG = "CrashLogger"
    private const val DIR = "crash"
    private const val CRUMB_FILE = "breadcrumbs.txt"
    private const val CRUMB_PREV_FILE = "breadcrumbs.prev.txt"

     
    private const val DOWNLOADS_URI = "content://media/external/downloads"

     
    private const val MAX_KEEP = 30
    private const val MAX_CRUMBS = 120
    private const val MAX_CRUMB_CHARS = 12_000
    private const val MAX_CRUMB_FILE_BYTES = 64 * 1024
    private const val MAX_THREADS = 48
    private const val MAX_FRAMES = 40
    private const val MAX_TRACE_BYTES = 128 * 1024
    private const val MAX_EXPORTED_REPORT_BYTES = 512 * 1024
    private const val FIRST_RUN_LOOKBACK_MS = 24L * 60L * 60L * 1000L

    private const val PREFS = "ncm_crash"
    private const val KEY_EXPORTED = "exported"
    private const val KEY_EXIT_SEEN = "exit_seen"
    private const val KEY_LAST_SEEN = "last_seen_ms"
    private const val KEY_PREV_SIGNATURE = "prev_signature"
    private const val KEY_PENDING_REPORT = "pending_report"

    private const val WATCHDOG_WARMUP_MS = 15_000L
    private const val WATCHDOG_POLL_MS = 2_000L
    private const val WATCHDOG_TIMEOUT_MS = 6_000L
    private const val WATCHDOG_COOLDOWN_MS = 60_000L

    private var app: Context? = null
    private val recordLock = Any()
    private val exportLock = Any()
    private val crumbLock = Any()
    private val prefsLock = Any()
    private val crumbs = ArrayDeque<String>()
    @Volatile private var crumbsPrepared = false
    @Volatile private var prevCrumbText = ""
    @Volatile private var prevCrumbPid: Int? = null
    @Volatile private var prevCrumbAt = 0L
    @Volatile private var crumbTrimScheduled = false

    

    private val ioPool = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "crash-io").apply { isDaemon = true }
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

     
    fun init(context: Context) {
        val ctx = context.applicationContext
        app = ctx
        // 只登记内存里的会话起点，不在这里做任何文件 IO（启动首帧预算紧张）
        synchronized(crumbLock) {
            crumbs.clear()
            crumbs.addLast("${clock()} ===== 会话开始 pid=${android.os.Process.myPid()} =====")
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(ctx, thread, error) }
                .onFailure { Log.e(TAG, "崩溃报告写入失败", it) }
            // 交回原 handler：系统/ROM 的崩溃处理与弹窗行为与改动前完全一致
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                // previous 为 null 时（少数由 native 侧创建的线程）按系统原语义结束进程
                runCatching {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
            }
        }
        runCatching { startWatchdog(ctx) }
        runCatching {
            ioPool.execute {
                // 顺序不能换：先旋转/读取上一次面包屑，退出原因报告才拿得到上次现场
                runCatching { prepareCrumbs(ctx) }
                    .onFailure { Log.w(TAG, "面包屑初始化失败", it) }
                val exitReported = runCatching { captureExitReasons(ctx) }
                    .onFailure { Log.w(TAG, "退出原因读取失败", it) }
                    .getOrDefault(0)
                runCatching { maybeExportPrevSession(ctx, exitReported > 0) }
                    .onFailure { Log.w(TAG, "上次会话快照导出失败", it) }
                runCatching { exportPending(ctx) }
                    .onFailure { Log.w(TAG, "补导出失败", it) }
                runCatching { trimAppExternal(ctx) }
            }
        }
        Log.i(TAG, "uncaught handler armed → ${File(ctx.filesDir, DIR).absolutePath} + Download")
    }

     
    fun step(message: String) {
        runCatching {
            val ctx = app ?: return
            // 上一次会话的面包屑先旋转到 prev；只有首次调用会真正做
            prepareCrumbs(ctx)
            val line = "${clock()} [${Thread.currentThread().name}] ${message.take(300)}"
            synchronized(crumbLock) {
                crumbs.addLast(line)
                while (crumbs.size > MAX_CRUMBS) crumbs.removeFirst()
                
                //   任何收尾机会，只写内存或延迟落盘等于丢掉最关键的那条导航记录。
                //   单行 append 很小，且只发生在主题/导航/生命周期等用户操作上，不在每帧路径。
                File(dir(ctx), CRUMB_FILE).appendText("$line\n")
            }
            maybeTrimCrumbFile(ctx)
        }
    }

     
    fun logs(): List<File> = app?.let { reportFiles(it) } ?: emptyList()

    

    fun exportAll(ctx: Context): Int {
        val all = reportFiles(ctx)
        var done = 0
        for (file in all) {
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            if (export(ctx, "WMusic-${file.name}", text)) {
                markExported(ctx, file.name)
                done++
            }
        }
        return done
    }

     
    fun pendingReport(): File? {
        val ctx = app ?: return null
        val name = synchronized(prefsLock) { prefs(ctx).getString(KEY_PENDING_REPORT, null) } ?: return null
        if (name != File(name).name || !name.endsWith(".txt")) return null
        return File(dir(ctx), name).takeIf { it.isFile }
    }

    fun markReportShown(name: String) {
        val ctx = app ?: return
        synchronized(prefsLock) {
            val p = prefs(ctx)
            if (p.getString(KEY_PENDING_REPORT, null) == name) {
                p.edit().remove(KEY_PENDING_REPORT).commit()
            }
        }
    }

    // ── Java 崩溃 ────────────────────────────────────────────────────────────

    private fun record(ctx: Context, thread: Thread, error: Throwable) {
        synchronized(recordLock) {
            val now = System.currentTimeMillis()
            val stamp = stamp(now)
            val oom = error is OutOfMemoryError
            val text = runCatching {
                if (oom) buildOomReport(ctx, thread, error, now)
                else buildCrashReport(ctx, thread, error, now)
            }.getOrElse { e ->
                buildString {
                    appendLine("===== WMusic 崩溃报告（报告构建二次失败）=====")
                    appendLine("时间: ${dateTime(now)}")
                    appendLine("原异常: ${error.javaClass.name}: ${error.message}")
                    appendLine("构建失败: ${e.javaClass.name}: ${e.message}")
                }
            }
            
            //   退出报告里就只剩「java.lang.IllegalArgumentException」这一句，看不出任何
            //   信息（真实案例：下载管理页两次崩溃都无法定位）。message + 文件名:行号
            //   是崩溃路径上唯一允许做的轻量格式化（不做大对象、不碰网络/UI）。
            markAbnormal("java crash", "${thread.name}: ${error.javaClass.name}${originOf(error)}")
            BootGuard.noteCrashStyle(ctx)
            flushCrumbsSync(ctx)
            writeAndExport(ctx, "crash-$stamp.txt", "WMusic-crash-$stamp.txt", text)
            trim(dir(ctx))
        }
    }

    private fun buildCrashReport(ctx: Context, thread: Thread, error: Throwable, now: Long): String =
        buildString {
            append(buildFullHeader(ctx, "崩溃报告", now))
            appendLine("线程: ${thread.name} (id=${thread.id}) ${if (thread === Looper.getMainLooper().thread) "[主线程]" else ""}")
            appendLine()
            appendThrowableChain(this, error)
            appendLine()
            appendCrumbs(this)
            appendAllThreads(this)
            appendLine("===== 结束 =====")
        }

     
    private fun buildOomReport(ctx: Context, thread: Thread, error: Throwable, now: Long): String =
        buildString {
            append(buildMinimalHeader(ctx, "OOM 崩溃报告", now))
            appendLine("线程: ${thread.name} (id=${thread.id})")
            appendLine()
            appendLine("----- 异常（仅前 12 帧，避免二次分配）-----")
            appendLine("${error.javaClass.name}: ${error.message}")
            error.stackTrace.take(12).forEach { appendLine("    at $it") }
            appendLine()
            appendCrumbs(this, synchronized(crumbLock) { crumbs.toList().takeLast(30).joinToString("\n") })
            appendLine("===== 结束 =====")
        }

    private fun appendThrowableChain(out: StringBuilder, error: Throwable) {
        out.appendLine("----- 异常 -----")
        appendThrowable(out, error)
        var cause = error.cause
        var depth = 0
        while (cause != null && depth < 5) {
            out.appendLine()
            out.appendLine("----- Caused by #${++depth} -----")
            appendThrowable(out, cause)
            cause = cause.cause
        }
    }

    private fun appendThrowable(out: StringBuilder, t: Throwable, maxFrames: Int = 80) {
        out.appendLine("${t.javaClass.name}: ${t.message}")
        val frames = t.stackTrace
        frames.take(maxFrames).forEach { out.appendLine("    at $it") }
        if (frames.size > maxFrames) out.appendLine("    ...(${frames.size - maxFrames} more)")
    }

    

    private fun originOf(error: Throwable): String {
        val msg = error.message?.replace('\n', ' ')?.replace('\r', ' ')?.trim()
            ?.take(100)?.takeIf { it.isNotEmpty() }
        val frame = error.stackTrace.firstOrNull { it.className.startsWith("com.netmusiclite") }
            ?: error.stackTrace.firstOrNull()
        val at = frame?.let { "${it.fileName ?: it.className}:${it.lineNumber}" } ?: "?"
        return if (msg == null) " @ $at" else ": $msg @ $at"
    }

    

    private fun crashSummaryFor(ctx: Context, exitAt: Long, maxLines: Int = 48): String? {
        val file = nearestCrashFile(ctx, exitAt) ?: return null
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        if (text.isBlank()) return null
        val body = text.lineSequence().take(maxLines).joinToString("\n")
        return "来源: ${file.name}\n$body" +
            if (text.lineSequence().count() > maxLines) "\n...(仅摘录前 $maxLines 行，完整内容见该文件)" else ""
    }

     
    private fun nearestCrashFile(ctx: Context, exitAt: Long, windowMs: Long = 180_000L): File? {
        if (exitAt <= 0L) return null
        val file = reportFiles(ctx)
            .filter { it.name.startsWith("crash-") }
            .minByOrNull { kotlin.math.abs(it.lastModified() - exitAt) } ?: return null
        return if (kotlin.math.abs(file.lastModified() - exitAt) <= windowMs) file else null
    }

    private fun appendCrumbs(out: StringBuilder, text: String? = null) {
        val body = text ?: synchronized(crumbLock) { crumbs.joinToString("\n") }
        out.appendLine("----- 面包屑（最近 $MAX_CRUMBS 条）-----")
        if (body.isBlank()) out.appendLine("(无)") else out.appendLine(body.takeLast(MAX_CRUMB_CHARS))
        out.appendLine()
    }

    private fun appendAllThreads(out: StringBuilder) {
        out.appendLine("----- 所有线程 -----")
        val main = Looper.getMainLooper().thread
        val traces = runCatching { Thread.getAllStackTraces() }.getOrNull() ?: return
        traces[main]?.let { appendThread(out, main, it, " [主线程]") }
        var others = 0
        for ((thread, stack) in traces) {
            if (thread === main) continue
            if (others++ >= MAX_THREADS) {
                out.appendLine()
                out.appendLine("...(其余线程省略)")
                break
            }
            appendThread(out, thread, stack)
        }
        out.appendLine()
    }

    private fun appendThread(
        out: StringBuilder,
        thread: Thread,
        stack: Array<StackTraceElement>,
        label: String = "",
    ) {
        out.appendLine()
        out.appendLine("\"${thread.name}\" id=${thread.id} state=${thread.state} daemon=${thread.isDaemon}$label")
        stack.take(MAX_FRAMES).forEach { out.appendLine("    at $it") }
        if (stack.size > MAX_FRAMES) out.appendLine("    ...(${stack.size - MAX_FRAMES} more)")
    }

    // ── 主线程卡死看门狗（疑似 ANR）───────────────────────────────────────────

    private fun startWatchdog(ctx: Context) {
        Thread({
            try {
                Thread.sleep(WATCHDOG_WARMUP_MS)
            } catch (_: InterruptedException) {
                return@Thread
            }
            var lastHangAt = 0L
            while (true) {
                try {
                    Thread.sleep(WATCHDOG_POLL_MS)
                    if (!watchable(ctx)) continue
                    val latch = CountDownLatch(1)
                    if (!mainHandler.post { latch.countDown() }) continue
                    if (latch.await(WATCHDOG_TIMEOUT_MS, TimeUnit.MILLISECONDS)) continue
                    // 超时后复核一次：可能刚好在超时瞬间恢复，且已经切到后台
                    if (!watchable(ctx)) continue
                    val now = SystemClock.uptimeMillis()
                    if (now - lastHangAt < WATCHDOG_COOLDOWN_MS) continue
                    lastHangAt = now
                    Log.w(TAG, "主线程 ${WATCHDOG_TIMEOUT_MS}ms 未处理心跳，写卡死报告")
                    captureHang(ctx)
                } catch (_: InterruptedException) {
                    return@Thread
                } catch (t: Throwable) {
                    Log.w(TAG, "watchdog loop", t)
                }
            }
        }, "crash-watchdog").apply { isDaemon = true }.start()
    }

     
    private fun watchable(ctx: Context): Boolean = runCatching {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return@runCatching false
        if (!pm.isInteractive) return@runCatching false
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }.getOrDefault(false)

    private fun captureHang(ctx: Context) {
        synchronized(recordLock) {
            val now = System.currentTimeMillis()
            val stamp = stamp(now)
            val text = runCatching {
                buildString {
                    append(buildFullHeader(ctx, "主线程无响应报告", now))
                    appendLine("心跳: 主线程连续 ${WATCHDOG_TIMEOUT_MS}ms 未处理消息（疑似 ANR / 死锁 / 转场绘制卡死）")
                    appendLine()
                    appendCrumbs(this)
                    appendAllThreads(this)
                    appendLine("===== 结束 =====")
                }
            }.getOrElse { e ->
                buildString {
                    append(buildMinimalHeader(ctx, "主线程无响应报告（构建失败）", now))
                    appendLine("构建失败: ${e.javaClass.name}: ${e.message}")
                }
            }
            markAbnormal("hang", "main thread ${WATCHDOG_TIMEOUT_MS}ms")
            flushCrumbsSync(ctx)
            writeAndExport(ctx, "hang-$stamp.txt", "WMusic-hang-$stamp.txt", text)
            trim(dir(ctx))
        }
    }

    // ── 进程退出原因（native crash / ANR / LMK，API 30+）──────────────────────

    

    private fun captureExitReasons(ctx: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.i(TAG, "API ${Build.VERSION.SDK_INT} < 30，无 ApplicationExitInfo；native crash 只能靠看门狗/上次面包屑")
            return 0
        }
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0
        val reasons: List<*> = runCatching {
            val method = ActivityManager::class.java.getMethod(
                "getHistoricalProcessExitReasons",
                String::class.java,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
            )
            method.invoke(am, ctx.packageName, 0, 8) as? List<*>
        }.onFailure {
            Log.w(TAG, "getHistoricalProcessExitReasons 失败", it)
        }.getOrNull() ?: return 0

        val p = prefs(ctx)
        val seen = synchronized(prefsLock) {
            (p.getStringSet(KEY_EXIT_SEEN, emptySet()) ?: emptySet()).toMutableSet()
        }
        val lastSeen = synchronized(prefsLock) { p.getLong(KEY_LAST_SEEN, 0L) }
        val now = System.currentTimeMillis()
        val cutoff = if (lastSeen > 0L) minOf(lastSeen, now) - 5_000L else now - FIRST_RUN_LOOKBACK_MS
        var reported = 0

        reasons.mapNotNull { raw ->
            val info = raw ?: return@mapNotNull null
            ExitRecord(
                raw = info,
                timestamp = invokeNumber(info, "getTimestamp")?.toLong() ?: 0L,
                reason = invokeNumber(info, "getReason")?.toInt() ?: -1,
                pid = invokeNumber(info, "getPid")?.toInt() ?: -1,
                processName = invokeString(info, "getProcessName"),
                status = invokeNumber(info, "getStatus")?.toInt() ?: -1,
                importance = invokeNumber(info, "getImportance")?.toInt() ?: -1,
                pss = invokeNumber(info, "getPss")?.toLong(),
                rss = invokeNumber(info, "getRss")?.toLong(),
                description = invokeString(info, "getDescription"),
            )
        }.sortedBy { it.timestamp }.forEach { info ->
            if (info.timestamp <= 0L || info.timestamp < cutoff) return@forEach
            val key = "${info.timestamp}:${info.reason}:${info.pid}"
            if (key in seen) return@forEach
            if (!interestingExit(info.reason, info.description)) {
                seen += key
                return@forEach
            }
            runCatching {
                val exitStamp = stamp(info.timestamp)
                val reason = reasonName(info.reason).lowercase(Locale.US)
                val internalName = "exit-$exitStamp-$reason-${info.pid}.txt"
                if (File(dir(ctx), internalName).let { it.isFile && it.length() > 0L }) {
                    seen += key
                    reported++
                    return@runCatching
                }
                val text = buildString {
                    append(buildExitHeader(ctx, "进程退出报告", info.timestamp, now))
                    appendLine("Reason: ${reasonName(info.reason)} (${info.reason})")
                    appendLine("进程: ${info.processName ?: "?"} pid=${info.pid}")
                    appendLine("状态: ${info.status}  importance=${info.importance}  " +
                        "pss=${formatExitMemory(info.pss)}  rss=${formatExitMemory(info.rss)}")
                    appendLine("描述: ${info.description ?: "(无)"}")
                    
                    //   但崩溃当刻的 crash-*.txt 里有完整堆栈 —— 就近取回嵌在这里，
                    //   一份退出报告即可闭环定位，不必再回手表捞文件。
                    if (info.reason == 4 || info.reason == 5) {
                        appendLine()
                        appendLine("----- 本次崩溃报告摘要 -----")
                        val summary = crashSummaryFor(ctx, info.timestamp)
                        if (summary.isNullOrBlank()) appendLine("(未找到同次崩溃报告，见内部 crash/ 目录)") else appendLine(summary)
                        // 崩溃当刻的导出可能因存储/权限/ROM 回收失败；用户只会去「下载」找，
                        // 这里补一次（幂等：同名文件已存在时 export 内部会跳过）。
                        runCatching {
                            val crashFile = nearestCrashFile(ctx, info.timestamp) ?: return@runCatching
                            val text = crashFile.readText()
                            if (export(ctx, "WMusic-${crashFile.name}", text)) markExported(ctx, crashFile.name)
                        }
                    }
                    appendLine()
                    appendLine("----- 上一次会话面包屑 -----")
                    val prev = prevCrumbText.takeIf {
                        prevCrumbPid == info.pid && prevCrumbAt in (info.timestamp - FIRST_RUN_LOOKBACK_MS)..(info.timestamp + 5_000L)
                    }.orEmpty()
                    if (prev.isBlank()) appendLine("(无)") else appendLine(prev)
                    appendLine()
                    appendLine("----- 系统退出 trace -----")
                    val trace = readExitTrace(info.raw)
                    if (trace.isNullOrBlank()) appendLine("(无)") else appendLine(trace)
                    appendLine("===== 结束 =====")
                }
                if (writeAndExport(ctx, internalName, "WMusic-$internalName", text)) {
                    seen += key
                    reported++
                }
            }.onFailure {
                Log.w(TAG, "生成退出报告失败 reason=${info.reason}", it)
            }
        }

        if (seen.size > 100) {
            val keep = seen.toList().takeLast(100).toSet()
            seen.clear()
            seen.addAll(keep)
        }
        synchronized(prefsLock) {
            p.edit()
                .putStringSet(KEY_EXIT_SEEN, seen)
                .putLong(KEY_LAST_SEEN, now)
                .commit()
        }
        if (reported > 0) trim(dir(ctx))
        return reported
    }

    private data class ExitRecord(
        val raw: Any,
        val timestamp: Long,
        val reason: Int,
        val pid: Int,
        val processName: String?,
        val status: Int,
        val importance: Int,
        val pss: Long?,
        val rss: Long?,
        val description: String?,
    )

    private fun invokeNumber(target: Any, method: String): Number? =
        runCatching { target.javaClass.getMethod(method).invoke(target) as? Number }.getOrNull()

    private fun invokeString(target: Any, method: String): String? =
        runCatching { target.javaClass.getMethod(method).invoke(target) as? String }.getOrNull()

    private fun readExitTrace(target: Any): String? = runCatching {
        val stream = target.javaClass.getMethod("getTraceInputStream").invoke(target) as? InputStream
            ?: return@runCatching null
        stream.use { readCapped(it) }
    }.getOrNull()

    private fun interestingExit(reason: Int, description: String?): Boolean = when (reason) {
        2, 3, 4, 5, 6, 7, 9, 12 -> true
        // UNKNOWN / OTHER：只有描述像崩溃/强杀时才落报告，避免 OEM 正常回收刷屏
        0, 13 -> {
            val d = description?.lowercase(Locale.US).orEmpty()
            d.contains("crash") || d.contains("signal") || d.contains("fatal") ||
                d.contains("abort") || d.contains("anr") || d.contains("kill")
        }
        // 1 EXIT_SELF / 8 PERMISSION_CHANGE / 10 USER_REQUESTED / 11 USER_STOPPED /
        // 14 FREEZER / 15 PACKAGE_STATE_CHANGE / 16 PACKAGE_UPDATED 都不算崩溃
        else -> false
    }

    private fun reasonName(reason: Int): String = when (reason) {
        0 -> "UNKNOWN"
        1 -> "EXIT_SELF"
        2 -> "SIGNALED"
        3 -> "LOW_MEMORY"
        4 -> "CRASH"
        5 -> "CRASH_NATIVE"
        6 -> "ANR"
        7 -> "INITIALIZATION_FAILURE"
        8 -> "PERMISSION_CHANGE"
        9 -> "EXCESSIVE_RESOURCE_USAGE"
        10 -> "USER_REQUESTED"
        11 -> "USER_STOPPED"
        12 -> "DEPENDENCY_DIED"
        13 -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_STATE_CHANGE"
        16 -> "PACKAGE_UPDATED"
        else -> "UNKNOWN($reason)"
    }

    private fun readCapped(input: InputStream, maxBytes: Int = MAX_TRACE_BYTES): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        val text = out.toString("UTF-8")
        return if (total >= maxBytes) "$text\n...(trace 已截断，上限 $maxBytes 字节)" else text
    }

    // ── 面包屑持久化 ─────────────────────────────────────────────────────────

    private fun prepareCrumbs(ctx: Context) {
        if (crumbsPrepared) return
        ensureCrumbsPrepared(ctx)
        flushCrumbsSync(ctx)
    }

    

    private fun ensureCrumbsPrepared(ctx: Context) {
        if (crumbsPrepared) return
        synchronized(crumbLock) {
            if (crumbsPrepared) return
            val d = dir(ctx)
            val current = File(d, CRUMB_FILE)
            val previous = File(d, CRUMB_PREV_FILE)
            val prior = runCatching {
                if (current.exists()) {
                    prevCrumbAt = current.lastModified()
                    current.copyTo(previous, overwrite = true)
                    current.readText()
                } else if (previous.exists()) {
                    prevCrumbAt = previous.lastModified()
                    previous.readText()
                } else {
                    ""
                }
            }.getOrDefault("")
            prevCrumbPid = Regex("===== 会话开始 pid=(\\d+) =====").find(prior)
                ?.groupValues?.get(1)?.toIntOrNull()
            prevCrumbText = prior.takeLast(MAX_CRUMB_CHARS)
            crumbsPrepared = true
        }
    }

    private fun flushCrumbsSync(ctx: Context) {
        runCatching {
            ensureCrumbsPrepared(ctx)
            // 读内存和写文件放在同一把锁里：避免与 step 的 append 交错写出半行。
            // postfix 必须带换行：下一次 step 是直接 appendText，否则会粘在最后一行尾巴上。
            synchronized(crumbLock) {
                val header = if (crumbs.firstOrNull()?.contains("===== 会话开始 pid=") == true) ""
                    else "===== 会话开始 pid=${android.os.Process.myPid()} =====\n"
                File(dir(ctx), CRUMB_FILE).writeText(crumbs.joinToString("\n", prefix = header, postfix = "\n"))
            }
        }
    }

     
    private fun markAbnormal(kind: String, detail: String) {
        runCatching {
            val line = "${clock()} [${Thread.currentThread().name}] !! $kind recorded: ${detail.take(160)}"
            synchronized(crumbLock) {
                crumbs.addLast(line)
                while (crumbs.size > MAX_CRUMBS) crumbs.removeFirst()
            }
        }
    }

     
    private fun maybeTrimCrumbFile(ctx: Context) {
        if (crumbTrimScheduled) return
        val file = File(dir(ctx), CRUMB_FILE)
        if (file.length() <= MAX_CRUMB_FILE_BYTES) return
        crumbTrimScheduled = true
        runCatching {
            ioPool.execute {
                crumbTrimScheduled = false
                flushCrumbsSync(ctx)
            }
        }.onFailure {
            crumbTrimScheduled = false
        }
    }

    // ── 上次会话异常中断快照（API < 30 native crash 的补偿）───────────────────

    

    private fun maybeExportPrevSession(ctx: Context, exitReported: Boolean) {
        if (exitReported) return
        val prev = prevCrumbText.trim()
        if (prev.isBlank()) return
        val lines = prev.lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return
        // 已写出 Java 崩溃/卡死报告时不再重复导出
        if (lines.last().contains("!!")) return
        val lastResume = lines.indexOfLast { it.contains("MainActivity.onResume") }
        if (lastResume < 0) return
        val lastExit = lines.indexOfLast {
            it.contains("MainActivity.onPause") || it.contains("MainActivity.onStop") ||
                it.contains("MainActivity.onDestroy")
        }
        if (lastExit > lastResume) return
        // 崩溃页会话本身不算异常（用户看完详情后直接从多任务划掉时可能来不及写 onPause）
        if (lines.any { it.contains("CrashReportActivity.onCreate") }) return
        val at = if (prevCrumbAt > 0L) prevCrumbAt else System.currentTimeMillis()
        // 上一次会话已经写出过报告（旧版本没有 !! 标记）时不再重复导出；
        // prev-*.txt 是快照本身，不能拿它当「已有报告」的证据
        if (reportFiles(ctx).any {
                !it.name.startsWith("prev-") && kotlin.math.abs(it.lastModified() - at) < 60_000L
            }) return

        val signature = prev.hashCode().toString(16) + "-" + lines.size
        val p = prefs(ctx)
        if (synchronized(prefsLock) { p.getString(KEY_PREV_SIGNATURE, null) } == signature) return

        val now = System.currentTimeMillis()
        val text = buildString {
            append(buildExitHeader(ctx, "上次会话异常中断快照", at, now))
            appendLine("判定: 上次会话最后停在「前台」（onResume 之后没有 onPause/onStop/onDestroy），")
            appendLine("      且没有写出 Java 崩溃/卡死报告、系统也没有给出可解释的退出记录。")
            appendLine("      如果是 native crash（SIGSEGV 等）/ 被系统强杀，这里就是它最后的现场。")
            appendLine("注意: 本快照只有应用侧面包屑；native 的系统 trace 只存在于 API 30+ 的退出报告。")
            appendLine()
            appendLine("----- 上次会话面包屑 -----")
            appendLine(prev)
            appendLine("===== 结束 =====")
        }
        val internalName = "prev-${stamp(at)}.txt"
        writeAndExport(ctx, internalName, "WMusic-$internalName", text)
        synchronized(prefsLock) {
            p.edit().putString(KEY_PREV_SIGNATURE, signature).commit()
        }
        trim(dir(ctx))
    }

    // ── 导出 ────────────────────────────────────────────────────────────────

    

    private fun writeAndExport(
        ctx: Context,
        internalName: String,
        exportName: String,
        text: String,
    ): Boolean {
        val file = File(dir(ctx), internalName)
        val written = runCatching { file.writeText(text) }
            .onFailure { Log.e(TAG, "内部报告写入失败: ${file.absolutePath}", it) }
            .isSuccess
        if (written) {
            synchronized(prefsLock) {
                prefs(ctx).edit().putString(KEY_PENDING_REPORT, internalName).commit()
            }
        }
        val ok = export(ctx, exportName, text)
        if (ok) markExported(ctx, internalName)
        return written || ok
    }

    private fun export(ctx: Context, name: String, text: String): Boolean = synchronized(exportLock) {
        runCatching {
            val bytes = text.toByteArray(Charsets.UTF_8)
            val publicOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportToMediaStore(ctx, name, text, bytes)
            } else {
                exportToLegacyPublic(ctx, name, bytes)
            }
            if (!publicOk) writeAppExternal(ctx, name, bytes)
            publicOk
        }.getOrDefault(false)
    }

    private fun exportToMediaStore(ctx: Context, name: String, text: String, bytes: ByteArray): Boolean =
        runCatching {
            val resolver = ctx.contentResolver
            val collection = Uri.parse(DOWNLOADS_URI)
            val path = Environment.DIRECTORY_DOWNLOADS + "/"
            val base = crashReportBaseName(name)
            val prefix = base.removeSuffix(".txt")
            val fingerprint by lazy { crashReportIdentity(text) }
            val exists = resolver.query(
                collection,
                arrayOf("_id", "_display_name", "_size"),
                "relative_path=? AND is_pending=0 AND " +
                    "(_display_name=? OR _display_name LIKE ?)",
                arrayOf(path, base, "$prefix (%).txt"),
                null,
            )?.use { rows ->
                while (rows.moveToNext()) {
                    if (crashReportBaseName(rows.getString(1)) != base) continue
                    if (rows.getLong(2) !in 1..MAX_EXPORTED_REPORT_BYTES.toLong()) continue
                    val candidate = ContentUris.withAppendedId(collection, rows.getLong(0))
                    val body = runCatching {
                        resolver.openInputStream(candidate)?.use { readCapped(it, MAX_EXPORTED_REPORT_BYTES + 1) }
                    }.getOrNull() ?: continue
                    if (crashReportIdentity(body) == fingerprint) return@use true
                }
                false
            } ?: return@runCatching false
            if (exists) return@runCatching true

            val values = ContentValues().apply {
                put("_display_name", name)
                put("mime_type", "text/plain")
                put("relative_path", path)
                put("is_pending", 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching false
            val written = runCatching {
                resolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
            if (!written) {
                runCatching { resolver.delete(uri, null, null) }
                return@runCatching false
            }
            values.clear()
            values.put("is_pending", 0)
            val finalized = runCatching { resolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
            if (!finalized) {
                // 半成品条目必须删掉，否则遗留的 is_pending=1 空壳会让下一次同名查询误判
                runCatching { resolver.delete(uri, null, null) }
                return@runCatching false
            }
            true
        }.getOrDefault(false)

    private fun exportToLegacyPublic(ctx: Context, name: String, bytes: ByteArray): Boolean {
        val granted = ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.i(TAG, "API ${Build.VERSION.SDK_INT} 未授予 WRITE_EXTERNAL_STORAGE，公共 Download 不可直写")
            return false
        }
        return runCatching {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            File(dir, name).outputStream().use { it.write(bytes) }
            true
        }.getOrDefault(false)
    }

     
    private fun writeAppExternal(ctx: Context, name: String, bytes: ByteArray) {
        runCatching {
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (dir == null) {
                Log.w(TAG, "应用专属 Download 不可用（外部存储未挂载？）")
                return@runCatching
            }
            if (!dir.exists() && !dir.mkdirs()) {
                Log.w(TAG, "应用专属 Download 创建失败: ${dir.absolutePath}")
                return@runCatching
            }
            val file = File(dir, name)
            file.outputStream().use { it.write(bytes) }
            Log.i(TAG, "公共 Download 不可写，已兜底写 ${file.absolutePath}")
        }.onFailure { Log.w(TAG, "兜底写应用专属 Download 失败", it) }
    }

     
    private fun exportPending(ctx: Context) {
        val all = reportFiles(ctx)
        if (all.isEmpty()) return
        val done = synchronized(prefsLock) {
            val p = prefs(ctx)
            val names = all.mapTo(hashSetOf()) { it.name }
            val exported = p.getStringSet(KEY_EXPORTED, emptySet()).orEmpty()
            val retained = exported.intersect(names)
            if (retained.size != exported.size) p.edit().putStringSet(KEY_EXPORTED, retained).commit()
            retained
        }
        val todo = all.filter { it.name !in done }.take(6)
        for (f in todo) {
            val ok = runCatching { export(ctx, "WMusic-${f.name}", f.readText()) }.getOrDefault(false)
            if (ok) markExported(ctx, f.name)
        }
    }

    private fun markExported(ctx: Context, name: String) {
        runCatching {
            synchronized(prefsLock) {
                val p = prefs(ctx)
                val set = (p.getStringSet(KEY_EXPORTED, emptySet()) ?: emptySet()).toMutableSet()
                set += name
                // 崩溃路径上进程随时会被杀：必须 commit（同步落盘），apply() 来不及
                p.edit().putStringSet(KEY_EXPORTED, set).commit()
            }
        }
    }

    private fun trimAppExternal(ctx: Context) {
        runCatching {
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return@runCatching
            val files = dir.listFiles()?.filter {
                it.isFile && it.name.startsWith("WMusic-")
            } ?: return@runCatching
            files.sortedByDescending { it.lastModified() }.drop(MAX_KEEP).forEach { it.delete() }
        }
    }

    // ── 报告头 / 设备信息 ────────────────────────────────────────────────────

    private fun buildFullHeader(ctx: Context, title: String, now: Long): String = buildString {
        appendLine("===== WMusic $title =====")
        appendLine("时间: ${dateTime(now)}")
        appendLine("应用: ${ctx.packageName} ${versionName(ctx)} (${versionCode(ctx)})")
        appendLine("机型: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("设备: ${Build.DEVICE} / ${Build.PRODUCT} / ${Build.HARDWARE} / ${Build.BOARD}")
        appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) patch=${Build.VERSION.SECURITY_PATCH}")
        appendLine("指纹: ${Build.FINGERPRINT}")
        appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("屏幕: ${screenSummary(ctx)}")
        appendLine("语言: ${Locale.getDefault()} fontScale=${ctx.resources.configuration.fontScale}")
        appendLine("内存: ${memorySummary(ctx)}")
        appendLine("进程: pid=${android.os.Process.myPid()} uptime=${processUptimeMs()}ms " +
            "importance=${importanceName()}")
        appendLine("主题: ${themeSummary()}")
        appendLine("分流: ${compatSummary()}")
        appendLine()
    }

    private fun buildMinimalHeader(ctx: Context, title: String, now: Long): String = buildString {
        appendLine("===== WMusic $title =====")
        appendLine("时间: ${dateTime(now)}")
        appendLine("应用: ${ctx.packageName} ${versionName(ctx)} (${versionCode(ctx)})")
        appendLine("机型: ${Build.MANUFACTURER} ${Build.MODEL} / ${Build.DEVICE} / " +
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("主题: ${themeSummary()}")
        appendLine()
    }

    

    private fun buildExitHeader(ctx: Context, title: String, exitAt: Long, capturedAt: Long): String = buildString {
        appendLine("===== WMusic $title =====")
        appendLine("退出时间: ${dateTime(exitAt)} ($exitAt)")
        appendLine("记录时间: ${dateTime(capturedAt)}")
        appendLine("应用: ${ctx.packageName} ${versionName(ctx)} (${versionCode(ctx)})")
        appendLine("机型: ${Build.MANUFACTURER} ${Build.MODEL} / ${Build.DEVICE} / " +
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("上次会话主题: 见下方面包屑的 appearance ready / theme → 行")
        appendLine()
    }

    private fun screenSummary(ctx: Context): String {
        val dm = ctx.resources.displayMetrics
        val cfg = ctx.resources.configuration
        return "${dm.widthPixels}x${dm.heightPixels} @${dm.densityDpi}dpi " +
            "(${cfg.screenWidthDp}x${cfg.screenHeightDp}dp)"
    }

    private fun memorySummary(ctx: Context): String = runCatching {
        val rt = Runtime.getRuntime()
        val javaUsed = (rt.totalMemory() - rt.freeMemory()) / 1048576
        val javaMax = rt.maxMemory() / 1048576
        val nativeAlloc = Debug.getNativeHeapAllocatedSize() / 1048576
        val nativeSize = Debug.getNativeHeapSize() / 1048576
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am == null) {
            "java ${javaUsed}MB/${javaMax}MB native ${nativeAlloc}MB/${nativeSize}MB"
        } else {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            "java ${javaUsed}MB/${javaMax}MB  native ${nativeAlloc}MB/${nativeSize}MB  " +
                "system ${mi.availMem / 1048576}MB free / ${mi.totalMem / 1048576}MB  lowRam=${am.isLowRamDevice}"
        }
    }.getOrDefault("?")

    private fun themeSummary(): String = runCatching {
        val mode = AppearancePrefs.mode
        if (!AppearancePrefs.isM3e) {
            return@runCatching "interface=classic mode=$mode dynamic=${AppearancePrefs.dynamicColor}"
        }
        val bg = when (AppearancePrefs.m3eBackgroundStyle) {
            M3eBackgroundStyle.AMBIENT -> "ambient"
            M3eBackgroundStyle.COVER_BLUR -> "cover_blur"
            else -> "black"
        }
        val player = when (AppearancePrefs.m3ePlayerStyleEffective) {
            M3ePlayerStyle.HOROLOGIST -> "horologist"
            else -> "legacy"
        }
        "interface=m3e bg=$bg player=$player explicit=${AppearancePrefs.m3ePlayerStyleExplicit} " +
            "playerOnlyBg=${AppearancePrefs.m3eBackgroundPlayerOnly} mode=$mode dynamic=${AppearancePrefs.dynamicColor}"
    }.getOrDefault("?")

    private fun compatSummary(): String = runCatching {
        "huawei=${DeviceCompat.isHuaweiWatch} coloros=${DeviceCompat.isColorOsWatch} " +
            "nativeRotary=${DeviceCompat.useNativeWearRotary} inAppVolume=${DeviceCompat.useInAppVolume}"
    }.getOrDefault("?")

    private fun importanceName(): String = runCatching {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        when {
            info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ->
                "FOREGROUND(${info.importance})"
            info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE ->
                "FOREGROUND_SERVICE(${info.importance})"
            info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE ->
                "VISIBLE(${info.importance})"
            else -> "BACKGROUND(${info.importance})"
        }
    }.getOrDefault("?")

    // ── 内部工具 ────────────────────────────────────────────────────────────

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, DIR).apply { if (!exists()) mkdirs() }

    private fun reportFiles(ctx: Context): List<File> =
        dir(ctx).listFiles()?.filter {
            it.isFile && it.name != CRUMB_FILE && it.name != CRUMB_PREV_FILE
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun trim(directory: File) {
        runCatching {
            val reports = directory.listFiles()?.filter {
                it.isFile && it.name != CRUMB_FILE && it.name != CRUMB_PREV_FILE
            }?.sortedByDescending { it.lastModified() } ?: return@runCatching
            reports.drop(MAX_KEEP).forEach { it.delete() }
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun versionName(ctx: Context): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)?.versionName
    }.getOrNull() ?: "?"

    private fun versionCode(ctx: Context): Long = runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(-1L)

    private fun processUptimeMs(): Long =
        (SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()).coerceAtLeast(0L)

    private fun dateTime(ts: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(ts))

    private fun stamp(ts: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(ts))

    private fun clock(): String {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        return "[$time +${processUptimeMs()}ms]"
    }
}
