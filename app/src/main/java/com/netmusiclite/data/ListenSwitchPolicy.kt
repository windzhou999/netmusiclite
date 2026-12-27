package com.netmusiclite.data

internal enum class SwitchAction { APPLY, REPAIR, DROP }

 
internal class ListenSwitchPolicy {
    private val previous = linkedSetOf<Long>()
    private var expected = 0L
    private var repaired = false

    fun reset() {
        previous.clear()
        expected = 0L
        repaired = false
    }

    fun local(type: String, former: Long, target: Long): String {
        if (type !in switches || target <= 0L) return type
        val source = former.takeIf { it > 0L } ?: expected
        if (source != expected) reset()
        if (source > 0L) previous.add(source)
        previous.remove(target)
        if (previous.size > 8) previous.remove(previous.first())
        expected = target
        repaired = false
        // 手表可能随机播放、跳灰歌，手机按自己的队列算下一首不一定是同一首。
        return "GOTO"
    }

    fun remote(type: String, target: Long, current: Long): SwitchAction {
        if (type in switches) {
            reset()
            return SwitchAction.APPLY
        }
        if (type !in states || current != expected || expected == 0L) return SwitchAction.APPLY
        // 心跳聚合的同歌 PLAY 不能证明对端已经跟随。
        if (target == expected) return SwitchAction.APPLY
        if (target !in previous) {
            reset()
            return SwitchAction.APPLY
        }
        if (repaired) return SwitchAction.DROP
        repaired = true
        return SwitchAction.REPAIR
    }


    fun mayEcho(sender: Long, me: Long) = sender <= 0L || me <= 0L || sender == me

    fun nextSequence(local: Int, server: Int) = maxOf(local, server) + 1

    fun anchor(ids: List<Long>, confirmed: List<Long>, target: Long, remote: Long,
               seq: Int, remoteSeq: Int): Int {
        if (ids != confirmed || target != remote || seq != remoteSeq || target <= 0L) return -1
        return ids.indexOf(target)
    }

    private companion object {
        val switches = setOf("NEXT", "PREVIOUS", "PREV", "GOTO")
        val states = setOf("PLAY", "PAUSE", "PROGRESS", "SEEK")
    }
}
