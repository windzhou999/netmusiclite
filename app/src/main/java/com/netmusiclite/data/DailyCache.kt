package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DailyCachePrefs {
    private var prefs: SharedPreferences? = null
    private val lock = Any()

    fun init(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences("daily_cache_prefs", Context.MODE_PRIVATE)
    }

    var enabled: Boolean
        get() = prefs?.getBoolean("enabled", false) ?: false
        set(value) { prefs?.edit()?.putBoolean("enabled", value)?.apply() }

    private fun autoMap(): MutableMap<Long, String> {
        val raw = prefs?.getString("auto_dates", null) ?: return mutableMapOf()
        return runCatching {
            val o = JSONObject(raw)
            buildMap {
                o.keys().forEach { key ->
                    val id = key.toLongOrNull() ?: return@forEach
                    val date = o.optString(key)
                    if (date.isNotEmpty()) put(id, date)
                }
            }.toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun saveAuto(map: Map<Long, String>) {
        val o = JSONObject()
        map.forEach { (id, date) -> o.put(id.toString(), date) }
        prefs?.edit()?.putString("auto_dates", o.toString())?.apply()
    }

    private fun manualSet(): MutableSet<Long> {
        val raw = prefs?.getString("manual_ids", null) ?: return mutableSetOf()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optLong(it).takeIf { id -> id > 0L } }.toMutableSet()
        }.getOrDefault(mutableSetOf())
    }

    private fun saveManual(set: Set<Long>) {
        val arr = JSONArray()
        set.forEach { arr.put(it) }
        prefs?.edit()?.putString("manual_ids", arr.toString())?.apply()
    }

     
    fun markAuto(id: Long, date: String) {
        if (id <= 0L) return
        synchronized(lock) {
            val manual = manualSet()
            if (id in manual) return
            val auto = autoMap()
            auto[id] = date
            saveAuto(auto)
        }
    }

     
    fun markManual(id: Long) {
        if (id <= 0L) return
        synchronized(lock) {
            val manual = manualSet()
            if (manual.add(id)) saveManual(manual)
            val auto = autoMap()
            if (auto.remove(id) != null) saveAuto(auto)
        }
    }

    fun isManual(id: Long): Boolean = synchronized(lock) { id in manualSet() }

     
    fun autoDates(): Map<Long, String> = synchronized(lock) { autoMap().toMap() }

    fun removeAuto(id: Long) {
        synchronized(lock) {
            val auto = autoMap()
            if (auto.remove(id) != null) saveAuto(auto)
        }
    }

    fun isEmpty(): Boolean = synchronized(lock) { autoMap().isEmpty() }
}

object DailyCacheManager {
    private lateinit var ctx: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var started = false
     
    @Volatile private var running = false

    fun start(context: Context) {
        if (started) return
        started = true
        ctx = context.applicationContext
        scope.launch {
            delay(1_500) // 错开冷启动首帧与启动热身
            DownloadStore.awaitReady()
            cleanup(todayKey())
            maybeCacheToday()
        }
    }

     
    fun requestCacheNow() {
        if (!started || running) return
        scope.launch {
            DownloadStore.awaitReady()
            cleanup(todayKey())
            maybeCacheToday()
        }
    }

    private suspend fun maybeCacheToday() {
        if (running) return
        if (!DailyCachePrefs.enabled) return
        if (!SessionStore.loggedIn || SessionStore.uid <= 0L) return
        if (!isWifi()) return
        running = true
        try {
            val today = todayKey()
            val songs = runCatching { MusicGateway.dailyRecommend() }.getOrDefault(emptyList())
            if (songs.isEmpty()) return
            DownloadStore.enqueue(songs, autoDate = today)
        } finally {
            running = false
        }
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun isWifi(): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(false)

    private fun cleanup(today: String) {
        val auto = DailyCachePrefs.autoDates()
        if (auto.isEmpty()) return
        auto.forEach { (id, date) ->
            if (date < today && !DailyCachePrefs.isManual(id)) {
                runCatching { DownloadStore.delete(id) }
                DailyCachePrefs.removeAuto(id)
            }
        }
    }
}
