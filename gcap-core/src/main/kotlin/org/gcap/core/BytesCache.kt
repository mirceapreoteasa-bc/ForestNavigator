package org.gcap.core

import java.util.Locale

/**
 * Least-recently-used cache of file bytes with a hard memory budget, safe to use from the
 * loader threads and the screen at once.
 *
 * A file bigger than the whole budget is not kept at all: holding it would be the memory
 * problem the cap exists to prevent. Keys ignore case because the folder lookup does.
 */
class BytesCache(private val budgetBytes: Long = DEFAULT_BUDGET_BYTES) {
    private val map = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
    private var total = 0L

    @Synchronized
    fun get(key: String): ByteArray? = map[norm(key)]

    @Synchronized
    fun put(key: String, value: ByteArray): Boolean {
        val k = norm(key)
        removeLocked(k)
        if (value.size.toLong() > budgetBytes) return false
        map[k] = value
        total += value.size
        evictLocked(keep = k)
        return true
    }

    @Synchronized
    fun remove(key: String) = removeLocked(norm(key))

    @Synchronized
    fun clear() {
        map.clear()
        total = 0L
    }

    @Synchronized
    fun totalBytes(): Long = total

    @Synchronized
    fun size(): Int = map.size

    private fun removeLocked(k: String) {
        val old = map.remove(k)
        if (old != null) total -= old.size
    }

    private fun evictLocked(keep: String) {
        if (total <= budgetBytes) return
        val it = map.entries.iterator()
        while (total > budgetBytes && it.hasNext()) {
            val e = it.next()
            if (e.key == keep) continue
            total -= e.value.size
            it.remove()
        }
    }

    private fun norm(key: String) = key.lowercase(Locale.ROOT)

    companion object {
        const val DEFAULT_BUDGET_BYTES = 64L * 1024 * 1024
    }
}
