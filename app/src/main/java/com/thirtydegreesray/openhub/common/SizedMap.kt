package com.thirtydegreesray.openhub.common

/** Insertion-ordered, bounded cache. Original implementation by ThirtyDegreesRay (2017). */
open class SizedMap<K, V> @JvmOverloads constructor(
    private val maxSize: Int = 64,
) : LinkedHashMap<K, V>() {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
        size > maxSize
}
