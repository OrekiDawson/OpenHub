package com.thirtydegreesray.openhub.common

/** Marks a public single-parameter event handler, called on the posting thread. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Subscribe
