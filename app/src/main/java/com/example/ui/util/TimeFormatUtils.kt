package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hmFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm", Locale.getDefault())
}

private val hmsFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm:ss", Locale.getDefault())
}

fun formatTimeHm(millis: Long): String {
    if (millis <= 0L) return "--:--"
    return hmFormatter.get()?.format(Date(millis)) ?: "--:--"
}

fun formatTimeHms(millis: Long): String {
    if (millis <= 0L) return "--:--:--"
    return hmsFormatter.get()?.format(Date(millis)) ?: "--:--:--"
}
