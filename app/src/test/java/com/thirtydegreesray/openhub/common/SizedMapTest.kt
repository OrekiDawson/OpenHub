package com.thirtydegreesray.openhub.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SizedMapTest {
    @Test
    fun defaultCapacityRetains64NewestInsertions() {
        val cache = SizedMap<Int, Int>()
        repeat(65) { cache[it] = it }
        assertEquals((1..64).toList(), cache.keys.toList())
    }

    @Test
    fun readAndReplacementDoNotRefreshInsertionOrder() {
        val cache = SizedMap<String, Int>(2)
        cache["first"] = 1
        cache["second"] = 2
        assertEquals(1, cache["first"])
        cache["first"] = 3
        assertEquals(listOf("first", "second"), cache.keys.toList())
        cache["third"] = 4
        assertEquals(listOf("second", "third"), cache.keys.toList())
    }

    @Test
    fun supportsNullKeysAndValuesLikeLinkedHashMap() {
        val cache = SizedMap<String?, Int?>(1)
        cache[null] = null
        assertTrue(cache.containsKey(null))
        cache["next"] = 1
        assertFalse(cache.containsKey(null))
    }

    @Test
    fun nonPositiveCapacityDoesNotRetainEntries() {
        for (capacity in listOf(0, -1)) {
            val cache = SizedMap<String, Int>(capacity)
            cache["ignored"] = 1
            assertTrue(cache.isEmpty())
        }
    }
}
