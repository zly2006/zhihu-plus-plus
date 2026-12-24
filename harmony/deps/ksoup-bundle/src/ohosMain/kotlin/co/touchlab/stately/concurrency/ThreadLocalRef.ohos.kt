package co.touchlab.stately.concurrency

import kotlinx.atomicfu.atomic
import kotlin.native.concurrent.ThreadLocal

private val nextThreadLocalId = atomic(0)

@ThreadLocal
private object OhosThreadLocalStorage {
    val values = mutableMapOf<Int, Any?>()
}

actual class ThreadLocalRef<T> actual constructor() {
    private val id = nextThreadLocalId.incrementAndGet()

    @Suppress("UNCHECKED_CAST")
    actual fun get(): T? = OhosThreadLocalStorage.values[id] as T?

    actual fun set(value: T?) {
        if (value == null) {
            OhosThreadLocalStorage.values.remove(id)
        } else {
            OhosThreadLocalStorage.values[id] = value
        }
    }

    actual fun remove() {
        OhosThreadLocalStorage.values.remove(id)
    }
}
