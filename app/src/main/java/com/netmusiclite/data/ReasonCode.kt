package com.netmusiclite.data

object ReasonCode {

    const val NET_OFFLINE = "N01"
    const val NET_TIMEOUT = "N02"
    const val NET_HTTP = "N03"
    const val NET_EMPTY = "N04"
    const val NET_PARSE = "N05"

    const val AUTH_LOGIN = "A01"
    const val AUTH_DENIED = "A02"
    const val AUTH_VIP = "A03"

    // 播放
    const val PLAY_SOURCE = "P01"
    const val PLAY_DECODE = "P02"
    const val PLAY_NETWORK = "P03"
    const val PLAY_OTHER = "P04"

    // 下载
    const val DL_URL = "D01"
    const val DL_HTTP = "D02"
    const val DL_WRITE = "D03"
    const val DL_EXCEPTION = "D04"
    const val DL_QUOTA = "D05"
    const val DL_CACHE_ONLY = "D06"

    // 私信 / 分享
    const val MSG_SEND = "M01"
    const val MSG_CONTENT = "M02"

    // 一起听
    const val LISTEN_CREATE = "L01"
    const val LISTEN_JOIN = "L02"
    const val LISTEN_SYNC = "L03"

    // 歌单 / 收藏 / 关注 / 评论 / 图片
    const val PLAYLIST = "Y01"
    const val COLLECT = "S01"
    const val FOLLOW = "S02"
    const val COMMENT = "C01"
    const val GALLERY = "G01"

    const val UPDATE_CHECK = "U01"
    const val UPDATE_INSTALL = "U02"
    const val VIP_TASK = "V01"
    const val PERMISSION = "X01"
    const val IO = "X02"
    const val NOT_READY = "X03"
    const val UNKNOWN = "X00"

    private const val MARK = "原因码"

     
    fun hasCode(text: String?): Boolean = text?.contains(MARK) == true

    

    fun append(text: String, code: String): String =
        if (text.isBlank() || code.isBlank() || hasCode(text)) text else "$text（$MARK $code）"

    

    fun decorate(text: String?): String? {
        if (text.isNullOrBlank() || hasCode(text) || !isFailure(text)) return text
        return append(text, guess(text))
    }

     
    fun isFailure(text: String): Boolean = FAILURE_WORDS.any { text.contains(it) }

    private val FAILURE_WORDS = arrayOf(
        "失败", "错误", "异常", "无法", "不可用", "未送达", "未就绪", "未登录",
        "超时", "断网", "拒绝", "打不开", "获取不到", "没有可", "未成功", "未完成",
        "已结束", "不在房间", "不支持", "暂不可用", "已下线", "请先登录", "请登录",
        "无权限", "未开启", "不存在",
    )

    

    fun guess(text: String): String = when {
        text.contains("超时") -> NET_TIMEOUT
        text.contains("未登录") || text.contains("登录态") || text.contains("重新登录") ||
            text.contains("登录失败") || text.contains("请先登录") || text.contains("请登录") -> AUTH_LOGIN
        text.contains("VIP") || text.contains("会员") || text.contains("版权") ||
            text.contains("付费") -> AUTH_VIP
        text.contains("额度") -> DL_QUOTA
        text.contains("仅支持缓存") || text.contains("不支持下载") -> DL_CACHE_ONLY
        text.contains("权限") -> PERMISSION
        text.contains("未就绪") || text.contains("请稍后") || text.contains("没有可") ||
            text.contains("暂不可用") || text.contains("已下线") || text.contains("不支持") -> NOT_READY
        text.contains("图片") || text.contains("相册") -> GALLERY
        text.contains("更新") -> UPDATE_CHECK
        text.contains("关注") -> FOLLOW
        text.contains("收藏") -> COLLECT
        text.contains("评论") || text.contains("点赞") -> COMMENT
        text.contains("歌单") -> PLAYLIST
        text.contains("私信") || text.contains("发送") || text.contains("邀请") ||
            text.contains("分享") || text.contains("未送达") -> MSG_SEND
        text.contains("房间") || text.contains("一起听") || text.contains("进房") ||
            text.contains("加入") || text.contains("乐迷团") -> LISTEN_JOIN
        text.contains("推荐") || text.contains("同步") -> LISTEN_SYNC
        text.contains("下载") || text.contains("直链") || text.contains("落盘") -> DL_EXCEPTION
        text.contains("播放") || text.contains("打不开") -> PLAY_OTHER
        text.contains("网络") || text.contains("连接") || text.contains("断网") ||
            text.contains("无响应") || text.contains("获取不到") -> NET_OFFLINE

        text.contains("获取失败") || text.contains("加载失败") -> NET_HTTP
        text.contains("签到") || text.contains("领取") -> VIP_TASK
        else -> UNKNOWN
    }

     
    fun download(reason: String): String {
        if (hasCode(reason)) return reason
        val code = when {
            reason.contains("额度") -> DL_QUOTA
            reason.contains("VIP") || reason.contains("会员") || reason.contains("版权") ||
                reason.contains("付费") || reason.contains("仅支持缓存") -> AUTH_VIP
            reason.contains("HTTP") -> {

                val status = Regex("""HTTP\s*(\d{3})""").find(reason)?.groupValues?.getOrNull(1)
                if (status != null) "$DL_HTTP-$status" else DL_HTTP
            }
            reason.contains("落盘") -> DL_WRITE
            reason.contains("直链") -> DL_URL
            reason.contains("空响应") || reason.contains("响应异常") -> NET_EMPTY
            reason.contains("接口失败") -> NET_HTTP
            else -> DL_EXCEPTION
        }
        return append(reason, code)
    }

     
    fun playback(errorCode: Int): String = "P$errorCode"
}
