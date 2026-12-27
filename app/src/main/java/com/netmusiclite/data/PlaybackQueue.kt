package com.netmusiclite.data

 
internal class PlaybackQueue(private val choose: (List<Int>) -> Int = { it.random() }) {
    private val plan = ArrayDeque<Int>()
    private var plannedSize = 0
    fun isEmpty() = plan.isEmpty()
    fun clear() {
        plan.clear()
        plannedSize = 0
    }

    fun seed(size: Int, index: Int, shuffle: Boolean, priority: List<Int> = emptyList()) {
        clear()
        if (!shuffle || size <= 1) return
        plannedSize = size
        val pinned = priority.filter { it in 0 until size && it != index }.toSet()
        plan.addAll(pinned)
        val pool = (0 until size).filter { it != index && it !in pinned }.toMutableList()
        while (plan.size < 2 && pool.isNotEmpty()) {
            val first = choose(pool)
            plan.add(first)
            pool.remove(first)
        }
        pool.shuffle()
        plan.addAll(pool)
    }

    // Each subsequent round contains every entry, including the previous round's last
    // track. Only the first draw excludes it, so a boundary never repeats a track.
    private fun ensurePlan(size: Int, index: Int) {
        if (plannedSize == 0 || size < plannedSize || plan.firstOrNull() == index) {
            seed(size, index, true)
        }
        if (size > plannedSize) {
            val additions = (plannedSize until size).filter { it != index }.shuffled()
            plan.addAll(additions)
            plannedSize = size
        }
        if (plan.isEmpty()) {
            seed(size, index, true)
            plan.add(kotlin.random.Random.nextInt(1, plan.size + 1), index)
        }
    }

    fun advance(size: Int, index: Int, shuffle: Boolean): Int {
        require(size > 0)
        if (!shuffle || size == 1) return (index + 1) % size
        ensurePlan(size, index)
        return plan.removeFirst()
    }

    fun upcoming(size: Int, index: Int, shuffle: Boolean, streaming: Boolean, count: Int): List<Int> {
        if (size == 0 || (streaming && index >= size - 1)) return emptyList()
        if (shuffle && size > 1) {
            ensurePlan(size, index)
            return plan.take(count)
        }
        return List(count) { (index + 1 + it) % size }
    }
}
