package com.lane.dualtest

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

object DiagLog {
    private val entries = CopyOnWriteArrayList<String>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun log(tag: String, msg: String) {
        val line = "[${timeFmt.format(Date())}] [$tag] $msg"
        entries.add(line)
        while (entries.size > 120) entries.removeAt(0)
        android.util.Log.d("EVL_$tag", msg)
        listeners.forEach { it.invoke() }
    }

    fun getAllText(): String = entries.joinToString("\n")
    fun clear() { entries.clear(); listeners.forEach { it.invoke() } }
    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
}
