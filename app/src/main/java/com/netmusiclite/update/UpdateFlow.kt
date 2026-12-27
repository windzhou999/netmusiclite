package com.netmusiclite.update

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object UpdateFlow {

    sealed class State {
        object Idle : State()
        data class Downloading(val percent: Int) : State()
        data class Installing(val versionName: String) : State()
        data class Failed(val reason: String) : State()
         
        data class NeedPermission(val versionName: String) : State()
    }

    val state = MutableStateFlow<State>(State.Idle)
     
    val localPackageReady = MutableStateFlow(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

     
    fun start(ctx: Context, info: UpdateInfo) {
        val app = ctx.applicationContext
        job?.cancel()
        job = scope.launch {
            UpdatePrefs.load(app)?.let { UpdateChecker.cancel(app, it.downloadId) }
            val sources = UpdateChecker.downloadSources(info)
            UpdatePrefs.save(app, info, sources, 0, -1L)
            localPackageReady.value = false
            runDownload(app, info, sources, 0, -1L)
        }
    }

     
    fun installLocal(ctx: Context) {
        val app = ctx.applicationContext
        if (job?.isActive == true) return
        val pending = UpdatePrefs.load(app) ?: return
        job = scope.launch { installAndFinish(app, pending.info) }
    }

     
    fun onAppResume(ctx: Context) {
        val app = ctx.applicationContext
        if (job?.isActive == true) return
        job = scope.launch { resume(app) }
    }

     
    fun gotoInstallPermission(ctx: Context) {
        val app = ctx.applicationContext
        UpdatePrefs.setAwaitPermission(app, true)
        UpdateChecker.openInstallPermissionSettings(app)
    }

    private suspend fun resume(app: Context) {
        val pending = UpdatePrefs.load(app)
        if (pending == null) {
            localPackageReady.value = false
            if (state.value !is State.Idle) state.value = State.Idle
            return
        }
        // 已装上（或设备上已是更新版本）→ 清尾：删更新包 + 清断点
        if (UpdateChecker.installedVersionCode(app) >= pending.info.versionCode) {
            UpdateChecker.downloadFile(app).delete()
            UpdatePrefs.clear(app)
            localPackageReady.value = false
            state.value = State.Idle
            return
        }
        val sources = pending.sources.ifEmpty { UpdateChecker.downloadSources(pending.info) }
        val canInstall = UpdateChecker.canInstall(app)
        if (!localPackageReady.value) {
            localPackageReady.value = canInstall && UpdateChecker.verifyLocal(app, pending.info)
        }
        if (!canInstall) {
            // 等授权：标记断点；启动引导会跳系统设置页，授权回来 onAppResume 再次进来续装
            UpdatePrefs.setAwaitPermission(app, true)
            state.value = State.NeedPermission(pending.info.versionName)
            return
        }
        if (pending.awaitPermission) {
            // 刚授权回来 → 自动续装：下载好了就装，没下完接着下，任务丢了从当前源重开
            UpdatePrefs.setAwaitPermission(app, false)
            when (val st = UpdateChecker.query(app, pending.downloadId)) {
                UpdateChecker.DownloadState.Done -> installAndFinish(app, pending.info)
                is UpdateChecker.DownloadState.Running ->
                    runDownload(app, pending.info, sources, pending.index, pending.downloadId)
                is UpdateChecker.DownloadState.Failed ->
                    runDownload(app, pending.info, sources, pending.index, -1L)
            }
            return
        }
        when (UpdateChecker.query(app, pending.downloadId)) {
            
            // 已尝试过拉起（用户从安装器退回）就不再自动弹，交给胶囊/弹窗的「立即安装」。
            UpdateChecker.DownloadState.Done ->
                if (pending.installAttempted) state.value = State.Idle
                else installAndFinish(app, pending.info)
            // 普通启动：只把还在系统队列里跑的下载任务重挂上（完成仍会自动拉起安装器）
            is UpdateChecker.DownloadState.Running ->
                runDownload(app, pending.info, sources, pending.index, pending.downloadId)
            // 失败残留：不自动重试，胶囊/弹窗会引导重试
            is UpdateChecker.DownloadState.Failed -> state.value = State.Idle
        }
    }

     
    private suspend fun runDownload(
        app: Context,
        info: UpdateInfo,
        sources: List<String>,
        startIndex: Int,
        existingId: Long,
    ) {
        var index = startIndex.coerceIn(0, (sources.size - 1).coerceAtLeast(0))
        var id = existingId
        while (true) {
            if (id <= 0L) {
                val url = sources.getOrNull(index)
                if (url == null) {
                    fail(com.netmusiclite.data.ReasonCode.append("更新包下载失败，请稍后重试", com.netmusiclite.data.ReasonCode.UPDATE_CHECK))
                    return
                }
                state.value = State.Downloading(0)
                id = UpdateChecker.enqueueDownload(app, info, url)
                if (id <= 0L) {
                    fail(com.netmusiclite.data.ReasonCode.append("无法开始下载", com.netmusiclite.data.ReasonCode.UPDATE_CHECK))
                    return
                }
                UpdatePrefs.save(app, info, sources, index, id)
            }
            when (val st = UpdateChecker.query(app, id)) {
                is UpdateChecker.DownloadState.Running -> state.value = State.Downloading(st.percent)
                UpdateChecker.DownloadState.Done -> {
                    localPackageReady.value = true
                    installAndFinish(app, info)
                    return
                }
                is UpdateChecker.DownloadState.Failed -> {
                    if (index + 1 >= sources.size) {
                        localPackageReady.value = false
                        fail(com.netmusiclite.data.ReasonCode.append("下载失败：${st.reason}", com.netmusiclite.data.ReasonCode.UPDATE_CHECK))
                        return
                    }
                    // 换下一个源：取消旧任务、清半截文件，下一轮循环重新入队
                    UpdateChecker.cancel(app, id)
                    UpdateChecker.downloadFile(app).delete()
                    index += 1
                    id = -1L
                }
            }
            delay(1500)
        }
    }

    private fun installAndFinish(app: Context, info: UpdateInfo) {
        state.value = State.Installing(info.versionName)
        val result = runCatching { UpdateChecker.install(app, info) }.getOrNull()
        when (result) {
            UpdateChecker.InstallResult.STARTED -> {
                // 断点保留到下次启动清尾（确认新版本装上后删包）；此刻不能删，安装器还在读
                UpdatePrefs.setInstallAttempted(app, true)
                state.value = State.Installing(info.versionName)
                toast(app, "校验通过，已拉起安装器")
            }
            UpdateChecker.InstallResult.NO_PERMISSION -> {
                UpdatePrefs.setAwaitPermission(app, true)
                state.value = State.NeedPermission(info.versionName)
                toast(app, "需要「允许来自此来源」权限，正在打开设置")
                UpdateChecker.openInstallPermissionSettings(app)
            }
            UpdateChecker.InstallResult.INCOMPATIBLE -> {
                localPackageReady.value = false
                UpdatePrefs.clear(app)
                UpdateChecker.downloadFile(app).delete()
                fail("更新包不适用于当前设备，请使用 Android 7.1 兼容包")
            }
            UpdateChecker.InstallResult.HASH_MISMATCH -> {
                localPackageReady.value = false
                UpdatePrefs.clear(app)
                state.value = State.Failed(com.netmusiclite.data.ReasonCode.append("更新包校验失败，已删除，请重新下载", com.netmusiclite.data.ReasonCode.UPDATE_INSTALL))
            }
            else -> {
                state.value = State.Failed(com.netmusiclite.data.ReasonCode.append("无法拉起安装器，可重试或改用 adb 更新", com.netmusiclite.data.ReasonCode.UPDATE_INSTALL))
            }
        }
    }

    private fun fail(reason: String) {
        state.value = State.Failed(reason)
    }

    private fun toast(ctx: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
        }
    }
}

