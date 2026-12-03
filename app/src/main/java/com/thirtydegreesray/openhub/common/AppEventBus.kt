package com.thirtydegreesray.openhub.common

import com.thirtydegreesray.openhub.util.AppLog
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/** 同步分发应用内事件。订阅方法在发帖线程运行，不持有事件总线的锁。 */
enum class AppEventBus {
    INSTANCE;

    val eventBus = Bus()

    class Bus {
        private class Registration(val methods: List<Method>)
        private val subscribers = ConcurrentHashMap<Any, Registration>()

        fun register(subscriber: Any) {
            val methods = subscriber.javaClass.methods.filter {
                it.isAnnotationPresent(Subscribe::class.java) && it.parameterCount == 1
            }
            require(methods.isNotEmpty()) {
                "${subscriber.javaClass.name} has no public @Subscribe methods"
            }
            subscribers[subscriber] = Registration(methods)
        }

        fun unregister(subscriber: Any) {
            subscribers.remove(subscriber)
        }

        fun isRegistered(subscriber: Any): Boolean = subscribers.containsKey(subscriber)

        fun post(event: Any) {
            for ((subscriber, registration) in subscribers) {
                for (method in registration.methods) {
                    if (!method.parameterTypes[0].isInstance(event)) continue
                    // 回调可注销或替换订阅；迭代器里的旧注册不能继续收到本次事件。
                    if (subscribers[subscriber] !== registration) break
                    try {
                        method.invoke(subscriber, event)
                    } catch (failure: InvocationTargetException) {
                        when (val cause = failure.cause) {
                            is RuntimeException -> throw cause
                            is Error -> throw cause
                            else -> AppLog.e("AppEventBus", "subscriber failed", cause)
                        }
                    } catch (failure: IllegalAccessException) {
                        AppLog.e("AppEventBus", "subscriber not reachable", failure)
                    }
                }
            }
        }
    }
}
