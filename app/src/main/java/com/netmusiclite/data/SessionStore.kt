package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

 
object SessionStore {
    private lateinit var prefs: SharedPreferences

    fun init(ctx: Context) {
                prefs = ctx.getSharedPreferences("account_session", Context.MODE_PRIVATE)
    }

    private val deviceIdLock = Any()

    

    fun stableDeviceId(key: String, bootstrap: () -> String): String = synchronized(deviceIdLock) {
        // 极端时序：Store 还没 init 就被网络层用到（理论不发生）→ 不落盘，保持旧行为
        if (!::prefs.isInitialized) return bootstrap()
        prefs.getString(key, null)?.takeIf { it.isNotEmpty() }?.let { return it }
        val v = bootstrap()
        prefs.edit().putString(key, v).apply()
        v
    }

    

    var guestMode: Boolean
        get() = prefs.getBoolean("guest_mode", false)
        set(v) = prefs.edit().putBoolean("guest_mode", v).apply()

    

        var epoch: Int by mutableStateOf(0)
        private set

    var authToken: String?
        get() = prefs.getString("auth_token", null)
        set(v) = prefs.edit().putString("auth_token", v).apply()

    

    var tokenHint: String?
        get() = prefs.getString("token_hint", null)
        set(v) = prefs.edit().putString("token_hint", v).apply()

    var uid: Long
        get() = prefs.getLong("uid", 0L)
        set(v) = prefs.edit().putLong("uid", v).apply()

    var nickname: String
        get() = prefs.getString("nickname", "") ?: ""
        set(v) = prefs.edit().putString("nickname", v).apply()

    var avatarUrl: String
        get() = prefs.getString("avatar", "") ?: ""
        set(v) = prefs.edit().putString("avatar", v).apply()

    var vipType: Int
        get() = prefs.getInt("vip_type", 0)
        set(v) = prefs.edit().putInt("vip_type", v).apply()

    val loggedIn: Boolean get() = !authToken.isNullOrEmpty()

     
    fun accounts(): List<AccountEntry> {
        val s = prefs.getString("accounts", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(s)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AccountEntry(
                    o.getString("u"), o.optLong("id"), o.optString("n"), o.optString("a"),
                    o.optString("c").takeIf { it.isNotEmpty() },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveAccounts(list: List<AccountEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("u", it.authToken).put("id", it.uid).put("n", it.nickname)
                    .put("a", it.avatarUrl ?: "").put("c", it.tokenHint ?: "")
            )
        }
        prefs.edit().putString("accounts", arr.toString()).apply()
    }

    fun addAccount(e: AccountEntry) {
        val list = accounts().filter { it.uid != e.uid }.toMutableList()
        list.add(0, e)
        saveAccounts(list)
        
        guestMode = false
        epoch++
    }

    fun applyAccount(e: AccountEntry) {
        authToken = e.authToken; uid = e.uid; nickname = e.nickname; avatarUrl = e.avatarUrl ?: ""
        tokenHint = e.tokenHint
        val rest = accounts().filter { it.uid != e.uid }
        val merged = AccountEntry(e.authToken, e.uid, e.nickname, e.avatarUrl, e.tokenHint)
        saveAccounts(listOf(merged) + rest)

        guestMode = false
        epoch++
    }

    fun logoutCurrent() {
        authToken = null; uid = 0; nickname = ""; avatarUrl = ""; vipType = 0; tokenHint = null

        epoch++
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
