package co.touchlab.stately.concurrency

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

open class Synchronizable : SynchronizedObject()

inline fun <R> Synchronizable.synchronize(block: () -> R): R = synchronized(this, block)

expect class ThreadLocalRef<T>() {
    fun get(): T?
    fun set(value: T?)
    fun remove()
}

var <T> ThreadLocalRef<T>.value: T?
    get() = get()
    set(value) = set(value)
