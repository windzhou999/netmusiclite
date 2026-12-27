package com.netmusiclite.ui.nav

object PlayerRouteRequest {
    val state = androidx.compose.runtime.mutableStateOf(0L)

    fun request() {
        state.value += 1L
    }
}

object Routes {
    const val LOGIN_QR = "login/qr"
     
    const val PHONE_LOGIN = "login/phone"

    

    const val GUIDE_THEME = "guide/theme"

    

    const val GUIDE_QUICK = "guide/quick"

     
    const val GUIDE = "guide"
    const val GUIDE_DONATE = "guide/donate"
    

    const val GUIDE_SHAPE = "guide/shape"

    

    const val SURVEY = "survey"

    const val HOME = "home"
    const val SEARCH = "search"
     
    const val SEARCH_Q = "search?q={q}"
    fun searchQ(q: String): String {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        return "search?q=$enc"
    }
    const val DAILY_RECOMMEND = "daily_recommend"
    const val LIKED_SONGS = "liked_songs"
     
    const val CLOUD = "cloud"
    const val MY_PLAYLISTS = "my_playlists"
    const val LOCAL_MUSIC = "local_music"
     
    const val LOCAL_IMPORT = "local_music/import"
    

    const val LOCAL_GROUP = "local_music/group/{groupKey}"
    fun localGroup(key: String) = "local_music/group/$key"
    const val RECOGNIZE = "recognize"
    const val PRIVATE_ROAM = "private_roam"
    const val FRIENDS = "friends"
    const val SETTINGS = "settings"
    const val PLAY_HISTORY = "play_history"
    const val DOWNLOAD_MGR = "download_manager"
    const val QUALITY = "settings/quality"
     
    const val EQUALIZER = "settings/equalizer"
     
    const val GESTURE = "settings/gesture"

    const val USER_DETAIL = "user/{userId}"
    fun userPage(id: Long) = "user/$id"
     
    const val USER_RELATION = "user_relation/{uid}/{fans}"
    fun userRelation(uid: Long, fans: Boolean) = "user_relation/$uid/${if (fans) 1 else 0}"
    const val RECORD = "record"
    const val SLEEP_TIMER = "sleep_timer"

    const val ALBUM_DETAIL = "album/{albumId}"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    fun albumDetail(id: Long) = "album/$id"
    fun playlistDetail(id: Long) = "playlist/$id"

    const val ARTIST_DETAIL = "artist/{artistId}"

     
    const val ARTIST_FANS = "artist_fans/{artistId}"
    fun artistDetail(id: Long) = "artist/$id"

     
    const val FAN_POST = "fan_post"

    const val COMMENTS = "comments/{songId}"
    fun comments(songId: Long) = "comments/$songId"

    const val PLAYER = "player"
    const val LYRICS = "lyrics"
    const val MORE = "more"
    const val QUEUE = "queue"
    const val SONG_BAIKE = "baike/{songId}"
    fun songBaikePage(songId: Long) = "baike/$songId"
    const val COLLECT = "collect"

    const val LISTEN_TOGETHER = "listen_together"
    const val LISTEN_ROOM = "listen_room"

    const val FRIEND_CHAT = "friend_chat/{friendId}"
    fun friendChat(id: Long) = "friend_chat/$id"

     
    const val MESSAGES = "messages"
     
    const val ARTIST_MESSAGES = "artist_messages"

     
    const val SHARE_PICK = "share_pick"

     
    const val THEME = "settings/theme"
    

    const val LYRIC_SETTINGS = "settings/theme/lyrics"
     
    const val GALLERY = "settings/theme/gallery"
    

    const val SHAPE = "settings/shape"
    

    const val ROTARY = "settings/rotary"
    const val DISCLAIMER = "settings/disclaimer"
     
    const val CODE_REFERENCES = "settings/about/code"
    const val ABOUT = "settings/about"
     
     
    const val DONATE = "settings/donate"
    const val CONSENT = "consent"
    const val ACCOUNT = "settings/account"
     
    const val ACCOUNT_SECURITY = "settings/account/security"
    const val SWITCH_ACCOUNT = "settings/switch_account"
    const val ADD_ACCOUNT_QR = "settings/add_account_qr"
     
    const val ADD_ACCOUNT_PHONE = "settings/add_account_phone"
}
