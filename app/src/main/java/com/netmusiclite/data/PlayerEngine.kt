package com.netmusiclite.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

enum class PlayMode(val label: String) {
    LOOP("循环播放"), SHUFFLE("随机播放"), SINGLE("单曲循环"), HEART("心动模式");
    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]
}

object PlayerEngine {
    private lateinit var appCtx: Context
    private var am: AudioManager? = null
    private var pm: android.os.PowerManager? = null
    private var focusReq: AudioFocusRequest? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    

    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableStateOf(-1)
        private set
    var current by mutableStateOf<Song?>(null)
        private set
    

    var playbackLive by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set

    private var _positionMs by mutableStateOf(0L)

    

    var positionMs: Long
        get() = _positionMs
        private set(value) {
            _positionMs = value
            positionSnapshot = value
        }

    

    @Volatile
    var positionSnapshot: Long = 0L
        private set

    var durationMs by mutableStateOf(0L)
        private set
    var loading by mutableStateOf(false)
        private set
    var errorMsg by mutableStateOf<String?>(null)
        private set
    var playMode by mutableStateOf(PlayMode.LOOP)
        private set
    private var pendingSeekMs = 0L
    private val likes = LikeRepository(scope) { android.widget.Toast.makeText(appCtx, it, 0).show() }
    val likedIds: Set<Long> get() = likes.likedIds

    

    var skipDirection: Int = 1
        private set

    

    private var switchReportType: String? = null
    private var switchFormerId = 0L
    private var switchAuto = false

     
    internal fun markSwitchType(type: String) {
        switchReportType = type
    }

    private var player: ExoPlayer? = null

    internal fun lyricPositionMs(): Long =
        if (isPlaying && !loading) player?.currentPosition ?: positionMs else positionMs
    private val loudnessAudioProcessor = LoudnessAudioProcessor()
    private val equalizerAudioProcessor = EqualizerAudioProcessor()
    private var sleepGain = 1f
    

    private var duckGain = 1f
     
    @Volatile
    private var userGain = 1f
     
    @Volatile
    private var streamVolumeLocked = false
     
    private var resumeOnFocusGain = false
    private var activeMediaId: String? = null
    private var activeReadySeq = -1
    private var activeCompletionSeq = -1
    private var activeErrorSeq = -1
    private var initialized = false
     
    private var stateLoaded = false
    

    private var prepareIntent: PreparePlayIntent = PreparePlayIntent.PLAY
    

    private var fgWanted = false

    

    private var fgHoldUntil = 0L
    private var fgHoldJob: Job? = null

     
    private const val FG_HOLD_MS = 2 * 60_000L

    

    private var lastPauseRt = 0L

    
    

    private var screenOnRt = 0L

     
    private var processStartRt = 0L

