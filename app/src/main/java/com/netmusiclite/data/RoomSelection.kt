package com.netmusiclite.data

internal fun roomAdditions(queue: List<Song>, incoming: List<Song>): List<Song> {
    val seen = queue.mapTo(HashSet()) { it.id }
    return incoming.filter { it.id > 0L && seen.add(it.id) }
}
