package com.thirtydegreesray.openhub.ui.widget

import java.util.Random

/** 所有 Matrix 装饰动画唯一允许使用的可打印 ASCII 字符池。 */
object MatrixCharacterSet {
    const val GLYPHS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*()-_=+[]{};:,.<>/?|\\~"

    @JvmStatic
    fun randomGlyph(random: Random): Char = GLYPHS[random.nextInt(GLYPHS.length)]

    @JvmStatic
    fun containsOnlyPrintableAscii(value: String): Boolean = value.all { it.code in 0x20..0x7E }
}