    // 亮屏/冷启动时间窗常量已统一收口到 PlaybackResumeGate（PlaybackControlPolicy.kt）

    

    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(ctx: Context?, i: android.content.Intent?) {
            when (i?.action) {
                android.content.Intent.ACTION_SCREEN_ON -> {
                    screenOnRt = android.os.SystemClock.elapsedRealtime()
                    
                    
                    //   「暂停后亮屏自己响」回归）。代价：抬手看表后再戴回耳机不自动续播。
                    if (headsetAvrcpPauseRt != 0L) {
                        headsetAvrcpPauseRt = 0L
                        android.util.Log.i("PlayDiag", "headset-avrcp cleared reason=screen-on")
                    }
                }
                // 熄屏：窗口关闭（当前状态一律以 PowerManager 的 isInteractive 为准）
                android.content.Intent.ACTION_SCREEN_OFF -> screenOnRt = 0L
                android.content.Intent.ACTION_USER_PRESENT ->
                    // 解锁/抬手亮屏：部分 ROM 只发这一个，不补 SCREEN_ON。别覆盖更早的 SCREEN_ON 时刻
                    if (screenOnRt == 0L) screenOnRt = android.os.SystemClock.elapsedRealtime()
                else -> {}
            }
            android.util.Log.i(
                "PlayDiag",
                "screen action=${i?.action} interactive=${screenInteractive()} " +
                    "playing=$isPlaying pw=${player?.playWhenReady} loading=$loading",
            )
        }
    }

    private val exoPlayerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isActiveMedia()) return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    loading = true
                    isPlaying = false
                    updateMediaSession()
                }
                Player.STATE_READY -> onPlayerReady(loadSeq)
                Player.STATE_ENDED -> handleCompletion(loadSeq)
            }
        }

        override fun onIsPlayingChanged(isPlayingNow: Boolean) {
            if (!isActiveMedia()) return
            isPlaying = isPlayingNow
            ListeningTotal.update(appCtx, isPlayingNow)
            updateMediaSession()
        }

        override fun onPlayerError(error: PlaybackException) {
            val seq = loadSeq
            if (!isActiveMedia() || activeErrorSeq == seq) return
            
            failLoad(seq, ReasonCode.append("播放失败(${error.errorCode})", ReasonCode.playback(error.errorCode)))
        }
    }
    private var ticker: Job? = null

    

    private val tickerWake =
        kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var loadSeq = 0
    private var mediaSession: MediaSession? = null
    

    private var sessionMetaKey: String? = null
    
    // 结算点 = 切歌 / 播完（含单曲循环每遍）/ 长暂停兜底，整段会话汇总上报一条。
    
    //   （旧版每 30s 分片上报导致听一次涨十几次）。同理不能"暂停即结算"——
    //   那会让同一首分两段听会计 2 次；也不能置永久标记只报一次——续听的时长会被丢弃。
    
    //   切歌时一次报出 —— 数据不丢、日志条数不增。
    private var listenAccSec = 0f
    private var lastTickRt = 0L   // 上次 ticker 的 elapsedRealtime：算真实增量用
    private var lastActiveRt = 0L // 上次处于播放态的 elapsedRealtime：长暂停判定用
    

    private var lastPersistRt = 0L
    

    private var startPending = false

    

    private const val PAUSE_FLUSH_MS = 30 * 60_000L

     
    private var autoSkipStreak = 0

    

    private fun flushListen() {
        val song = current ?: return
        if (song.id <= 0) { listenAccSec = 0f; return } // 本地歌曲无云端统计
        val secs = listenAccSec.toInt()
        if (secs < 1) return
        listenAccSec = 0f
        val withStart = startPending
        startPending = false
        scope.launch {
            val ok = runCatching { MusicGateway.scrobble(song.id, secs, withStart) }.getOrDefault(false)
            if (ok) {
                PageCache.invalidateRecord() // 刚听完的进排行缓存失效：进页即见最新次数
            } else if (current?.id == song.id) {
                listenAccSec += secs // 还账（切了歌就不还，避免把 A 的时长记到 B 头上）
                startPending = true
            }
        }
    }
    
    // 自动续播时间窗常量已收口到 PlaybackResumeGate.HEADSET_RESUME_WINDOW_MS

    

    private var headsetAutoPauseRt = 0L

    

    private var headsetAvrcpPauseRt = 0L

    

    private var roomLocalPause = false

     
    private var pendingRoomCatchUp = false

    

    private fun pauseForHeadset() {
        headsetAutoPauseRt = android.os.SystemClock.elapsedRealtime()
        headsetAvrcpPauseRt = 0L
        if (GroupSession.active) {
            roomLocalPause = true
            // FLT 房另有自己的屏蔽位（其轮询按 !fltLocalPause 传 enforcePlay）
            if (GroupSession.fltMode) GroupSession.fltLocalPause = true
            android.util.Log.i(
                "PlayDiag",
                "headset pause local-only room=${if (GroupSession.fltMode) "flt" else "duo"}",
            )
        }
        pauseInternal(userIntent = false)
    }

     
    private fun isHeadsetOutput(dev: android.media.AudioDeviceInfo): Boolean = when (dev.type) {
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
        android.media.AudioDeviceInfo.TYPE_HEARING_AID -> true
        // LE Audio（API 31+，入耳检测的新款 TWS 多走这条）
        android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
        android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER -> android.os.Build.VERSION.SDK_INT >= 31
        else -> false
    }

     
    private fun hasHeadsetOutput(): Boolean = runCatching {
        am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { isHeadsetOutput(it) } == true
    }.getOrDefault(false)

    

    private val headsetDeviceCallback = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>) {
            val headsets = addedDevices.filter { isHeadsetOutput(it) }
            if (headsets.isEmpty()) return
            android.util.Log.i(
                "PlayDiag",
                "headset added=${headsets.joinToString { it.type.toString() }} " +
                    "armed=${headsetAutoPauseRt != 0L} playing=$isPlaying",
            )
            if (!headsetResumePending()) return
            playInternal(userIntent = false, source = PlaybackCommandSource.HEADSET_ROUTE)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>) {
            val headsets = removedDevices.filter { isHeadsetOutput(it) }
            if (headsets.isEmpty()) return
            android.util.Log.i(
                "PlayDiag",
                "headset removed=${headsets.joinToString { it.type.toString() }} " +
                    "playing=$isPlaying armed=${headsetAutoPauseRt != 0L}",
            )
        }
    }

     
    private fun headsetResumePending(): Boolean {
        val armedAt = headsetAutoPauseRt
        if (armedAt == 0L) return false
        if (!PlaybackResumeGate.isWithinHeadsetResumeWindow(armedAt, android.os.SystemClock.elapsedRealtime())) {
            headsetAutoPauseRt = 0L
            return false
        }
        return true
    }

    

    private fun consumeHeadsetResume(source: PlaybackCommandSource): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        
        if (headsetResumePending()) {
            if (source != PlaybackCommandSource.HEADSET_ROUTE && !hasHeadsetOutput()) return false
            val dt = now - headsetAutoPauseRt
            headsetAutoPauseRt = 0L
            headsetAvrcpPauseRt = 0L
            android.util.Log.i("PlayDiag", "headset-resume allow from=${source.tag} after=${dt}ms")
            return true
        }
        
        //   只认系统媒体通道，且必须耳机仍在输出口；UI 来源不走这里。
        if (!source.isSystemMediaChannel) return false
        val armedAt = headsetAvrcpPauseRt
        if (armedAt == 0L) return false
        val dt = now - armedAt
        if (!PlaybackResumeGate.isWithinHeadsetResumeWindow(armedAt, now) || !hasHeadsetOutput()) {
            headsetAvrcpPauseRt = 0L
            android.util.Log.i(
                "PlayDiag",
                "headset-avrcp drop from=${source.tag} after=${dt}ms headset=${hasHeadsetOutput()}",
            )
            return false
        }
        headsetAvrcpPauseRt = 0L
        android.util.Log.i("PlayDiag", "headset-avrcp resume allow from=${source.tag} after=${dt}ms")
        return true
    }

    private val noisyReceiver = object : android.content.BroadcastReceiver() {
        // 耳机拔出 / 蓝牙音频断开 → 系统发 BECOMING_NOISY，对齐系统行为自动暂停。
        // 同时记下自动续播资格：耳机接回来时由 [headsetDeviceCallback] 续播。
        override fun onReceive(ctx: Context?, i: android.content.Intent?) {
            val audible = isPlaying || player?.playWhenReady == true
            android.util.Log.i(
                "PlayDiag",
                "becoming noisy audible=$audible playing=$isPlaying loading=$loading",
            )
            if (!audible) return
            pauseForHeadset()
        }
    }

    

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        
        if (processStartRt == 0L) processStartRt = android.os.SystemClock.elapsedRealtime()
        LoudnessPrefs.init(appCtx)
        loudnessAudioProcessor.setEnabled(LoudnessPrefs.enabled)
        EqualizerPrefs.init(appCtx)
        equalizerAudioProcessor.setGains(EqualizerPrefs.gains.toIntArray())
        am = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        pm = appCtx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        stateFile = java.io.File(appCtx.filesDir, "player_state.json")
    }

    

    private fun screenInteractive(): Boolean = pm?.isInteractive ?: true

    

    fun preloadState() {
        if (!::appCtx.isInitialized || stateLoaded) return
        stateLoaded = true
        // 启动窗口内不做任何磁盘 I/O：恢复状态移到后台线程解析，再回主线程应用
        scope.launch(Dispatchers.IO) { restoreState() }
    }

     
    fun warmUp() {
        if (initialized) return
        initialized = true
        appCtx.registerReceiver(
            noisyReceiver,
            android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
        )
        
        //   注册在主线程（与 ExoPlayer/MediaSession 同 Looper），避免跨线程状态竞争。
        runCatching {
            am?.registerAudioDeviceCallback(
                headsetDeviceCallback,
                android.os.Handler(android.os.Looper.getMainLooper()),
            )
        }
        
        //   注册屏幕开关/解锁广播，**只记录时刻、不驱动播放**（见 [screenReceiver] / [shouldBlockSystemResume]）。
        //   API 33+ 用 RECEIVER_NOT_EXPORTED 显式声明「系统广播、无第三方可投递」；
        //   低版本走两参重载。注册失败（极少数 ROM 限制）不影响主流程，闸门退化为冷启动窗口一种判据。
        runCatching {
            val screenFilter = android.content.IntentFilter().apply {
                addAction(android.content.Intent.ACTION_SCREEN_ON)
                addAction(android.content.Intent.ACTION_SCREEN_OFF)
                addAction(android.content.Intent.ACTION_USER_PRESENT)
            }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(screenReceiver, screenFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appCtx.registerReceiver(screenReceiver, screenFilter)
            }
        }
        preloadState() // 兜底：极端时序下 ensurePlayer 先于 AppNav 调到这里
        // ExoPlayer 构建（内部扫解码器列表，W5 上 50-150ms）移出主线程：预热发生在启动后 300ms
        // —— 正是用户开始滑动的窗口，主线程构建会直接堵死输入。显式 setLooper(Main) 保证
        // 构建在 Default 线程也合规（listener 回调全部投递主线程）；构建完成后回主线程
        // 赋值并建 MediaSession（MediaSession 必须在主线程构建）。
        scope.launch(Dispatchers.Default) {
            val p = buildExoPlayer()
            withContext(Dispatchers.Main) {
                if (player == null) {
                    configPlayer(p)
                    player = p
                    initMediaSession()
                } else {
                    p.release() // 极端时序：ensurePlayer 已同步补建
                }
            }
        }
        ticker = scope.launch {
            while (isActive) {
                
                
                //   （PAUSE_FLUSH_MS = 30min），10s 采样绰绰有余。
                //   旧版无条件 delay(500) ⇒ App 一起来就每 0.5s 唤醒一次，待机白耗电。
                //   起播由 tickerWake 立刻打断这段长延时，不会「点播放后干等 10s」。
                if (player?.isPlaying == true) {
                    
                    //   屏幕不亮时没有任何观察者在看这个 500ms 的进度值（进度条/歌词都在
                    //   后台组合里），纯属白唤醒；亮屏瞬间最多滞后 2s，下一拍即修正。
                    //   熄屏听歌是手表的主要使用形态，这一档收益直接落在续航上。
                    delay(if (screenInteractive()) 500L else 2_000L)
                } else {
                    // 起播信号到了就立刻返回；否则等满 10s 再走一轮。
                    // ⚠ 别用 select{onTimeout}：新版协程里 onTimeout 已 deprecated（编译报 e:）。
                    kotlinx.coroutines.withTimeoutOrNull(10_000L) { tickerWake.receive() }
                }
                val p = player
                val now = android.os.SystemClock.elapsedRealtime()
                if (p == null) { lastTickRt = now; continue }
                ListeningTotal.update(appCtx, p.isPlaying)
                runCatching {
                    if (p.isPlaying) {
                        positionMs = p.currentPosition
                        val d = p.duration
                        if (d > 0L && d != C.TIME_UNSET) durationMs = d
                        
                        //   落盘」，播一小时原本 720 次；而暂停 / 切歌 / 载歌 / 退出都会
                        //   单独落盘（pauseInternal、load、persistState 调用点），这里只
                        //   兜「播放中被直接杀进程」的粒度，30s 足够。
                        if (now - lastPersistRt >= 30_000L) {
                            lastPersistRt = now
                            persistState()
                        }
                        // 真实收听秒数：按挂钟差累计（delay(500) 有调度/休眠漂移，固定 +0.5 会少计）；
                        // 单次增量夹 30s 上限防系统时钟跳变虚增
                        listenAccSec += (now - lastTickRt).coerceIn(0L, 30_000L) / 1000f
                    } else if (listenAccSec >= 1f && now - lastActiveRt >= PAUSE_FLUSH_MS) {
                        flushListen() // 长暂停兜底结算：挂机/遗忘后不结算就只剩落盘数据
                    }
                }
                if (p.isPlaying) lastActiveRt = now
                lastTickRt = now
            }
        }
        // 红心列表同步不在预热期拉：回包重组会撞上冷启动后的滑动窗口，由 AppRoot 启动任务错峰调用
    }

    

    private fun ensurePlayer(): ExoPlayer {
        warmUp()
        return player ?: buildExoPlayer().also { exo ->
            configPlayer(exo)
            player = exo
        }
    }

    

    private fun buildExoPlayer(): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(appCtx) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink? = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(equalizerAudioProcessor, loudnessAudioProcessor))
                .build()
        }
        return ExoPlayer.Builder(appCtx, renderersFactory)
            .setLooper(android.os.Looper.getMainLooper())
            .build()
    }

     
    private fun configPlayer(exo: ExoPlayer) {
        val attributes = androidx.media3.common.AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        // Keep the existing requestFocus() path; ExoPlayer must not request focus a second time.
        exo.setAudioAttributes(attributes, false)
        // 播放期持有 CPU/WiFi 锁（配 WAKE_LOCK 权限）：手表熄屏流媒体不断流
        exo.setWakeMode(C.WAKE_MODE_NETWORK)
        exo.volume = playerGain()
        exo.addListener(exoPlayerListener)
    }

    // ---------- 播放状态持久化：重进 App 显示上次退出时正在播的歌 ----------
    private lateinit var stateFile: java.io.File

    private fun songJson(s: Song) = org.json.JSONObject()
        .put("id", s.id).put("t", s.title).put("ar", s.artist).put("arid", s.artistId)
        .put("al", s.album).put("alid", s.albumId).put("dt", s.durationMs)
        .put("cv", s.coverUrl ?: "")

    private fun songFrom(o: org.json.JSONObject) = Song(
        o.optLong("id"), o.optString("t"), o.optString("ar"), o.optLong("arid"),
        o.optString("al"), o.optLong("alid"), o.optInt("dt"),
        o.optString("cv").ifEmpty { null },
    )

    private val stateExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

     
    private fun persistState() {
        val cur = current ?: return
        val q = queue
        val idx = index
        val pos = positionMs
        val mode = playMode
        val stream = streamSource
        stateExecutor.execute {
            runCatching {
                val arr = org.json.JSONArray()
                q.forEach { arr.put(songJson(it)) }
                stateFile.writeText(
                    org.json.JSONObject()
                        .put("current", songJson(cur))
                        .put("queue", arr)
                        .put("index", idx)
                        .put("position", pos)
                        .put("mode", mode.name)
                        .put("stream", stream.name)
                        // 未上报的收听秒数随存档落盘：进程被杀后重启可续接，切歌时一次报出
                        .put("listenSong", if (cur.id > 0) cur.id else 0L)
                        .put("listenSec", listenAccSec.toDouble())
                        .toString()
                )
            }
        }
    }

     
    private fun restoreState() {
        // 在 Dispatchers.IO 上调用：解析完成后回主线程应用 Compose 状态
        runCatching {
            if (!stateFile.exists()) return
            val j = org.json.JSONObject(stateFile.readText())
            val cur = songFrom(j.getJSONObject("current"))
            val q = ArrayList<Song>()
            j.optJSONArray("queue")?.let { arr ->
                for (i in 0 until arr.length()) runCatching { q.add(songFrom(arr.getJSONObject(i))) }
            }
            val idx = j.optInt("index", 0)
            val pos = j.optLong("position", 0L)
            val mode = runCatching { PlayMode.valueOf(j.optString("mode", "LOOP")) }
                .getOrDefault(PlayMode.LOOP)
            val stream = runCatching { StreamSource.valueOf(j.optString("stream", "NONE")) }
                .getOrDefault(StreamSource.NONE)
                // 旧版本存档没有 stream 字段：HEART 模式的队列就是心动流，补上否则退化成普通循环
                .let { s -> if (s == StreamSource.NONE && mode == PlayMode.HEART) StreamSource.HEART else s }
            // 被杀进程前的未上报收听时长：同一首歌才续接（换歌/本地歌不续）
            val lsSong = j.optLong("listenSong", 0L)
            val lsSec = j.optDouble("listenSec", 0.0).toFloat()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                queue = q
                index = idx
                current = cur
                positionMs = pos
                durationMs = cur.durationMs.toLong()
                
                //   只由 load(startAtMs) 赋值。恢复存档时写进去，会让上次进度一直存活到下一首
                //   歌载入 —— 重启后点「下一首」或从搜索点新歌都会继承上一首的进度，越界时被
                //   结尾 15s 缓冲夹到歌尾就是「没播完自动跳下一首」。重启后的续播由 playInternal
                //   显式把 positionMs 传给 load 完成，不依赖这里。
                playMode = mode
                if (lsSong > 0 && cur.id == lsSong) listenAccSec = lsSec
                resetStream(stream, q)
            }
        }
    }

    fun refreshLikes() = likes.refreshLikes()
    fun clearLikes() = likes.clearLikes()
    fun toggleLike(song: Song, cloudUserId: Long = 0L, onResult: ((Boolean) -> Unit)? = null) =
        likes.toggleLike(song, cloudUserId, onResult)
    fun isLiked(id: Long) = likes.isLiked(id)

    // ---------- 队列 ----------
    

    enum class StreamSource { NONE, HEART, FM }

    var streamSource = StreamSource.NONE
        private set

    

    private val streamMutex = Mutex()
    private var streamCooldownUntil = 0L

    

    private val recentIds = ArrayDeque<Long>()
    private val recentSet = HashSet<Long>()

    private fun remember(id: Long) {
        if (!recentSet.add(id)) return
        recentIds.addLast(id)
        if (recentIds.size > 500) recentSet.remove(recentIds.removeFirst())
    }

    private fun resetStream(src: StreamSource, songs: List<Song>) {
        streamSource = src
        streamCooldownUntil = 0
        recentIds.clear()
        recentSet.clear()
        songs.forEach { remember(it.id) }
    }

    fun playQueue(
        songs: List<Song>,
        startIndex: Int,
        stream: StreamSource = StreamSource.NONE,
        mode: PlayMode? = null,
        roomSongs: List<Song>? = null,
    ) {
        // 搜索等单曲入口只提交点击项。歌单显式传递未筛选的源列表。
        if (GroupSession.active && stream == StreamSource.NONE && songs.isNotEmpty()) {
            val selected = songs[startIndex.coerceIn(songs.indices)]
            if (selected.id > 0L) {
                GroupSession.addMultiToRoomQueue(roomSongs ?: listOf(selected))
                if (GroupSession.canControlRoom) {
                    val at = queue.indexOfFirst { it.id == selected.id }
                    if (at >= 0) playAt(at)
                }
                return
            }
        }
        // 只剔除 id=0 的解析残缺项；负 id 是本地音乐，必须保留
        val clean = songs.filter { it.id != 0L }
        if (clean.isEmpty()) return
        if (mode != null && mode != PlayMode.HEART) {
            playMode = mode
        }
        val target = startIndex.coerceIn(0, clean.lastIndex)
        
        if (stream == streamSource && isTapOnCurrentItem(target, clean, sameQueueRequired = true)) {
            android.util.Log.i(
                "PlayDiag",
                "playQueue ignored (same queue & current item) index=$target song=${clean[target].id} " +
                    "playing=$isPlaying pw=${player?.playWhenReady}",
            )
            return
        }
        skipDirection = 1 // 新队列首曲按「前进」方向入场
        queue = clean
        resetStream(stream, clean)
        playedHistory.clear() // 新播放上下文：随机历史不跨队列携带
        playAt(target, recordHistory = false)
    }

    fun playOne(song: Song) = playQueue(listOf(song), 0)

    

    

    fun appendToQueue(song: Song) {
        if (song.id == 0L) return
        if (queue.isEmpty() || index < 0) { playOne(song); return }
        if (song.id > 0L && queue.any { it.id == song.id }) return
        queue = queue + song
        remember(song.id)
    }

    

    fun playNextInQueue(song: Song) = playNextInQueue(listOf(song))

    

    fun playNextInQueue(songs: List<Song>) {
        val clean = songs.filter { it.id != 0L }
        if (clean.isEmpty()) return
        if (queue.isEmpty() || index < 0) { playQueue(clean, 0); return }
        val list = queue.toMutableList()
        var cur = index
        var insertAt = (cur + 1).coerceIn(0, list.size)
        var added = 0
        for (song in clean) {
            val existing = if (song.id > 0L) list.indexOfFirst { it.id == song.id } else -1
            if (existing == cur) continue // 正在播的那首不搬（搬走会让 index 指向别的歌）
            if (existing >= 0) {
                list.removeAt(existing)
                // 移除点落在当前歌之前 → 当前歌与插入位一起前移；
                // 落在 [当前歌, 插入位) 之间 → 只把插入位前移
                if (existing < cur) { cur -= 1; insertAt -= 1 }
                else if (existing < insertAt) { insertAt -= 1 }
            }
            val at = insertAt.coerceIn(0, list.size)
            list.add(at, song)
            insertAt = at + 1
            added++
            remember(song.id)
        }
        if (added == 0) return
        index = cur
        queue = list
        // 随机模式的预排计划按**下标**存，插队后必须重抽，否则预加载目标与实播对不上。
        // 但「下一首播放」的插队歌不能只靠重抽碰运气 —— 随机模式下它们必须钉在计划最前，
        // 否则用户插的歌永远不一定被播到（「随机模式下一首播放不生效」的根因）。
        // 插入块在最终队列里始终是 [cur+1 .. cur+added]（循环里已被移除/前移修正过），
        // 直接按这个区间钉优先序，避免记录过程中下标漂移。
        if (playMode == PlayMode.SHUFFLE && queue.size > 1) {
            resetShuffle((1..added).map { cur + it })
        }
    }

    

    fun removeFromQueue(i: Int): Boolean {
        if (i !in queue.indices) return false
        val wasCurrent = i == index
        queue = queue.toMutableList().also { it.removeAt(i) }
        when {
            queue.isEmpty() -> {
                index = -1
                current = null
                pauseAction()
            }
            wasCurrent -> {
                index = i.coerceAtMost(queue.lastIndex)
                playAt(index)
            }
            i < index -> index -= 1
        }
        if (playMode == PlayMode.SHUFFLE) resetShuffle()
        return true
    }

    

    fun insertAt(at: Int, song: Song) {
        if (song.id <= 0L) return
        if (queue.any { it.id == song.id }) return
        val pos = at.coerceIn(0, queue.size)
        queue = queue.toMutableList().also { it.add(pos, song) }
        if (index >= 0 && pos <= index) index += 1
        // 插入点即「下一首」语义（一起听加歌固定 index+1）：随机模式下钉为下一首，同 [playNextInQueue]
        if (playMode == PlayMode.SHUFFLE && queue.size > 1) resetShuffle(listOf(pos))
    }

    
    

    private val playedHistory = ArrayDeque<Song>()
    private const val PLAYED_HISTORY_MAX = 100

    private fun pushPlayedHistory(song: Song) {
        if (song.id == 0L) return
        playedHistory.addLast(song)
        while (playedHistory.size > PLAYED_HISTORY_MAX) playedHistory.removeFirst()
    }

    

    fun playAt(i: Int) {
        if (isTapOnCurrentItem(i)) {
            android.util.Log.i(
                "PlayDiag",
                "playAt ignored (same current item) index=$i song=${current?.id} playing=$isPlaying",
            )
            return
        }
        playAt(i, recordHistory = true)
    }

    

    private fun isTapOnCurrentItem(
        at: Int,
        songs: List<Song>? = null,
        sameQueueRequired: Boolean = false,
    ): Boolean {
        val list = songs ?: queue
        if (at !in list.indices) return false
        // 同队列项：下标相同、当前曲也确实是它
        if (at != index) return false
        if (current?.id != list[at].id) return false
        if (sameQueueRequired && !isSameQueueIds(list)) return false
        // 正在载入这首：别再触发一次载歌（那等于从头缓冲），交给在途的 load 走完
        if (loading) return true
        val p = player ?: return false
        // 已经播到结尾（STATE_ENDED）：用户点它就是「想再听一遍」，放行重新载入
        if (p.playbackState == Player.STATE_ENDED) return false
        // 播放器里没有载入项（载入失败/切歌间隙被清空）：必须真正载一次，不能吞掉
        if (activeMediaId == null || p.currentMediaItem == null) return false
        return true
    }

     
    private fun isSameQueueIds(songs: List<Song>): Boolean {
        if (songs.size != queue.size) return false
        for (k in songs.indices) if (songs[k].id != queue[k].id) return false
        return true
    }

    private fun playAt(i: Int, recordHistory: Boolean, advancing: Boolean = false) {
        if (queue.isEmpty()) return
        
        if (switchReportType == null) switchReportType = "GOTO"
        // 前进切歌前记历史；目标就是当前歌（重播）时不记，回退导航传 false
        if (recordHistory) {
            val target = queue.getOrNull(i)
            current?.takeIf { it != target }?.let { pushPlayedHistory(it) }
        }
        index = i
        // 正常推进保留剩余随机顺序和插队项，手动点歌或回退才重排。
        if (!advancing) resetShuffle()
        load(queue[i])
        maybePrefetch() // 提前补流：让「下一首」几乎总是即时的，不必等网络
    }

     
    internal fun syncRoomQueueSnapshot(songs: List<Song>, currentSongId: Long) {
        queue = songs
        val idx = songs.indexOfFirst { it.id == currentSongId }
        if (idx >= 0) index = idx
        if (playMode == PlayMode.SHUFFLE && queue.size > 1) resetShuffle()
    }

     
    internal fun appendRoomSongs(songs: List<Song>) {
        val fresh = roomAdditions(queue, songs)
        if (fresh.isEmpty()) return
        queue = queue + fresh
        fresh.forEach { remember(it.id) }
        if (playMode == PlayMode.SHUFFLE && queue.size > 1 && navigation.isEmpty()) resetShuffle()
    }

     
    internal fun patchCurrentMetadata(song: Song) {
        if (current?.id != song.id) return
        current = song
        if (song.durationMs > 0) durationMs = song.durationMs.toLong()
        updateMediaSession()
    }

     
    internal fun restoreMode(mode: PlayMode) {
        playMode = mode
        if (playMode == PlayMode.SHUFFLE && queue.size > 1) resetShuffle()
        else if (!navigation.isEmpty()) navigation.clear()
    }

    @androidx.annotation.VisibleForTesting
    internal fun setTestPlaybackState(
        song: Song?,
        positionMs: Long = 0L,
        durationMs: Long = song?.durationMs?.toLong() ?: 0L,
        playing: Boolean = false,
    ) {
        current = song
        this.positionMs = positionMs
        this.durationMs = durationMs
        isPlaying = playing
    }

    @androidx.annotation.VisibleForTesting
    internal fun setTestPositionMs(ms: Long) {
        positionMs = ms
    }

    fun toggle() {
        val p = player
        if (p?.isPlaying == true || p?.playWhenReady == true) {
            pauseAction(PlaybackCommandSource.TOGGLE)
        } else {
            playAction(PlaybackCommandSource.TOGGLE)
        }
    }

    

    fun playAction(source: PlaybackCommandSource = PlaybackCommandSource.UI) =
        playInternal(userIntent = true, source = source)

    private fun shouldBlockSystemResume(source: PlaybackCommandSource): Boolean {
        val headsetResumeAllowed = consumeHeadsetResume(source)
        val blocked = PlaybackResumeGate.blockReason(
            source = source,
            nowRt = android.os.SystemClock.elapsedRealtime(),
            processStartRt = processStartRt,
            screenOnRt = screenOnRt,
            screenInteractive = screenInteractive(),
            hasHeadsetOutput = hasHeadsetOutput(),
            headsetResumeAllowed = headsetResumeAllowed,
        ) ?: return false
        android.util.Log.i(
            "PlayDiag",
            "blocked auto-play from=${source.tag} reason=$blocked playing=$isPlaying " +
                "pw=${player?.playWhenReady} loading=$loading index=$index song=${current?.id}",
        )
        return true
    }

    private fun playInternal(userIntent: Boolean, source: PlaybackCommandSource = PlaybackCommandSource.UI) {
        
        //   否则一次被丢弃的系统 PLAY 会把「暂停意图」清掉，下一次 load 的 READY 反而自动出声。
        if (shouldBlockSystemResume(source)) {
            isPlaying = player?.isPlaying == true
            return
        }
        // 用户主动起播（界面/播放键/手势/通知）= 事务结束，撤销自动续播资格；
        // 只有系统会话（mediaSession/media3）与耳机重连/焦点通道保留，供后续判定使用
        val wasRoomLocalPause = roomLocalPause
        if (!source.preservesHeadsetResumeState) {
            headsetAutoPauseRt = 0L
            headsetAvrcpPauseRt = 0L
            roomLocalPause = false
        }
        
        if (userIntent) resumeOnFocusGain = false
        // 房间内「耳机摘下只停本机」之后的任何一次成功起播：戴上即追平对方进度
        if (wasRoomLocalPause) {
            roomLocalPause = false
            pendingRoomCatchUp = true
        }
        
        prepareIntent = PreparePlayIntent.PLAY
        android.util.Log.i(
            "PlayDiag",
            "play from=${source.tag} user=$userIntent gapMs=${android.os.SystemClock.elapsedRealtime() - lastPauseRt} " +
                "queue=${queue.size} index=$index playing=$isPlaying loading=$loading",
        )
        val p = player
        if (p == null) {
            current?.let { load(it, startAtMs = positionMs) }
            return
        }
        if (p.currentMediaItem == null || activeMediaId == null) {
            current?.let { load(it, startAtMs = positionMs) }
            return
        }
        runCatching {
            val wasEnded = p.playbackState == Player.STATE_ENDED
            if (wasEnded) {
                activeCompletionSeq = -1
                p.seekTo(0L)
            }
            if (!p.playWhenReady || wasEnded) {
                
                //   用户显式点播照旧放行 —— 个别 ROM 会误拒焦点，不能因此让「点了不响」。
                if (requestFocus() || userIntent) {
                    fgWanted = true
                    p.play()
                    isPlaying = p.isPlaying

                    if ((userIntent || source.preservesHeadsetResumeState) && GroupSession.fltMode) {
                        GroupSession.onFltUserResume()
                    }
                    
                    //   playInternal(userIntent=false)，旧版无条件上报 → 收到对方 PLAY 后又把
                    //   一条 PLAY 回灌给房间（带本机进度），两端互相刷命令、意图窗互相屏蔽，
                    //   多按几次暂停/播放就彻底不同步。
                    if (userIntent) reportCmd("PLAY")
                    updateMediaSession()
                    consumeRoomCatchUp()
                } else {
                    android.util.Log.i("PlayDiag", "play held: focus denied from=${source.tag}")
                }
            }
        }
    }

     
    private fun consumeRoomCatchUp() {
        if (!pendingRoomCatchUp) return
        pendingRoomCatchUp = false
        if (GroupSession.active) GroupSession.catchUpForHeadsetResume()
    }

     
    fun clearRoomLocalPause() {
        roomLocalPause = false
        pendingRoomCatchUp = false
    }

    

    fun pauseAction(source: PlaybackCommandSource = PlaybackCommandSource.UI) {
        if (!source.isDirectUi) android.util.Log.i("PlayDiag", "pause from=${source.tag}")
        
        //   = 大概率「摘下耳机」（带佩戴检测的 TWS 不会断开路由）。
        //   记一笔戴上续播资格；屏幕亮着 / 页面暂停都算用户主动暂停，不授予。
        if (source.isSystemMediaChannel && hasHeadsetOutput() && !screenInteractive()) {
            headsetAvrcpPauseRt = android.os.SystemClock.elapsedRealtime()
            android.util.Log.i("PlayDiag", "headset-avrcp pause armed from=${source.tag}")
        } else {
            headsetAvrcpPauseRt = 0L
        }
        // 主动暂停 = 本次收听不再自动续播，撤销耳机取下时留下的临时状态
        headsetAutoPauseRt = 0L
        roomLocalPause = false
        pauseInternal(userIntent = true)
    }
    private fun pauseInternal(userIntent: Boolean, keepFocus: Boolean = false) {
        
        //   暂停意图无条件固化为 HOLD（哪怕 player 还没建好），READY 时由 prepareIntent 统一判定。
        prepareIntent = PreparePlayIntent.HOLD
        lastPauseRt = android.os.SystemClock.elapsedRealtime()
        isPlaying = false
        fgWanted = false
        
        //   2GB ROM 不会给「缓存态 → 再起播」留任何时间窗口。
        armFgHold()
        

        if (userIntent) resumeOnFocusGain = false
        if (!keepFocus) {
            // 让出焦点后不会再有 GAIN 回调负责还原闪避增益 —— 这里必须清掉，
            // 否则下一次起播会带着 0.2 的音量（「怎么声音突然变小了」）。
            duckGain = 1f
            applyPlayerGain()
            abandonFocus()
        }
        val p = player ?: return
        runCatching {
            if (p.isPlaying || p.playWhenReady) p.pause()

            if (userIntent && GroupSession.fltMode) GroupSession.fltLocalPause = true
            
            //   否则对方 PAUSE(位置 A) → 本机 pause(位置 B) 又上报 PAUSE(B) → 对方被拽到 B，
            //   再回灌 PAUSE(A')… 多次暂停后进度越拽越偏、播放态互相顶。
            if (userIntent) reportCmd("PAUSE")
            persistState(); updateMediaSession()
            // 暂停不结算：未报秒数随 persistState 落盘，续播并入本次会话继续累计，
            // 长暂停（≥10min）由 ticker 兜底结算，切歌/播完时统一报出
        }
    }

    

    fun seekTo(ms: Long, report: Boolean = true) {
        // Clamp before the end: seeking to/past duration can leave a completed item stuck.
        val d = durationMs
        val safe = if (d > 0L) ms.coerceIn(0L, (d - 1000L).coerceAtLeast(0L)) else ms
        runCatching { player?.seekTo(safe) }
        positionMs = safe
        if (report && GroupSession.active) GroupSession.reportSeek(positionMs)
        updateMediaSession() 
    }

    fun next() {
        if (queue.isEmpty()) return
        skipDirection = 1 // 封面滑动：新封面从右进（自动切歌/失败跳歌同路径）
        if (streamSource != StreamSource.NONE && index >= queue.size - 1) {
            scope.launch { advanceStreamTail() }
            return
        }
        
        //   房主交给 GroupSession 自动取一批推荐续在队尾（续上后从下一首继续播）；
        //   成员/续推不可用时停在末尾等房主推进。两种情况都不回卷重播。
        if (GroupSession.active && index >= queue.lastIndex) {
            if (!GroupSession.requestTailExtension()) {
                android.util.Log.i("PlayDiag", "room queue end: stop (no tail extension)")
            }
            pauseAction()
            isPlaying = false
            updateMediaSession()
            return
        }
        advanceLocal()
    }

    

    private suspend fun advanceStreamTail() {
        switchReportType = "NEXT"
        repeat(3) { attempt ->
            if (index + 1 < queue.size) { playAt(index + 1); return }
            val ok = extendStream(waitBusy = true)
            // 等待网络期间队列可能被替换（一起听同步），落在好位置就正常推进
            if (index + 1 < queue.size) { playAt(index + 1); return }
            if (ok) return // 加了歌但位置已被并发推进（一起听等），不抢
            if (attempt < 2) delay(if (attempt == 0) 2_000L else 5_000L)
        }
    }

     
    private val navigation = PlaybackQueue()
    private val sourceLoader = PlaybackSourceLoader()

    private fun advanceLocal() {
        val n = navigation.advance(queue.size, index, playMode == PlayMode.SHUFFLE)
        switchReportType = "NEXT"
        playAt(n, recordHistory = true, advancing = true)
    }

    private fun resetShuffle(priority: List<Int> = emptyList()) =
        navigation.seed(queue.size, index, playMode == PlayMode.SHUFFLE, priority)

    private fun schedulePreload() {
        scope.launch {
            val ids = navigation.upcoming(queue.size, index, playMode == PlayMode.SHUFFLE,
                streamSource != StreamSource.NONE, 2).map { queue[it].id }.distinct()
            sourceLoader.preload(appCtx, ids)
        }
    }

    private fun maybePrefetch() {
        if (streamSource == StreamSource.NONE) return
        if (index < queue.size - 3) return
        if (android.os.SystemClock.elapsedRealtime() < streamCooldownUntil) return
        scope.launch { extendStream() }
    }

    

    private suspend fun extendStream(waitBusy: Boolean = false): Boolean {
        if (streamSource == StreamSource.NONE) return false
        if (waitBusy) streamMutex.lock() else if (!streamMutex.tryLock()) return false
        try {
            // 等锁期间流可能已切换/清空（换歌单、退出电台）：锁后重读来源
            val src = streamSource
            if (src == StreamSource.NONE) return false
            val seed = current?.id ?: 0L
            val tail = queue.lastOrNull()?.id ?: seed
            val fm: suspend () -> List<Song> = { MusicGateway.personalFM() }
            val daily: suspend () -> List<Song> = { MusicGateway.dailyRecommend() }
            val chain: List<suspend () -> List<Song>> = when (src) {

                StreamSource.FM -> listOf(fm, { MusicGateway.heartModeList(tail, count = 30) }, daily)
                StreamSource.HEART -> listOf({ MusicGateway.heartModeList(seed, count = 30) }, fm, daily)
                StreamSource.NONE -> emptyList()
            }
            for (fetch in chain) {

                val fresh = runCatching { fetch() }.getOrDefault(emptyList())
                    .filter { !recentSet.contains(it.id) }
                    .distinctBy { it.id }
                if (fresh.isNotEmpty()) {
                    appendToQueue(fresh)
                    android.util.Log.i("RoamDiag", "extend $src +${fresh.size} queue=${queue.size} idx=$index")
                    return true
                }
            }
            android.util.Log.i("RoamDiag", "extend $src 无新歌 queue=${queue.size}")
            streamCooldownUntil = android.os.SystemClock.elapsedRealtime() + 10_000
            return false
        } catch (e: Exception) {
            // 兜底：续流失败绝不能把异常抛进 scope，否则会崩掉应用
            android.util.Log.i("RoamDiag", "extend ${streamSource} 异常 ${e.message}")
            return false
        } finally {
            streamMutex.unlock()
        }
    }

     
    private fun appendToQueue(add: List<Song>) {
        queue = queue + add
        add.forEach { remember(it.id) }
        val cut = index - 60
        if (cut > 0 && queue.size > 140) {
            queue = queue.subList(cut, queue.size).toList()
            index -= cut
        }
    }

    fun prev() {
        if (queue.isEmpty()) return
        skipDirection = -1 // 封面滑动：新封面从左进（与下一首镜像）
        switchReportType = "PREVIOUS"
        
        // 不是队列里的前一首 —— 随机序下后者只是任意一首。失效条目跳过，一路往回。
        if (playMode == PlayMode.SHUFFLE) {
            while (playedHistory.isNotEmpty()) {
                val song = playedHistory.removeLast()
                val at = queue.indexOfFirst { it == song || (song.id > 0 && it.id == song.id) }
                if (at >= 0 && at != index) {
                    playAt(at, recordHistory = false)
                    return
                }
            }
        }
        // 无可用历史（会话刚开始/已倒完）或非随机模式：退回原「队列前一首（环绕）」
        playAt((index - 1 + queue.size) % queue.size, recordHistory = false)
    }

    

    fun setMode(mode: PlayMode, remote: Boolean = false) {
        val target = if (remote && mode == PlayMode.HEART) PlayMode.LOOP else mode
        playMode = target
        resetShuffle() // 模式切换重抽随机计划，保证预加载目标与实际下一首一致
        if (target == PlayMode.HEART) enterHeartMode()
        if (!remote) GroupSession.onLocalPlayModeChanged()
    }

    private var heartBusy = false

     
    fun enterHeartMode() {
        if (heartBusy) return // 连点模式按钮防重入
        heartBusy = true
        scope.launch {
            try {
                val seed = current?.id ?: 0L
                val heart = if (seed > 0) MusicGateway.heartModeList(seed, count = 30) else emptyList()
                val songs = heart.ifEmpty { MusicGateway.fmBatch(2) }
                if (songs.isNotEmpty() && playMode == PlayMode.HEART) {
                    playQueue(songs, 0, if (heart.isNotEmpty()) StreamSource.HEART else StreamSource.FM)
                }
            } finally {
                heartBusy = false
            }
        }
    }

    private var roamBatch: Deferred<List<Song>>? = null
    private var roamEpoch = -1
    private var roamUid = -1L

    fun prepareRoam() {
        if (!SessionStore.loggedIn) return
        if (roamEpoch == SessionStore.epoch && roamUid == SessionStore.uid && roamBatch != null) return
        roamBatch?.cancel()
        roamEpoch = SessionStore.epoch
        roamUid = SessionStore.uid
        roamBatch = scope.async {
            runCatching { MusicGateway.personalFM() }.getOrDefault(emptyList()).distinctBy { it.id }
        }
    }

    suspend fun takeRoamBatch(): List<Song> {
        prepareRoam()
        val batch = roamBatch ?: return emptyList()
        val songs = batch.await()
        if (batch !== roamBatch) return emptyList()
        roamBatch = null
        return songs.ifEmpty { PageCache.dailyRecommend() }
    }

    fun volume() = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
    fun maxVolume() = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15

     
    fun setVolume(v: Int, flags: Int = 0) {
        val max = maxVolume().coerceAtLeast(1)
        val target = v.coerceIn(0, max)
        val mgr = am
        if (mgr != null && !mgr.isVolumeFixed) {
            
            //   平台 isVolumeFixed 仍为 false，写入被系统静默丢弃 —— 只有回读能发现。
            val before = runCatching { mgr.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(-1)
            runCatching { mgr.setStreamVolume(AudioManager.STREAM_MUSIC, target, flags) }
            val after = runCatching { mgr.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(target)
            // 档位有变动（哪怕被安全音量夹住）即算系统生效，避免与播放器增益重复衰减
            if (after == target || after != before) {
                if (streamVolumeLocked) {
                    streamVolumeLocked = false
                    userGain = 1f
                    applyPlayerGain()
                }
                return
            }
        }
        // 流音量锁死：改调播放器自身输出增益，音量条仍然可调
        
        streamVolumeLocked = true
        userGain = (target.toFloat() / max).coerceIn(0f, 1f)
        applyPlayerGain()
    }

     
    fun volumeFraction(): Float {
        val mgr = am
        if (mgr != null && !mgr.isVolumeFixed && !streamVolumeLocked) {
            return (mgr.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                maxVolume().coerceAtLeast(1)).coerceIn(0f, 1f)
        }
        return userGain.coerceIn(0f, 1f)
    }

    

    fun setVolumeFraction(f: Float, flags: Int = 0) {
        val max = maxVolume().coerceAtLeast(1)
        setVolume((f.coerceIn(0f, 1f) * max + 0.5f).toInt(), flags)
    }

     
    fun setLoudnessEnabled(enabled: Boolean) {
        loudnessAudioProcessor.setEnabled(enabled)
    }

     
    fun setEqualizerGains(gains: List<Int>) {
        equalizerAudioProcessor.setGains(gains.toIntArray())
    }

    // ---------- 睡眠定时专用：播放器私有音量（不动系统音量） ----------
     
    fun setPlayerVolume(f: Float) {
        sleepGain = f.coerceIn(0f, 1f)
        applyPlayerGain()
    }

     
    fun restorePlayerVolume() {
        sleepGain = 1f
        applyPlayerGain()
    }


    private fun initMediaSession() {
        val ms = MediaSession(appCtx, "NetMusicLite")
        // API 25 仍按显式标志路由耳机键和系统播放控制，26 起由框架处理。
        if (android.os.Build.VERSION.SDK_INT < 26) {
            @Suppress("DEPRECATION")
            ms.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
        }
        ms.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = playAction(PlaybackCommandSource.MEDIA_SESSION)
            override fun onPause() = pauseAction(PlaybackCommandSource.MEDIA_SESSION)
            override fun onSkipToNext() { next(); updateMediaSession() }
            override fun onSkipToPrevious() { prev(); updateMediaSession() }
            
            override fun onSeekTo(pos: Long) { seekTo(pos); updateMediaSession() }
            override fun onStop() = pauseAction(PlaybackCommandSource.MEDIA_SESSION)
        })
        
        //   并直达「正在播放」页（与通知栏和 MusicSessionService 口径一致）。
        runCatching {
            val pi = android.app.PendingIntent.getActivity(
                appCtx,
                0,
                android.content.Intent(appCtx, com.netmusiclite.MainActivity::class.java)
                    .putExtra(PlaybackService.EXTRA_OPEN_PLAYER, true)
                    .addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                    ),
                android.app.PendingIntent.FLAG_IMMUTABLE or
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            ms.setSessionActivity(pi)
        }
        ms.isActive = true
        mediaSession = ms
        updateMediaSession()
    }

     
    fun updateMediaSession() {
        syncForeground()
        val ms = mediaSession ?: return
        val playing = isPlaying && !loading
        val state = when {
            current == null -> PlaybackState.STATE_NONE
            loading -> PlaybackState.STATE_BUFFERING
            playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        ms.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
                )
                .setState(state, positionMs, if (playing) 1f else 0f)
                .build()
        )
        current?.let { s ->
            
            //   20+ 处高频调用，每次重建都会重新解析封面地址（[coverUriFor] 内部走 songCoverModel）。
            val key = "${s.id}|$durationMs"
            if (key != sessionMetaKey) {
                sessionMetaKey = key
                val b = MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, s.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, s.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, s.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                
                //   表盘音乐卡片、下拉媒体控制、OPPO 手表音乐控制器（com.heytap.wearable.musiccontroller）
                //   都靠它。不写就永远是空白占位图，系统也可能因「媒体信息不完整」而不把这条会话
                //   当作可控制的播放界面。
                coverUriFor(s)?.let {
                    b.putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, it.toString())
                }
                ms.setMetadata(b.build())
            }
        }
    }

    private fun isActiveMedia(): Boolean {
        val mediaId = activeMediaId ?: return false
        return player?.currentMediaItem?.mediaId == mediaId
    }

    

    

    val playbackActive: Boolean
        get() = current != null && (
            isPlaying || fgWanted || resumeOnFocusGain ||
                android.os.SystemClock.elapsedRealtime() < fgHoldUntil
            )

     
    private fun armFgHold() {
        fgHoldUntil = android.os.SystemClock.elapsedRealtime() + FG_HOLD_MS
        fgHoldJob?.cancel()
        fgHoldJob = scope.launch {
            delay(FG_HOLD_MS + 200L)
            if (android.os.SystemClock.elapsedRealtime() >= fgHoldUntil) {
                fgHoldUntil = 0L
                updateMediaSession() // 宽限到期：重新 syncForeground，按需撤服务
            }
        }
    }

     
    val mediaSessionToken: android.media.session.MediaSession.Token?
        get() = mediaSession?.sessionToken

    

    

    fun sessionPlayerOrNull(ctx: Context): Player? {
        if (!::appCtx.isInitialized) init(ctx)
        return runCatching { ensurePlayer() }.getOrNull()
    }

    

    private fun coverUriFor(song: Song): Uri? {
        val model = runCatching { songCoverModel(song) }.getOrNull() ?: return null
        return when (model) {
            is ByteArray -> song.coverUrl?.takeIf { it.startsWith("http") }?.let(Uri::parse)
            is Uri -> model
            is java.io.File -> song.coverUrl?.takeIf { it.startsWith("http") }?.let(Uri::parse)
                ?: Uri.fromFile(model)
            is String -> model.takeIf { it.isNotEmpty() && !it.startsWith("local://") }?.let(Uri::parse)
            else -> null
        }
    }

     
    internal fun buildMediaItem(song: Song, mediaId: String, uri: Uri): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(uri)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .apply {
                        val dur = if (durationMs > 0L) durationMs else song.durationMs.toLong()
                        if (dur > 0L) setDurationMs(dur)
                        coverUriFor(song)?.let { setArtworkUri(it) }
                    }
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()

    

    private fun syncForeground() {
        if (!::appCtx.isInitialized) return
        val active = playbackActive
        if (playbackLive != active) {
            playbackLive = active
            // 面包屑：前台服务的起落是「被杀后台」现场的第一手证据（只在状态翻转时记一条）
            CrashLogger.step(
                "fg ${if (active) "on" else "off"} song=${current?.id} " +
                    "playing=$isPlaying wanted=$fgWanted hold=${(fgHoldUntil - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)}ms",
            )
        }
        if (active) {
            PlaybackService.ensureStarted(appCtx)
            
            tickerWake.trySend(Unit)
        } else {
            PlaybackService.stop(appCtx)
        }
    }

    private fun onPlayerReady(seq: Int) {
        val exo = player ?: return
        if (seq != loadSeq || !isActiveMedia()) return
        val song = current ?: return
        loading = false
        if (activeReadySeq == seq) {
            isPlaying = exo.isPlaying
            updateMediaSession()
            return
        }
        activeReadySeq = seq
        autoSkipStreak = 0
        schedulePreload()
        val duration = exo.duration
        durationMs = if (duration > 0L && duration != C.TIME_UNSET) duration else song.durationMs.toLong()
        if (pendingSeekMs > 0L) {
            val target = pendingSeekMs
            pendingSeekMs = 0L
            // 自动恢复/远端跟播的 seek 夹紧留 15s 结尾缓冲：旧 dur-1000 会把越界的
            // 恢复进度变成「载完播 1 秒 → ENDED → 立刻切下一首」的连环跳歌
            val safe = if (durationMs > 0L) target.coerceAtMost((durationMs - 15_000L).coerceAtLeast(0L)) else target
            runCatching { exo.seekTo(safe) }
            positionMs = safe
        }
        if (prepareIntent == PreparePlayIntent.HOLD) {
            // 载好但本次没有起播意图（暂停或远端静默跟播）：
            // 播放器在 prepare 期间已经 exo.pause() 过（见 load），这里不会先响一下再停。
            exo.pause()
            isPlaying = exo.isPlaying
            // 载好但本次没有起播意图：撤掉 load() 预置的前台意图（回到暂停宽限）。
            // 一起听房间除外 —— 轮询随时可能把房间状态推成本机起播，后台重新拉起 FGS 会被系统拒。
            if (!GroupSession.active) fgWanted = false
            android.util.Log.i(
                "PlayDiag",
                "ready-held seq=$seq song=${song.id} reason=hold-intent",
            )
        } else {
            android.util.Log.i(
                "PlayDiag",
                "auto-play onReady seq=$seq gapMs=${android.os.SystemClock.elapsedRealtime() - lastPauseRt} song=${song.id}",
            )
            
            //   状态保持「已就绪但暂停」，用户点播放时会重新申请。
            if (requestFocus()) {
                fgWanted = true
                exo.volume = playerGain()
                exo.play()
                isPlaying = exo.isPlaying
                HistoryStore.record(song) // Count only after the item is actually ready to play.
            } else {
                android.util.Log.i("PlayDiag", "auto-play held: focus denied seq=$seq")
            }
        }
        updateMediaSession()
        // 房间内耳机续播若走了载歌路径：就绪后立刻追平对方进度
        if (isPlaying) consumeRoomCatchUp()
        if (GroupSession.active && !isRemoteLoad(seq)) {
            GroupSession.reportSwitch(
                switchReportType ?: "GOTO", song.id, positionMs, switchFormerId, switchAuto,
            )
            GroupSession.syncPlaylistIfHost(queue)
        }
        switchReportType = null
        switchFormerId = 0L
        switchAuto = false
    }

    private var remoteLoadSeq = -1

    private fun isRemoteLoad(seq: Int) = remoteLoadSeq == seq

    private fun handleCompletion(seq: Int) {
        if (seq != loadSeq || !isActiveMedia() || activeCompletionSeq == seq) return
        activeCompletionSeq = seq
        loading = false
        isPlaying = false
        val exo = player
        when {
            // Sleep timer completion takes precedence over all queue modes.
            SleepTimer.consumeEndOfSong() -> {
                pauseAction()
                isPlaying = false
                updateMediaSession()
            }
            PlayMode.SINGLE == playMode -> {
                flushListen()
                current?.let { HistoryStore.record(it) }
                startPending = true
                activeCompletionSeq = -1
                fgWanted = true // 单曲循环继续出声，保活不撤
                exo?.seekTo(0L)
                exo?.play()
                isPlaying = exo?.isPlaying == true
                updateMediaSession()
            }
            GroupSession.active -> {
                if (GroupSession.isHost) {
                    switchAuto = true 
                    next()
                    // 播完一首补一首到歌单末尾（按用户收听喜好；仅房主补，见 refillRoomQueueAsync）
                    
                    if (index < queue.lastIndex) GroupSession.refillRoomQueueAsync()
                } else GroupSession.deferLocalAdvance()
                updateMediaSession()
            }
            else -> {
                next()
                updateMediaSession()
            }
        }
    }

    private fun failLoad(seq: Int, message: String) {
        if (seq != loadSeq || activeErrorSeq == seq) return
        activeErrorSeq = seq
        loading = false
        errorMsg = message
        
        //   跳歌」的整段间隙裸奔（2GB ROM 直接杀进程）。撤服务统一交给 skipOrStop 的停手分支。
        CrashLogger.step("load.fail song=${current?.id} seq=$seq: ${message.take(60)}")
        runCatching { player?.pause() }
        isPlaying = false
        updateMediaSession()
        skipOrStop()
    }

    // ---------- 加载 ----------
    

    private fun load(song: Song, fromRemote: Boolean = false, startAtMs: Long = 0L, autoPlay: Boolean = true) {

        if (!fromRemote && GroupSession.fltMode) GroupSession.fltLocalPause = false
        
        if (!fromRemote) switchFormerId = current?.id?.takeIf { it != song.id } ?: 0L
        // 把「是否起播」收口为单一意图状态 prepareIntent，由 onPlayerReady 唯一消费
        prepareIntent = if (autoPlay) PreparePlayIntent.PLAY else PreparePlayIntent.HOLD
        
        if (autoPlay) fgWanted = true
        flushListen()          // 上一首的收听时长先结算（整段会话汇总一条）
        listenAccSec = 0f
        startPending = true    // 新会话：首次结算时补一条 startplay（进「最近播放」）
        val seq = ++loadSeq
        remoteLoadSeq = if (fromRemote) seq else -1
        activeReadySeq = -1
        activeCompletionSeq = -1
        activeErrorSeq = -1
        
        //   继承上一首进度」与「搜索点歌没播完就跳下一首」）：旧版把它放在共享字段 pendingSeekMs
        //   里、且只由 onPlayerReady 消费清零，于是 restoreState 写入的上次进度会一直活到
        //   【下一首】歌 READY —— 新歌从老歌进度起播；被结尾 15s 缓冲夹到歌尾时更直接变成
        //   「播十几秒 → ENDED → 跳下一首」。
        pendingSeekMs = startAtMs.coerceAtLeast(0L)
        loading = true
        errorMsg = null
        current = song
        
        //   房间远端连切 N 首（pauseAfterPrepare 载入但不起播）都会走到这里——旧版在这种
        //   场景下每首都 +1，本地统计与云端严重背离。改到 onPrepared 真正起播成功才记。
        updateMediaSession()
        positionMs = 0
        durationMs = song.durationMs.toLong()
        releasePlayer()
        persistState()
        scope.launch {
            val sourceUrl = sourceLoader.resolve(appCtx, song)
            if (seq != loadSeq) return@launch
            if (sourceUrl == null) {
                val message = if (MusicGateway.error()?.contains("404") == true || MusicGateway.error()?.contains("460") == true)
                    ReasonCode.append("该歌曲暂无版权或需要 VIP", ReasonCode.AUTH_VIP)
                else ReasonCode.append("获取播放地址失败", ReasonCode.PLAY_SOURCE)
                failLoad(seq, message)
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (seq != loadSeq) return@withContext
                try {
                    val exo = ensurePlayer()
                    val mediaId = "$seq:${song.id}"
                    val uri = sourceLoader.resolveMediaUri(sourceUrl)
                    activeMediaId = mediaId
                    loudnessAudioProcessor.resetForNewTrack()
                    exo.pause()
                    

                    exo.setWakeMode(
                        if (sourceUrl.startsWith("http")) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL,
                    )
                    exo.volume = playerGain()
                    
                    //   的**唯一**数据来源 —— Media3 会话上报的标题/歌手/封面全部取自
                    
                    //   旧版只 setMediaId/setUri，系统界面即空标题空封面。
                    exo.setMediaItem(buildMediaItem(song, mediaId, uri))
                    exo.prepare()
                } catch (e: Exception) {
                    failLoad(seq, ReasonCode.append("无法播放: ${e.message}", ReasonCode.PLAY_OTHER))
                }
            }
        }
    }

    

    private fun skipOrStop() {
        if (autoSkipStreak >= 3) {
            autoSkipStreak = 0
            // 连败停手 = 播放意图真正结束：撤前台意图，但保留暂停宽限再撤服务
            // （用户很可能马上手动点播/换歌，缓存态进程会在几秒内被 ROM 清掉）
            fgWanted = false
            armFgHold()
            updateMediaSession()
            return
        }
        autoSkipStreak++
        if (GroupSession.active && !GroupSession.isHost) GroupSession.deferLocalAdvance()
        else scope.launch { switchAuto = true; next() }
    }

    private fun releasePlayer() {
        activeMediaId = null
        runCatching { player?.stop() }
        runCatching { player?.clearMediaItems() }
        isPlaying = false
    }

    

    fun release() {
        if (::appCtx.isInitialized) ListeningTotal.update(appCtx, false)
        fgHoldJob?.cancel()
        fgHoldJob = null
        fgHoldUntil = 0L
        fgWanted = false
        ticker?.cancel()
        ticker = null
        abandonFocus()
        if (::appCtx.isInitialized) {
            runCatching { appCtx.unregisterReceiver(noisyReceiver) }
            runCatching { appCtx.unregisterReceiver(screenReceiver) }
            runCatching { am?.unregisterAudioDeviceCallback(headsetDeviceCallback) }
            PlaybackService.stop(appCtx)
        }
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        sessionMetaKey = null
        runCatching {
            player?.removeListener(exoPlayerListener)
            player?.release()
        }
        player = null
        activeMediaId = null
        isPlaying = false
        loading = false
        playbackLive = false
        initialized = false
    }

    

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (duckGain < 1f) {
                    duckGain = 1f
                    applyPlayerGain()
                }
                if (resumeOnFocusGain && !isPlaying) {
                    resumeOnFocusGain = false
                    CrashLogger.step("focus gain → resume")
                    playInternal(userIntent = false, source = PlaybackCommandSource.FOCUS)
                } else {
                    resumeOnFocusGain = false
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                CrashLogger.step("focus loss")
                if (isPlaying || player?.playWhenReady == true) pauseInternal(userIntent = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = isPlaying || player?.playWhenReady == true
                resumeOnFocusGain = wasPlaying
                CrashLogger.step("focus transient pause=$wasPlaying")
                if (wasPlaying) pauseInternal(userIntent = false, keepFocus = true)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                duckGain = 0.2f
                applyPlayerGain()
            }
        }
    }

     
    private fun playerGain(): Float = (userGain * sleepGain * duckGain).coerceIn(0f, 1f)

    private fun applyPlayerGain() {
        // 音量条在后台线程落地（InAppVolume.writeScope），而 ExoPlayer 的 setter 只认主线程
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            runCatching { player?.volume = playerGain() }
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching { player?.volume = playerGain() }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean {
        val mgr = am ?: return true
        val granted = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                if (focusReq == null) {
                    focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        // 回调必须投到主线程：下面直接调用播放引擎的主线程状态机
                        .setOnAudioFocusChangeListener(
                            focusListener, android.os.Handler(android.os.Looper.getMainLooper()),
                        )

                        .setWillPauseWhenDucked(false)
                        .build()
                }
                mgr.requestAudioFocus(focusReq!!)
            } else {
                mgr.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            android.util.Log.i("PlayDiag", "audio focus denied")
        }
        return granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        val mgr = am ?: return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                focusReq?.let { mgr.abandonAudioFocusRequest(it) }
            } else {
                mgr.abandonAudioFocus(focusListener)
            }
        }
    }

    private fun reportCmd(type: String) {
        if (GroupSession.active) {
            GroupSession.reportCommand(type, current?.id ?: 0, positionMs)
        }
    }

    // ---------- 一起听：应用远端播放状态（轮询同步用） ----------

    

    fun applyListenSync(songs: List<Song>, targetId: Long, progressMs: Long, play: Boolean, shouldSeek: Boolean,
                        enforcePlay: Boolean = true) {
        if (songs.isEmpty()) return
        
        //   但不得强制起播、不得把暂停中的本机拽去追进度 —— 用户戴上后统一追平。
        val enforce = enforcePlay && !roomLocalPause
        val idx = songs.indexOfFirst { it.id == targetId }.takeIf { it >= 0 } ?: 0
        val songChanged = current?.id != targetId
        android.util.Log.i("LTDiag",
            "apply songs=${songs.size} target=$targetId songChanged=$songChanged " +
                "cur=${current?.id} pos=$progressMs play=$play seek=$shouldSeek shielded=${!enforce}")
        queue = songs
        index = idx
        resetStream(StreamSource.NONE, songs) // 一起听队列是房间快照，不接推荐续流
        if (loading && isRemoteLoad(loadSeq)) {
            prepareIntent = if (play && enforce) PreparePlayIntent.PLAY else PreparePlayIntent.HOLD
        }
        if (songChanged) {
            // 远端进度经入参传入（不再写共享字段：写进去会一直活到下一首歌载入才被消费）。
            // fromRemote = 远端触发：prepared 后不上报命令/队列（防进度回拽）
            val resumeAt = if (shouldSeek && progressMs > 0) progressMs else 0L
            load(songs[idx], fromRemote = true, startAtMs = resumeAt, autoPlay = play && enforce)
        } else {
            val drift = kotlin.math.abs(positionMs - progressMs)
            // 自动追进度双保险（防「最后几十秒直接跳歌」）：
            // ① durationMs=0（远端载歌元数据未到）不追——seekTo 失去夹紧依据，越界目标会直落歌尾；
            // ② 目标必须离歌尾 ≥15s——任何逼近结尾的 target 都会被 seekTo 的 dur-1000
            //    夹紧变成「拽到最后一秒 → 播完即 ENDED → 切歌」。倒退跟随（房间回拖）不受限。
            val saneTarget = durationMs > 0L && progressMs <= durationMs - 15_000L
            
            //   不是用户操作；上报会变成一条 PROGRESS 命令广播全房并刷新意图窗（详见 seekTo 注释）。
            if (enforce && shouldSeek && progressMs > 0 && drift > 1500 && saneTarget) {
                seekTo(progressMs, report = false)
            }
            if (enforce && play && !isPlaying) {
                // 播放器已在歌尾（本机播完等房间切歌）：远端 PLAY 若是歌曲重开（进度回到头部）
                // 才回零重播；否则不对已完成的播放器 start()（会在歌尾空转）
                if (durationMs > 0L && positionMs >= durationMs - 1000L && progressMs > 3000L) {
                    seekTo(0L, report = false)
                }
                playInternal(userIntent = false, source = PlaybackCommandSource.REMOTE_SYNC)
            }
            if (!play && (isPlaying || player?.playWhenReady == true)) pauseInternal(userIntent = false)
        }
    }
}
