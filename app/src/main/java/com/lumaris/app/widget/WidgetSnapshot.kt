package com.lumaris.app.widget

import android.content.Context
import android.content.SharedPreferences
import com.lumaris.app.core.Row
import com.lumaris.app.core.fmtDate
import com.lumaris.app.core.date
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Date

/// Widget snapshot — mirrors WidgetSnapshot.swift: everything the home-screen
/// widgets need, persisted as JSON in SharedPreferences so Glance (a separate
/// process) can read it without touching the app's ViewModel.
data class WidgetSnapshot(
    var updatedAt: Long = 0L,
    var tasksRemaining: Int = 0,
    var tasksDueToday: Int = 0,
    var taskItems: List<Item> = emptyList(),
    var nextTestTitle: String = "",
    var nextTestSubject: String = "",
    var nextTestDate: String = "",
    var nextTestDays: Int = -1,
    var cardsDue: Int = 0,
    var cardsTotal: Int = 0,
    var lastGradeTitle: String = "",
    var lastGradeSubject: String = "",
    var lastGradeValue: String = "",
    var lastGradeDate: String = "",
    var average: Double? = null,
    var averageLabel: String = "",
    var homeworkOpen: Int = 0,
    var homeworkItems: List<Item> = emptyList(),
) {
    data class Item(val title: String, val sub: String)

    companion object {
        private const val PREFS = "lumaris_widgets"
        private const val KEY = "snapshot"
        private val json = Json { ignoreUnknownKeys = true }

        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun load(context: Context): WidgetSnapshot {
            val raw = prefs(context).getString(KEY, null) ?: return WidgetSnapshot()
            return try {
                val o = json.parseToJsonElement(raw) as? JsonObject ?: return WidgetSnapshot()
                WidgetSnapshot(
                    updatedAt = (o["updatedAt"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L,
                    tasksRemaining = o.int("tasksRemaining"),
                    tasksDueToday = o.int("tasksDueToday"),
                    taskItems = o.items("taskItems"),
                    nextTestTitle = o.str("nextTestTitle"),
                    nextTestSubject = o.str("nextTestSubject"),
                    nextTestDate = o.str("nextTestDate"),
                    nextTestDays = o.int("nextTestDays"),
                    cardsDue = o.int("cardsDue"),
                    cardsTotal = o.int("cardsTotal"),
                    lastGradeTitle = o.str("lastGradeTitle"),
                    lastGradeSubject = o.str("lastGradeSubject"),
                    lastGradeValue = o.str("lastGradeValue"),
                    lastGradeDate = o.str("lastGradeDate"),
                    average = (o["average"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull(),
                    averageLabel = o.str("averageLabel"),
                    homeworkOpen = o.int("homeworkOpen"),
                    homeworkItems = o.items("homeworkItems"),
                )
            } catch (_: Exception) { WidgetSnapshot() }
        }

        fun save(context: Context, snap: WidgetSnapshot) {
            val o = buildJsonObject {
                put("updatedAt", snap.updatedAt)
                put("tasksRemaining", snap.tasksRemaining)
                put("tasksDueToday", snap.tasksDueToday)
                put("taskItems", snap.taskItems.map { buildJsonObject {
                    put("title", it.title); put("sub", it.sub) } }.let { JsonArray(it) })
                put("nextTestTitle", snap.nextTestTitle)
                put("nextTestSubject", snap.nextTestSubject)
                put("nextTestDate", snap.nextTestDate)
                put("nextTestDays", snap.nextTestDays)
                put("cardsDue", snap.cardsDue)
                put("cardsTotal", snap.cardsTotal)
                put("lastGradeTitle", snap.lastGradeTitle)
                put("lastGradeSubject", snap.lastGradeSubject)
                put("lastGradeValue", snap.lastGradeValue)
                put("lastGradeDate", snap.lastGradeDate)
                snap.average?.let { put("average", it) }
                put("averageLabel", snap.averageLabel)
                put("homeworkOpen", snap.homeworkOpen)
                put("homeworkItems", snap.homeworkItems.map { buildJsonObject {
                    put("title", it.title); put("sub", it.sub) } }.let { JsonArray(it) })
            }
            prefs(context).edit().putString(KEY, o.toString()).apply()
        }

        /// Shortcut-style JSON payloads (tasksOpen, nextTest, flashcards, …) —
        /// same keys as ShortcutJSONStore on iOS, readable by future Android
        /// shortcuts/assistant actions.
        fun savePayload(context: Context, key: String, payload: JsonObject) {
            prefs(context).edit().putString("payload_$key", payload.toString()).apply()
        }

        fun loadPayload(context: Context, key: String): JsonObject? {
            val raw = prefs(context).getString("payload_$key", null) ?: return null
            return try { json.parseToJsonElement(raw) as? JsonObject } catch (_: Exception) { null }
        }

        fun freshnessText(context: Context): String {
            val snap = load(context)
            if (snap.updatedAt <= 0L) return "Ouvrez Lumaris pour synchroniser"
            val mins = ((System.currentTimeMillis() - snap.updatedAt) / 60_000).toInt()
            if (mins < 1) return "À l'instant"
            if (mins < 60) return "Il y a $mins min"
            return "Il y a ${mins / 60} h"
        }

        private fun JsonObject.str(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""
        private fun JsonObject.int(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
        private fun JsonObject.items(k: String): List<Item> =
            (this[k] as? JsonArray)?.mapNotNull {
                val o = it as? JsonObject ?: return@mapNotNull null
                Item(o.str("title"), o.str("sub"))
            } ?: emptyList()
    }
}

/// Helpers used by WidgetSync payload builders.
internal fun Row.dateOrNull(key: String): Date? = date(key)
internal fun fmtDay(d: Date?): String = if (d == null) "" else fmtDate(d)
