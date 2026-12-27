package com.netmusiclite.update

import android.content.Context
import android.os.Build
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apk: String,
    val mirror: String?,
    val sha256: String,
    val changelog: String,
)

object UpdateChecker {

    sealed class Outcome {
        data class Available(val info: UpdateInfo) : Outcome()
        object UpToDate : Outcome()
        data class Error(val message: String) : Outcome()
    }

    enum class InstallResult { STARTED, HASH_MISMATCH, FILE_MISSING, NO_PERMISSION, INCOMPATIBLE }

    sealed class DownloadState {
        data class Running(val percent: Int) : DownloadState()
        object Done : DownloadState()
        data class Failed(val reason: String) : DownloadState()
    }

    val available = MutableStateFlow<UpdateInfo?>(null)

    suspend fun check(ctx: Context): Outcome = Outcome.UpToDate

    suspend fun checkQuietly(ctx: Context) {
        available.value = null
    }

    suspend fun checkPublish(ctx: Context): Outcome = Outcome.UpToDate

    fun installedVersionCode(ctx: Context): Int {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt()
        else @Suppress("DEPRECATION") pi.versionCode
    }

    fun installedVersionName(ctx: Context): String = runCatching {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
    }.getOrNull().orEmpty()

    fun downloadSources(info: UpdateInfo): List<String> = emptyList()

    fun enqueueDownload(ctx: Context, info: UpdateInfo, url: String): Long = -1L

    fun cancel(ctx: Context, id: Long) = Unit

    fun query(ctx: Context, id: Long): DownloadState =
        DownloadState.Failed("公开参考版未启用在线更新")

    fun downloadFile(ctx: Context): File =
        File(ctx.getExternalFilesDir(null), "update/unused.apk")

    fun verifyLocal(ctx: Context, info: UpdateInfo): Boolean = false

    fun install(ctx: Context, info: UpdateInfo): InstallResult = InstallResult.FILE_MISSING

    fun canInstall(ctx: Context): Boolean = false

    fun hasPromptedInstallPermission(ctx: Context): Boolean = true

    fun requestInstallPermissionOnce(ctx: Context): Boolean = false

    fun openInstallPermissionSettings(ctx: Context): Boolean = false
}