internal object UpdatePrefs {

    private const val FILE = "ncm_update"
    private const val KEY_VER_CODE = "ver_code"
    private const val KEY_VER_NAME = "ver_name"
    private const val KEY_APK = "apk"
    private const val KEY_MIRROR = "mirror"
    private const val KEY_SHA = "sha256"
    private const val KEY_LOG = "changelog"
    private const val KEY_SOURCES = "sources"
    private const val KEY_INDEX = "src_index"
    private const val KEY_DL_ID = "dl_id"
    private const val KEY_AWAIT = "await_permission"
    private const val KEY_ATTEMPTED = "install_attempted"

    data class Pending(
        val info: UpdateInfo,
        val sources: List<String>,
        val index: Int,
        val downloadId: Long,
        val awaitPermission: Boolean,
         
        val installAttempted: Boolean,
    )

    private fun sp(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun save(ctx: Context, info: UpdateInfo, sources: List<String>, index: Int, downloadId: Long) {
        sp(ctx).edit()
            .putInt(KEY_VER_CODE, info.versionCode)
            .putString(KEY_VER_NAME, info.versionName)
            .putString(KEY_APK, info.apk)
            .putString(KEY_MIRROR, info.mirror)
            .putString(KEY_SHA, info.sha256)
            .putString(KEY_LOG, info.changelog)
            .putString(KEY_SOURCES, sources.joinToString("\n"))
            .putInt(KEY_INDEX, index)
            .putLong(KEY_DL_ID, downloadId)
            .putBoolean(KEY_ATTEMPTED, false)
            .apply()
    }

    fun setAwaitPermission(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_AWAIT, value).apply()
    }

