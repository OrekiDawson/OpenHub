package com.thirtydegreesray.openhub.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.lang.annotation.ElementType
import java.lang.annotation.RetentionPolicy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger

class AppEventBusTest {
    @Test
    fun subscribeHasJavaMethodTargetAndRuntimeRetention() {
        val annotation = Subscribe::class.java
        assertEquals(
            setOf(ElementType.METHOD),
            annotation.getAnnotation(java.lang.annotation.Target::class.java)?.value?.toSet(),
        )
        assertEquals(
            RetentionPolicy.RUNTIME,
            annotation.getAnnotation(java.lang.annotation.Retention::class.java)?.value,
        )
        assertTrue(TwoHandlers::class.java.getMethod("first", String::class.java)
            .isAnnotationPresent(annotation))
    }

    class TwoHandlers {
        val invoked = AtomicInteger()
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)

        @Subscribe
        fun first(@Suppress("UNUSED_PARAMETER") event: String) = receive()

        @Subscribe
        fun second(@Suppress("UNUSED_PARAMETER") event: String) = receive()

        private fun receive() {
            if (invoked.incrementAndGet() == 1) {
                entered.countDown()
                check(resume.await(5, SECONDS))
            }
        }
    }

    @Test
    fun removedSubscriberDoesNotReceiveRemainingHandlersDuringPost() {
        val bus = AppEventBus.Bus()
        val subscriber = TwoHandlers()
        bus.register(subscriber)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val posted = executor.submit { bus.post("event") }
            assertTrue(subscriber.entered.await(5, SECONDS))
            bus.unregister(subscriber)
            subscriber.resume.countDown()
            posted.get(5, SECONDS)
            assertEquals(1, subscriber.invoked.get())
        } finally {
            subscriber.resume.countDown()
            executor.shutdownNow()
        }
    }

    class CountingSubscriber {
        val received = AtomicInteger()

        @Subscribe
        fun first(@Suppress("UNUSED_PARAMETER") event: String) {
            received.incrementAndGet()
        }

        @Subscribe
        fun second(@Suppress("UNUSED_PARAMETER") event: String) {
            received.incrementAndGet()
        }
    }

    @Test
    fun replacingRegistrationKeepsAlreadyClaimedHandlerOnly() {
        val bus = AppEventBus.Bus()
        val subscriber = CountingSubscriber()
        val claimed = CountDownLatch(1)
        val resume = CountDownLatch(1)
        bus.register(subscriber)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val posted = executor.submit {
                bus.dispatch("old event") {
                    claimed.countDown()
                    check(resume.await(5, SECONDS))
                }
            }
            assertTrue(claimed.await(5, SECONDS))
            bus.unregister(subscriber)
            bus.register(subscriber)
            assertEquals(0, subscriber.received.get())
            resume.countDown()
            posted.get(5, SECONDS)
            assertEquals(1, subscriber.received.get())
            bus.post("new event")
            assertEquals(3, subscriber.received.get())
        } finally {
            resume.countDown()
            executor.shutdownNow()
        }
    }

    data class NestedEvent(val length: Int)

    class ReentrantSubscriber(private val bus: AppEventBus.Bus) {
        var receiverThread: Thread? = null

        @Subscribe
        fun outer(value: String) {
            bus.post(NestedEvent(value.length))
        }

        @Subscribe
        fun inner(value: NestedEvent) {
            check(value.length == 5)
            receiverThread = Thread.currentThread()
            bus.unregister(this)
        }
    }

    @Test(timeout = 5000)
    fun nestedPostCanUnregisterOnThePostingThread() {
        val bus = AppEventBus.Bus()
        val subscriber = ReentrantSubscriber(bus)
        bus.register(subscriber)
        bus.post("event")
        assertEquals(Thread.currentThread(), subscriber.receiverThread)
        assertFalse(bus.isRegistered(subscriber))
    }
}
