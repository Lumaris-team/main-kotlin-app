package com.lumaris.app.widget

import android.content.Context
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.Row
import com.lumaris.app.core.asArray
import com.lumaris.app.core.bool
import com.lumaris.app.core.date
import com.lumaris.app.core.dueDate
import com.lumaris.app.core.fmtDate
import com.lumaris.app.core.int
import com.lumaris.app.core.isDone
import com.lumaris.app.core.optStr
import com.lumaris.app.core.str
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt

/// Builds the widget snapshot + Shortcut-style JSON payloads from live
/// workspace + ÉcoleDirecte data, then persists them for Glance widgets.
/// Port of WidgetSync.swift — every section is best-effort.
object WidgetSync {
    private const val MIN_INTERVAL_MS = 300_000L // 5 min

    @Volatile private var lastRun = 0L

    private val gradeTerms = setOf("trimestre1", "trimestre2", "trimestre3", "examen_blanc", "annee")
    private val termLabels = mapOf(
        "trimestre1" to "T1", "trimestre2" to "T2", "trimestre3" to "T3",
        "examen_blanc" to "EB", "annee" to "Année",
    )
    private val dayNames = listOf("dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi")
    private val dayOrder = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

    suspend fun refresh(
        context: Context,
        tables: Map<String, List<Row>>,
        subjects: List<Row>,
        chapters: List<Row>,
        api: ApiClient,
        force: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRun < MIN_INTERVAL_MS) return
        lastRun = now

        val subjectName = { id: Int ->
            subjects.firstOrNull { it.int("subject_id") == id }?.str("subject_name") ?: ""
        }

        var snap = WidgetSnapshot(updatedAt = now)

        // --- Tasks ---
        data class OpenTask(val title: String, val date: Date?, val subject: String)
        val open = mutableListOf<OpenTask>()
        var todayCount = 0
        val cal = Calendar.getInstance()
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
        for (table in listOf("tasks", "repeat_tasks")) {
            for (row in tables[table] ?: emptyList()) {
                if (row.isDone(table)) continue
                val title = row.str("title")
                if (title.isEmpty()) continue
                val d = row.dueDate(table)
                val subject = subjectName(row.int("subject_id"))
                open += OpenTask(title, d, subject)
                if (d != null && isSameDay(d, today)) todayCount++
            }
        }
        open.sortWith { a, b ->
            when {
                a.date != null && b.date != null -> a.date.compareTo(b.date)
                a.date != null -> -1
                b.date != null -> 1
                else -> a.title.compareTo(b.title)
            }
        }
        snap.tasksRemaining = open.size
        snap.tasksDueToday = todayCount
        snap.taskItems = open.take(4).map {
            WidgetSnapshot.Item(
                title = it.title,
                sub = if (it.subject.isEmpty()) fmtDate(it.date)
                      else "${it.subject} · ${fmtDate(it.date)}",
            )
        }
        savePayload(context, "tasksOpen", buildJsonObject {
            put("count", open.size)
            put("tasks", JsonArray(open.map {
                buildJsonObject {
                    put("title", it.title)
                    it.date?.let { d -> put("date", isoDay(d)) }
                    put("subject", it.subject)
                }
            }))
        })

        // --- Next chapter test ---
        val upcoming = chapters.mapNotNull { c ->
            val d = c.date("tests_date") ?: return@mapNotNull null
            if (d.before(today)) return@mapNotNull null
            Triple(c.str("lesson_name"), subjectName(c.int("subject_id")), d)
        }.sortedBy { it.third }
        upcoming.firstOrNull()?.let { (name, subject, d) ->
            snap.nextTestTitle = name
            snap.nextTestSubject = subject
            snap.nextTestDate = fmtDate(d)
            val days = ((d.time - today.time) / 86_400_000L).toInt()
            snap.nextTestDays = days
        }
        savePayload(context, "nextTest", buildJsonObject {
            put("title", snap.nextTestTitle)
            put("subject", snap.nextTestSubject)
            put("date", snap.nextTestDate)
            put("days", snap.nextTestDays)
        })

        // --- Flashcards SM-2 ---
        runCatching {
            val status = api.learning("review-status")
            snap.cardsDue = status.int("due")
            snap.cardsTotal = status.int("total")
            savePayload(context, "flashcards", buildJsonObject {
                put("total", snap.cardsTotal)
                put("due", snap.cardsDue)
                put("mature", status.int("mature"))
                put("fresh", status.int("fresh"))
            })
        }

