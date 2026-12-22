package com.lagradost.quicknovel.util

class Event<T> {
    private val observers = mutableSetOf<(T) -> Unit>()
    private val lock = Any()

    operator fun plusAssign(observer: (T) -> Unit) {
        synchronized(lock) {
            observers.add(observer)
        }
    }

    operator fun minusAssign(observer: (T) -> Unit) {
        synchronized(lock) {
            observers.remove(observer)
        }
    }

    operator fun invoke(value: T) {
        val snapshot = synchronized(lock) {
            observers.toList()
        }
        for (observer in snapshot) {
            observer(value)
        }
    }
}