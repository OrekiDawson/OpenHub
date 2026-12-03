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

        /**
         * 注销或替换阻止旧注册取得新回调资格，已取得资格的回调不会撤回。
         * 已取得资格的回调可能在注销返回后才进入方法体，因此不会等待回调或持锁调用。
         */
        fun post(event: Any) = dispatch(event, null)

        internal fun dispatch(event: Any, afterClaim: (() -> Unit)?) {
            for ((subscriber, registration) in subscribers) {
                for (method in registration.methods) {
                    if (!method.parameterTypes[0].isInstance(event)) continue
                    // 无状态变化的原子条件替换，与 remove/put 排序；Registration 默认按身份比较。
                    if (!subscribers.replace(subscriber, registration, registration)) break
                    afterClaim?.invoke()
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