        // --- ÉcoleDirecte (best effort) ---
        refreshED(context, api, snap)

        WidgetSnapshot.save(context, snap)
    }

    // MARK: - ÉcoleDirecte

    private suspend fun refreshED(context: Context, api: ApiClient, snap: WidgetSnapshot) {
        val (gradesResp, averagesResp, homeworksResp, timetableResp) = coroutineScope {
            val g = async { runCatching { api.edGet("grades", mapOf("filter" to "true")) }.getOrNull() }
            val a = async { runCatching { api.edGet("averages") }.getOrNull() }
            val h = async { runCatching { api.edGet("homeworks", mapOf("filter" to "true")) }.getOrNull() }
            val t = async { runCatching { api.edGet("timetable", mapOf("filter" to "true")) }.getOrNull() }
            Quad(g.await(), a.await(), h.await(), t.await())
        }

        // ----- Grades -----
        var gradeItems = emptyList<Row>()
        if (gradesResp != null && !gradesResp.bool("qcm_required")) {
            gradeItems = flattenGrades(gradesResp)
            gradeItems.firstOrNull()?.let { latest ->
                snap.lastGradeTitle = latest.str("title")
                snap.lastGradeSubject = latest.str("subject")
                snap.lastGradeValue = latest.str("value20")
                snap.lastGradeDate = latest.str("date")
            }
            val keys = gradeItems.map { gradeKey(it) }.toSet()
            val seen = WidgetSnapshot.prefs(context).getStringSet("seen_grade_keys", null)
            val fresh = if (seen == null) {
                savePayload(context, "newGrades", buildJsonObject {
                    put("count", 0); put("grades", JsonArray(emptyList())); put("note", "first_sync")
                })
                emptyList()
            } else {
                gradeItems.filter { !seen.contains(gradeKey(it)) }
            }
            if (seen != null) {
                savePayload(context, "newGrades", buildJsonObject {
                    put("count", fresh.size)
                    put("grades", JsonArray(fresh))
                })
            }
            WidgetSnapshot.prefs(context).edit().putStringSet("seen_grade_keys", keys).apply()
        }
        savePayload(context, "allGrades", buildJsonObject {
            put("count", gradeItems.size)
            put("grades", JsonArray(gradeItems))
        })

        // ----- Averages -----
        if (averagesResp != null && !averagesResp.bool("qcm_required")) {
            val avgPayload = buildJsonObject {
                for ((key, termEl) in averagesResp) {
                    val term = termEl as? JsonObject ?: continue
                    val avg = (term["moyenne_generale"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.content?.toDoubleOrNull() ?: continue
                    if (avg > 0) put(key, ((avg * 100).roundToInt()) / 100.0)
                }
            }
            (avgPayload["annee"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.let {
                snap.average = it; snap.averageLabel = "Moyenne année"
            } ?: avgPayload.values.firstNotNullOfOrNull {
                (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
            }?.let {
                if (snap.average == null) { snap.average = it; snap.averageLabel = "Moyenne" }
            }
            savePayload(context, "averages", avgPayload)
        }

        // ----- Homeworks -----
        if (homeworksResp != null && !homeworksResp.bool("qcm_required")) {
            val byDate = homeworksResp["data"] as? JsonObject
            val hwItems = mutableListOf<Row>()
            byDate?.forEach { (date, listEl) ->
                listEl.asArray().forEach { dEl ->
                    val d = dEl as? JsonObject ?: return@forEach
                    val af = d["aFaire"] as? JsonObject
                    val done = d.bool("fait") || d.bool("effectue") || (af?.bool("fait") ?: false)
                    hwItems += buildJsonObject {
                        put("date", date)
                        put("title", hwTitle(d))
                        put("subject", hwSubject(d))
                        put("done", done)
                    }
                }
            }
            hwItems.sortBy { it.str("date") }
            val openHw = hwItems.filter { !it.bool("done") }
            snap.homeworkOpen = openHw.size
            snap.homeworkItems = openHw.take(3).map {
                val subj = it.str("subject")
                WidgetSnapshot.Item(
                    title = it.str("title"),
                    sub = (if (subj.isEmpty()) "" else "$subj · ") + it.str("date"),
                )
            }
            savePayload(context, "homeworksOpen", buildJsonObject {
                put("count", openHw.size)
                put("items", JsonArray(openHw))
            })
        }

        // ----- Timetable -----
        if (timetableResp != null && !timetableResp.bool("qcm_required")) {
            val cancelled = mutableListOf<JsonObject>()
            for ((weekKey, weekLabel) in listOf("semaineA" to "A", "semaineB" to "B")) {
                val week = timetableResp[weekKey] as? JsonObject ?: continue
                for (day in dayOrder) {
                    week[day].asArray().forEach { cEl ->
                        val c = cEl as? JsonObject ?: return@forEach
                        if (!isCancelled(c)) return@forEach
                        cancelled += buildJsonObject {
                            put("week", weekLabel); put("day", day)
                            put("subject", courseSubject(c))
                            put("start", c.str("horaireDebut")); put("end", c.str("horaireFin"))
                            put("teacher", c.str("enseignant")); put("room", c.str("salle"))
                        }
                    }
                }
            }
            savePayload(context, "cancelledCourses", buildJsonObject {
                put("count", cancelled.size); put("courses", JsonArray(cancelled))
            })

            val weekday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) // 1=dimanche
            val todayName = dayNames[weekday - 1]
            val todayCourses = ((timetableResp["semaineA"] as? JsonObject)?.get(todayName))
                .asArray().mapNotNull { it as? JsonObject }
                .filter { !isCancelled(it) }
                .sortedBy { it.str("horaireDebut") }
                .map { c -> buildJsonObject {
                    put("subject", courseSubject(c))
                    put("start", c.str("horaireDebut")); put("end", c.str("horaireFin"))
                    put("teacher", c.str("enseignant")); put("room", c.str("salle"))
                } }
            savePayload(context, "todayCourses", buildJsonObject {
                put("day", todayName); put("count", todayCourses.size)
                put("courses", JsonArray(todayCourses))
            })
        }
    }

    // MARK: - Payload builders

    private fun flattenGrades(resp: Row): List<Row> {
        val items = mutableListOf<Row>()
        for ((term, matieresEl) in resp) {
            if (term !in gradeTerms) continue
            val subjects = matieresEl as? JsonObject ?: continue
            for ((subject, notesEl) in subjects) {
                notesEl.asArray().forEach { nEl ->
                    val n = nEl as? JsonObject ?: return@forEach
                    items += buildJsonObject {
                        put("subject", subject)
                        put("title", n.str("titre").ifEmpty { "Évaluation" })
                        put("term", termLabels[term] ?: term)
                        put("note", n.str("note"))
                        put("noteSur", n.str("noteSur"))
                        put("value20", gradeValue20(n))
                        put("coefficient", n.str("coefficient"))
                        put("date", n.str("date"))
                    }
                }
            }
        }
        return items.sortedByDescending { it.str("date") }
    }

    private fun gradeKey(g: Row) = "${g.str("subject")}|${g.str("title")}|${g.str("date")}|${g.str("note")}"

    private fun gradeValue20(n: Row): String {
        val v = n.str("note").replace(",", ".").toDoubleOrNull() ?: return ""
        val s = n.str("noteSur").replace(",", ".").toDoubleOrNull() ?: return ""
        if (s <= 0) return ""
        return "%.1f/20".format(v / s * 20)
    }

    private fun isCancelled(c: Row) = c.bool("isAnnule") || c.str("isAnnule") == "true"

    private fun courseSubject(c: Row): String {
        val s = c.str("matiereEnseignee")
        if (s.isNotEmpty()) return s
        val l = c.str("libelle")
        return if (l.isEmpty()) "Cours" else l
    }

    private fun hwTitle(d: Row): String {
        for (key in listOf("titre", "intitule", "devoir", "contenu")) {
            val s = d.str(key); if (s.isNotEmpty()) return s
        }
        val af = d["aFaire"] as? JsonObject ?: return ""
        return af.optStr("devoir") ?: af.optStr("intitule") ?: ""
    }

    private fun hwSubject(d: Row): String {
        (d["matiere"] as? JsonObject)?.let { m ->
            m.optStr("libelle")?.let { return it }
            m.optStr("nom")?.let { return it }
        }
        return d.str("matiereEnseignement")
    }

    // MARK: - Helpers

    private fun isSameDay(a: Date, b: Date): Boolean {
        val ca = Calendar.getInstance().apply { time = a }
        val cb = Calendar.getInstance().apply { time = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
               ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    private fun isoDay(d: Date): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(d)

    private fun savePayload(context: Context, key: String, payload: JsonObject) {
        WidgetSnapshot.savePayload(context, key, payload)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