    fun setInstallAttempted(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean(KEY_ATTEMPTED, value).apply()
    }

    fun load(ctx: Context): Pending? {
        val s = sp(ctx)
        val code = s.getInt(KEY_VER_CODE, 0)
        if (code <= 0) return null
        return Pending(
            info = UpdateInfo(
                versionCode = code,
                versionName = s.getString(KEY_VER_NAME, "").orEmpty(),
                apk = s.getString(KEY_APK, "").orEmpty(),
                mirror = s.getString(KEY_MIRROR, null)?.takeUnless { it.isEmpty() },
                sha256 = s.getString(KEY_SHA, "").orEmpty(),
                changelog = s.getString(KEY_LOG, "").orEmpty(),
            ),
            sources = s.getString(KEY_SOURCES, null)
                ?.split("\n")?.filter { it.isNotEmpty() }.orEmpty(),
            index = s.getInt(KEY_INDEX, 0),
            downloadId = s.getLong(KEY_DL_ID, -1L),
            awaitPermission = s.getBoolean(KEY_AWAIT, false),
            installAttempted = s.getBoolean(KEY_ATTEMPTED, false),
        )
    }

    fun clear(ctx: Context) {
        sp(ctx).edit().clear().apply()
    }
}

internal object UpdatePrompt {
    private const val FILE = "ncm_update_prompt"
    private const val KEY_PROMPTED_CODE = "prompted_code"
    private const val KEY_CLICKED_CODE = "clicked_code"

    private var sessionShownCode = 0

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun promptedCode(ctx: Context): Int = sp(ctx).getInt(KEY_PROMPTED_CODE, 0)
    private fun clickedCode(ctx: Context): Int = sp(ctx).getInt(KEY_CLICKED_CODE, 0)

     
    fun visible(ctx: Context, code: Int): Boolean = when {
        code <= 0 -> false
        clickedCode(ctx) == code -> false
        sessionShownCode == code -> true
        else -> promptedCode(ctx) != code
    }

     
    fun markShown(ctx: Context, code: Int) {
        if (code <= 0 || sessionShownCode == code) return
        if (promptedCode(ctx) == code) return // 上次启动已弹过：本进程不再显示
        sessionShownCode = code
        sp(ctx).edit().putInt(KEY_PROMPTED_CODE, code).apply()
    }

     
    fun markClicked(ctx: Context, code: Int) {
        if (code <= 0) return
        if (sessionShownCode == code) sessionShownCode = 0
        sp(ctx).edit().putInt(KEY_CLICKED_CODE, code).apply()
    }
}
