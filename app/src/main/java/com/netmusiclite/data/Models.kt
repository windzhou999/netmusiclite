package com.netmusiclite.data

import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val artistId: Long,
    val album: String,
    val albumId: Long,
    val durationMs: Int,
    val coverUrl: String?,
    

    val aliases: List<String> = emptyList(),
)

@Immutable
data class CloudSong(
     
    val song: Song,
     
    val pcId: Long = 0L,
     
    val cloudSongId: Long = 0L,
     
    val cloudUserId: Long = 0L,
    val fileName: String = "",
    val addTime: Long = 0L,
)

@Immutable
data class ArtistItem(val id: Long, val name: String, val avatarUrl: String?)

@Immutable
data class AlbumItem(
    val id: Long,
    val name: String,
    val coverUrl: String?,
    val artist: String,
    val publishTime: Long,
    val songCount: Int,
)

@Immutable
data class PlaylistItem(
    val id: Long,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int,
    val playCount: Long,
    val isMine: Boolean,
     
    val specialType: Int = 0,
     
    val subscribed: Boolean = false,
)

@Immutable
data class FriendInfo(
    val id: Long,
    val name: String,
    val avatarUrl: String?,
     
    val isArtist: Boolean = false,
)

@Immutable
data class ChatInvite(val code: String, val roomId: String, val inviterId: Long)

 
@Immutable
data class ChatMessage(
    val id: Long,
    val text: String,
    val timeMs: Long,
    val fromMe: Boolean,
     
    val song: Song? = null,
     
    val invite: ChatInvite? = null,
)

 
@Immutable
data class ChatSession(
    val userId: Long,
    val name: String,
    val avatarUrl: String?,
    val lastText: String,
    val timeMs: Long,
    val unread: Int,
    

    val isArtist: Boolean = false,
)

@Immutable
data class LyricWord(val text: String, val startMs: Long, val durationMs: Long)

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    

    val words: List<LyricWord>? = null,
)

 
data class UserDetail(
    val nickname: String,
    val avatarUrl: String?,
    val listenSongs: Long,
    val level: Int,
    val follows: Int = 0,
    val followeds: Int = 0,
    val playlistCount: Int = 0,
    val eventCount: Int = 0,
    val signature: String? = null,
    val backgroundUrl: String? = null,
)

data class CrewMember(val role: String, val name: String)

data class SongBaikeData(
    val firstPlayMs: Long?,
    val playCount: Int?,
    val tags: List<String>,
    val crew: List<CrewMember>,
    val publishTime: Long?,
    val similar: List<Song>,
     
    val memoryTitle: String? = null,
     
    val listenCount: Int? = null,
     
    val listenHint: String? = null,
     
    val firstListenWhen: String? = null,
     
    val firstListenDate: String? = null,
     
    val bizTags: List<String> = emptyList(),
     
    val awards: List<String> = emptyList(),
)

 
data class FailedDownload(val song: Song, val reason: String)

@Immutable
data class DownloadSource(val id: Long, val name: String) {
    companion object {
         
        const val LIKED_ID = -1L

        val LIKED = DownloadSource(LIKED_ID, "我喜欢的音乐")
    }
}

 
@Immutable
data class PlayRecord(val song: Song, val playCount: Int, val score: Int, val firstPlayMs: Long? = null)

 
@Immutable

data class ArtistPost(
    val id: String,
    val author: String,
    val avatarUrl: String?,
    val text: String,
    val images: List<String> = emptyList(),
    val timeMs: Long = 0L,
    val likeCount: Long = 0L,
    val commentCount: Long = 0L,
    val threadId: String = "",
    val resourceId: Long = 0L,
    val liked: Boolean = false,
     
    val authorId: Long = 0L,
)

data class CommentItem(
    val user: String,
    val avatar: String?,
    val content: String,
    val liked: Int,
    val time: String,
     
    val id: Long = 0L,
     
    val mine: Boolean = false,
     
    val replyCount: Int = 0,
     
    val replyToUser: String = "",
)

 
@Immutable
data class HotSearch(val word: String, val score: Int, val iconUrl: String?)

@Immutable
data class AccountEntry(
    val authToken: String,
    val uid: Long,
    val nickname: String,
    val avatarUrl: String?,
     
    val tokenHint: String? = null,
)
