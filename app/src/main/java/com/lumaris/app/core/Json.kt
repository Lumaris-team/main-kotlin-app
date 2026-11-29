package com.lumaris.app.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/// D1 rows arrive as JsonObject with mixed types — mirrors J.* in JSON.swift.
typealias Row = JsonObject

fun JsonElement?.asString(): String = when (this) {
    null, JsonNull -> ""
    is JsonPrimitive -> contentOrNull ?: ""
    else -> toString()
}

fun Row.str(key: String): String = this[key].asString()

fun Row.optStr(key: String): String? = str(key).ifEmpty { null }

fun Row.int(key: String): Int {
    val el = this[key] ?: return 0
    if (el is JsonPrimitive) {
        el.intOrNull?.let { return it }
        el.longOrNull?.let { return it.toInt() }
        el.doubleOrNull?.let { return it.toInt() }
        el.contentOrNull?.toIntOrNull()?.let { return it }
    }
    return 0
}

fun Row.bool(key: String): Boolean {
    val el = this[key] ?: return false
    if (el is JsonPrimitive) {
        el.booleanOrNull?.let { return it }
        return el.contentOrNull == "1" || el.contentOrNull.equals("true", ignoreCase = true)
    }
    return false
}

fun parseDate(s: String): Date? {
    if (s.isEmpty()) return null
    // ISO-8601 variants
    for (pattern in listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss"
    )) {
        try {
            val f = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = if (pattern.endsWith("XXX") || pattern.endsWith("'Z'")) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
            }
            f.isLenient = false
            f.parse(s)?.let { return it }
        } catch (_: Exception) {}
    }
    // Bare day
    try {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }
        f.parse(s.take(10))?.let { return it }
    } catch (_: Exception) {}
    return null
}

fun Row.date(key: String): Date? = parseDate(str(key))

// Repeat rows (repeat_tasks/repeat_events) have no is_done column: done state
// is tracked per occurrence in done_dates, next_date = nearest pending day.
// A repeat row counts as done only when no occurrence remains.
fun Row.isDone(table: String): Boolean =
    if (table.contains("repeat")) str("next_date").isEmpty() else bool("is_done")

/// Display/sort date: repeat rows surface their next pending occurrence
/// rather than the (possibly old) remind_date anchor.
fun Row.dueDate(table: String): Date? {
    if (table.contains("repeat")) {
        val nd = str("next_date")
        if (nd.isNotEmpty()) return parseDate(nd) ?: date("remind_date")
    }
    return date("remind_date")
}

/// Local "YYYY-MM-DD" — sent with task toggles so the backend resolves
/// recurring occurrences against the user's day, not UTC.
fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun fmtDate(d: Date?): String {
    if (d == null) return "—"
    return SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("fr-FR")).format(d)
}

fun fmtDateTime(d: Date?): String {
    if (d == null) return "—"
    return SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("fr-FR")).format(d)
}

/// Estimated work time stored in minutes (may exceed 60).
fun fmtDuration(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60; val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${h}h${m.toString().padStart(2, '0')}"
        h > 0 -> "${h}h"
        else -> "${m} min"
    }
}

fun fmtDayTitle(d: Date): String {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }
    val day = today.format(d)
    val now = Date()
    if (day == today.format(now)) return "Aujourd'hui"
    val cal = java.util.Calendar.getInstance()
    cal.time = now; cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
    if (day == today.format(cal.time)) return "Demain"
    return SimpleDateFormat("EEEE d MMMM", Locale.forLanguageTag("fr-FR")).format(d).replaceFirstChar { it.uppercase() }
}

fun List<JsonElement>.objects(): List<Row> =
    mapNotNull { (it as? JsonObject) }

fun JsonElement?.asArray(): List<JsonElement> =
    (this as? JsonArray)?.toList() ?: emptyList()
