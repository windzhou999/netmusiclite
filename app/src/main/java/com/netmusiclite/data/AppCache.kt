package com.netmusiclite.data

import android.content.Context
import coil.Coil
import coil.EventListener
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal object AppCache : EventListener {
    private const val LIMIT_BYTES = 5L * 1024 * 1024
    private val checks = Channel<Unit>(Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val app = context.applicationContext
        val loader = ImageLoader.Builder(app)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .eventListener(this)
            .build()
        Coil.setImageLoader(loader)
        installed = true
        scope.launch {
            checkCache(app, loader)
            for (request in checks) {
                delay(1500)
                checkCache(app, loader)
            }
        }
    }

    override fun onSuccess(request: ImageRequest, result: SuccessResult) {
        if (result.dataSource == DataSource.NETWORK) requestCheck()
    }

    fun requestCheck() {
        checks.trySend(Unit)
    }

    @Suppress("DEPRECATION")
    private fun checkCache(app: Context, loader: ImageLoader) {
        try {
            val prefs = app.getSharedPreferences("cache_maintenance", Context.MODE_PRIVATE)
            val updated = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
            val firstRun = prefs.getLong("last_update", -1L) != updated
            val disk = loader.diskCache
            val imageDir = disk?.directory?.toFile()
            val temporary = app.cacheDir.listFiles()?.filter { it != imageDir } ?: return
            val size = (disk?.size ?: 0L) + temporary.sumOf { entry ->
                entry.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            if (!firstRun && size < LIMIT_BYTES) return
            disk?.clear()
            val cleared = temporary.map { entry ->
                if (entry.name == "recognize.m4a" && entry.lastModified() >= startedAt) true
                else entry.deleteRecursively()
            }.all { it }
            if (cleared && firstRun) prefs.edit().putLong("last_update", updated).apply()
        } catch (failure: Exception) {
            CrashLogger.step("cache maintenance: ${failure.javaClass.simpleName}")
        }
    }

    private val startedAt = System.currentTimeMillis()
}
