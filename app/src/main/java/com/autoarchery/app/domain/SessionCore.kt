package com.autoarchery.app.domain

object SessionCore {
    init { System.loadLibrary("session_core") }
    external fun duplicate(dx: Float, dy: Float, elapsedMs: Long): Boolean
    external fun totals(entries: Long): Int
    external fun allowed(count: Int, capacity: Int, pending: Int, action: Int): Boolean
    const val APPEND = 0
    const val CLOSE = 1
    const val CLOSE_EARLY = 2
    const val FINISH = 3
}

/** Recent accepted events only. A repeated observation renews the quiet period. */
internal class EventHistory {
    private data class Entry(val x: Float, val y: Float, var time: Long)
    private val events = ArrayDeque<Entry>()
    fun repeated(x: Float, y: Float, time: Long): Boolean {
        val event = events.lastOrNull { SessionCore.duplicate(x-it.x, y-it.y, time-it.time) } ?: return false
        event.time = time
        return true
    }
    fun accept(x: Float, y: Float, time: Long) {
        if (events.size == 6) events.removeFirst()
        events.addLast(Entry(x,y,time))
    }
    fun clear() = events.clear()
}
