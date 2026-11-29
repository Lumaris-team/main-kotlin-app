package com.lumaris.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideGlance
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.lumaris.app.MainActivity
import com.lumaris.app.R
import com.lumaris.app.core.Row
import com.lumaris.app.core.asArray
import com.lumaris.app.core.objects
import com.lumaris.app.core.str
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// MARK: - Shared style (mirrors the Swift widget palette)

private val WidgetBg = Color(0xFF080912)
private val Accent = Color(0xFF6FD4F2)
private val Violet = Color(0xFF7C4DFF)
private val Orange = Color(0xFFFFA726)
private val Pink = Color(0xFFEC407A)
private val Green = Color(0xFF66BB6A)
private val Secondary = Color(0xFF9AA0B4)
private val Tertiary = Color(0xFF5C6178)

@Composable
private fun WidgetCard(iconLabel: String, title: String, accent: Color = Accent, content: @Composable () -> Unit) {
    Column(GlanceModifier.fillMaxWidth().fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth()) {
            Text(
                iconLabel,
                style = TextStyle(color = ColorProvider(accent), fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text(
                title.uppercase(),
                style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp, fontWeight = FontWeight.Medium),
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                WidgetSnapshot.freshnessText(LocalContext.current),
                style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        content()
        Spacer(GlanceModifier.defaultWeight())
    }
}

@Composable
private fun BigStat(value: String, label: String, color: Color = Accent) {
    Column {
        Text(value, style = TextStyle(color = ColorProvider(color), fontSize = 24.sp, fontWeight = FontWeight.Bold))
        Text(label, style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp), maxLines = 2)
    }
}

@Composable
private fun ItemRow(item: WidgetSnapshot.Item) {
    Column {
        Text(item.title, style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        if (item.sub.isNotEmpty()) {
            Text(item.sub, style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp), maxLines = 1)
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(text, style = TextStyle(color = ColorProvider(Tertiary), fontSize = 11.sp))
}

private fun cardBg(): GlanceModifier =
    GlanceModifier.background(ColorProvider(WidgetBg)).cornerRadius(20.dp)

// MARK: - Payload helpers (Shortcut JSON stored by WidgetSync)

private fun payloadRows(context: Context, key: String, field: String): List<Row> =
    WidgetSnapshot.loadPayload(context, key)?.get(field).asArray().objects()

private fun todayCourses(context: Context): List<Row> = payloadRows(context, "todayCourses", "courses")
private fun cancelledCourses(context: Context): List<Row> = payloadRows(context, "cancelledCourses", "courses")
private fun newGrades(context: Context): List<Row> = payloadRows(context, "newGrades", "grades")
private fun openTasks(context: Context): List<Row> = payloadRows(context, "tasksOpen", "tasks")

private fun payloadAverages(context: Context): Map<String, Double> {
    val obj = WidgetSnapshot.loadPayload(context, "averages") ?: return emptyMap()
    val out = mutableMapOf<String, Double>()
    for ((k, v) in obj) {
        val d = v.toString().toDoubleOrNull() ?: continue
        if (d > 0) out[k] = d
    }
    return out
}

private fun minutesOf(s: String): Int? {
    val parts = s.take(5).split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return h * 60 + m
}

private fun nowMinutes(): Int {
    val c = java.util.Calendar.getInstance()
    return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
}

private data class NextCourse(val row: Row, val ongoing: Boolean, val delta: Int)

private fun nextCourse(courses: List<Row>, now: Int): NextCourse? {
    var best: NextCourse? = null
    for (c in courses) {
        val s = minutesOf(c.str("start")) ?: continue
        val e = minutesOf(c.str("end")) ?: continue
        if (now in s until e) return NextCourse(c, true, e - now)
        if (s > now) {
            val d = s - now
            if (best == null || d < best!!.delta) best = NextCourse(c, false, d)
        }
    }
    return best
}

@Composable
private fun CourseRow(c: Row, now: Int) {
    val s = minutesOf(c.str("start")) ?: 0
    val e = minutesOf(c.str("end")) ?: 0
    val ongoing = now in s until e
    Row(
        GlanceModifier.fillMaxWidth()
            .background(ColorProvider(if (ongoing) Color.Green.copy(alpha = 0.18f) else Color.Transparent))
            .cornerRadius(8.dp)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            c.str("start"),
            style = TextStyle(color = ColorProvider(if (ongoing) Green else Secondary), fontSize = 11.sp, fontWeight = FontWeight.Medium),
            modifier = GlanceModifier.width(40.dp),
        )
        Text(c.str("subject"), style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        val room = c.str("room")
        if (room.isNotEmpty()) Text(room, style = TextStyle(color = ColorProvider(Tertiary), fontSize = 10.sp), maxLines = 1)
    }
}

// MARK: - 1. Aujourd'hui

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(
                cardBg().padding(14.dp).fillMaxSize(),
            ) {
                WidgetCard("AUJOURD'HUI", "lumaris") {
                    Row(GlanceModifier.fillMaxWidth()) {
                        BigStat("${snap.tasksDueToday}", "tâche(s) aujourd'hui")
                        Spacer(GlanceModifier.width(16.dp))
                        BigStat("${snap.cardsDue}", "carte(s) à réviser", Violet)
                        snap.average?.let { avg ->
                            Spacer(GlanceModifier.width(16.dp))
                            BigStat("%.1f".format(avg), snap.averageLabel.ifEmpty { "Moyenne" }, Green)
                        }
                    }
                    if (snap.nextTestTitle.isNotEmpty()) {
                        Spacer(GlanceModifier.height(8.dp))
                        Text(
                            "Test ${if ((snap.nextTestDays) > 0) "J+${snap.nextTestDays}" else "aujourd'hui"} : ${snap.nextTestTitle}",
                            style = TextStyle(color = ColorProvider(Orange), fontSize = 11.sp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// MARK: - 2. Tâches restantes

class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize().clickable(actionStartActivity<MainActivity>())) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("TÂCHES", style = TextStyle(color = ColorProvider(Accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                BigStat("${snap.tasksRemaining}", "restante(s)")
                Spacer(GlanceModifier.height(6.dp))
                if (snap.taskItems.isNotEmpty()) {
                    snap.taskItems.take(3).forEach { ItemRow(it); Spacer(GlanceModifier.height(4.dp)) }
                } else {
                    EmptyHint("Aucune tâche en cours — bravo.")
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 3. Notes & moyenne

class GradesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                WidgetCard("NOTES", "ÉcoleDirecte", Green) {
                    Row(GlanceModifier.fillMaxWidth()) {
                        snap.average?.let { avg ->
                            BigStat("%.2f".format(avg), snap.averageLabel.ifEmpty { "Moyenne" }, Green)
                            Spacer(GlanceModifier.width(16.dp))
                        } ?: run {
                            BigStat("—", "Moyenne")
                            Spacer(GlanceModifier.width(16.dp))
                        }
                        Column {
                            if (snap.lastGradeValue.isNotEmpty()) {
                                Text(snap.lastGradeValue, style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold))
                                Text("${snap.lastGradeSubject} — ${snap.lastGradeTitle}", style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp), maxLines = 2)
                                Text(snap.lastGradeDate, style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                            } else {
                                EmptyHint("Aucune note synchronisée")
                            }
                        }
                    }
                }
            }
        }
    }
}

// MARK: - 4. Flashcards dues

class FlashcardsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                WidgetCard("FLASHCARDS", "SM-2", Violet) {
                    BigStat("${snap.cardsDue}", "à réviser", Violet)
                    Spacer(GlanceModifier.height(4.dp))
                    Text("${snap.cardsTotal} cartes au total", style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp))
                }
            }
        }
    }
}

// MARK: - 5. Devoirs ÉcoleDirecte

class HomeworkWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize().clickable(actionStartActivity<MainActivity>())) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("DEVOIRS", style = TextStyle(color = ColorProvider(Orange), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                BigStat("${snap.homeworkOpen}", "à rendre", Orange)
                Spacer(GlanceModifier.height(6.dp))
                if (snap.homeworkItems.isNotEmpty()) {
                    snap.homeworkItems.forEach { ItemRow(it); Spacer(GlanceModifier.height(4.dp)) }
                } else {
                    EmptyHint("Aucun devoir en attente.")
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 6. Prochain test

class NextTestWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                WidgetCard("PROCHAIN TEST", "chapitres", Pink) {
                    if (snap.nextTestTitle.isNotEmpty()) {
                        Text(snap.nextTestTitle, style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 3)
                        Text(snap.nextTestSubject, style = TextStyle(color = ColorProvider(Secondary), fontSize = 11.sp), maxLines = 1)
                        Spacer(GlanceModifier.defaultWeight())
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(snap.nextTestDate, style = TextStyle(color = ColorProvider(Tertiary), fontSize = 10.sp))
                            Spacer(GlanceModifier.defaultWeight())
                            if (snap.nextTestDays >= 0) {
                                Text("J+${snap.nextTestDays}", style = TextStyle(color = ColorProvider(Pink), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                            }
                        }
                    } else {
                        EmptyHint("Aucun test planifié")
                    }
                }
            }
        }
    }
}

// MARK: - 7. Emploi du temps aujourd'hui

class ScheduleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val courses = todayCourses(context)
        val now = nowMinutes()
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize().clickable(actionStartActivity<MainActivity>())) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("EMPLOI DU TEMPS", style = TextStyle(color = ColorProvider(Accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                nextCourse(courses, now)?.let { n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (n.ongoing) "EN COURS" else "PROCHAIN",
                            style = TextStyle(color = ColorProvider(if (n.ongoing) Green else Accent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Text("${n.row.str("subject")} ${n.row.str("start")}–${n.row.str("end")}", style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                    }
                    Spacer(GlanceModifier.height(4.dp))
                }
                courses.take(5).forEach { CourseRow(it, now); Spacer(GlanceModifier.height(2.dp)) }
                if (courses.isEmpty()) EmptyHint("Aucun cours aujourd'hui")
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 8. Prochain cours

class NextCourseWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val courses = todayCourses(context)
        val now = nowMinutes()
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("PROCHAIN COURS", style = TextStyle(color = ColorProvider(Accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                val next = nextCourse(courses, now)
                if (next != null) {
                    Text(
                        if (next.ongoing) "En cours" else "Dans ${next.delta} min",
                        style = TextStyle(color = ColorProvider(if (next.ongoing) Green else Accent), fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(next.row.str("subject"), style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 2)
                    Text("${next.row.str("start")}–${next.row.str("end")}", style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp))
                } else {
                    EmptyHint(if (courses.isEmpty()) "Aucun cours" else "Journée terminée")
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 9. Cours annulés

class CancelledWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val courses = cancelledCourses(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("COURS ANNULÉS", style = TextStyle(color = ColorProvider(Color(0xFFEF5350)), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                BigStat("${courses.size}", "cours annulé(s)", Color(0xFFEF5350))
                Spacer(GlanceModifier.height(6.dp))
                courses.take(3).forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.str("week")}·${c.str("day").replaceFirstChar { it.uppercase() }}", style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp, fontWeight = FontWeight.Medium), modifier = GlanceModifier.width(64.dp))
                        Text(c.str("subject"), style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text("${c.str("start")}–${c.str("end")}", style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                    }
                    Spacer(GlanceModifier.height(3.dp))
                }
                if (courses.isEmpty()) EmptyHint("Aucun cours annulé")
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 10. Nouvelles notes

class NewGradesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val grades = newGrades(context)
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("NOUVELLES NOTES", style = TextStyle(color = ColorProvider(Color(0xFFFFD54F)), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                BigStat("${grades.size}", "nouvelle(s) note(s)", Color(0xFFFFD54F))
                Spacer(GlanceModifier.height(6.dp))
                grades.take(3).forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.str("subject"), style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        Text(g.str("value20"), style = TextStyle(color = ColorProvider(Color(0xFFFFD54F)), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(GlanceModifier.height(3.dp))
                }
                if (grades.isEmpty()) EmptyHint("Aucune nouvelle note")
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 11. Moyennes par période

class AveragesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val avgs = payloadAverages(context)
        val order = listOf("trimestre1" to "T1", "trimestre2" to "T2", "trimestre3" to "T3", "examen_blanc" to "EB", "annee" to "Année")
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("MOYENNES", style = TextStyle(color = ColorProvider(Green), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                val shown = order.filter { (avgs[it.first] ?: 0.0) > 0 }
                if (shown.isEmpty()) {
                    EmptyHint("Aucune moyenne")
                } else {
                    shown.forEach { (k, label) ->
                        val v = avgs[k] ?: 0.0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = TextStyle(color = ColorProvider(Secondary), fontSize = 11.sp, fontWeight = FontWeight.SemiBold), modifier = GlanceModifier.width(44.dp))
                            Text(String.format(Locale.FRANCE, "%.2f", v), style = TextStyle(color = ColorProvider(Green), fontSize = 11.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.defaultWeight())
                            Text("/20", style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                        }
                        Spacer(GlanceModifier.height(2.dp))
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 12. Tâches en retard

class OverdueWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }.format(Date())
        val overdue = openTasks(context).filter { it.str("date").take(10) < today }
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize().clickable(actionStartActivity<MainActivity>())) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("EN RETARD", style = TextStyle(color = ColorProvider(Orange), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(6.dp))
                BigStat("${overdue.size}", "tâche(s) en retard", Orange)
                Spacer(GlanceModifier.height(6.dp))
                overdue.take(3).forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.str("date").take(10), style = TextStyle(color = ColorProvider(Secondary), fontSize = 10.sp), modifier = GlanceModifier.width(64.dp))
                        Text(t.str("title"), style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.height(3.dp))
                }
                if (overdue.isEmpty()) EmptyHint("Rien en retard — bravo.")
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

// MARK: - 13. Tableau de bord

class DashboardWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetSnapshot.load(context)
        val courses = todayCourses(context)
        val grades = newGrades(context)
        val now = nowMinutes()
        provideContent {
            Column(cardBg().padding(14.dp).fillMaxSize().clickable(actionStartActivity<MainActivity>())) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text("TABLEAU DE BORD", style = TextStyle(color = ColorProvider(Accent), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(WidgetSnapshot.freshnessText(context), style = TextStyle(color = ColorProvider(Tertiary), fontSize = 9.sp))
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    BigStat("${snap?.tasksDueToday ?: 0}", "tâches")
                    Spacer(GlanceModifier.width(12.dp))
                    BigStat("${courses.size}", "cours", Orange)
                    Spacer(GlanceModifier.width(12.dp))
                    BigStat("${grades.size}", "notes", Color(0xFFFFD54F))
                    Spacer(GlanceModifier.width(12.dp))
                    BigStat("${snap?.cardsDue ?: 0}", "cartes", Violet)
                }
                nextCourse(courses, now)?.let { n ->
                    Spacer(GlanceModifier.height(8.dp))
                    Text(
                        "${if (n.ongoing) "En cours" else "Prochain"} : ${n.row.str("subject")} ${n.row.str("start")}–${n.row.str("end")}",
                        style = TextStyle(color = ColorProvider(Orange), fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
                if (!snap?.nextTestTitle.isNullOrEmpty()) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text("Test J+${snap?.nextTestDays ?: 0} : ${snap?.nextTestTitle}", style = TextStyle(color = ColorProvider(Pink), fontSize = 11.sp), maxLines = 1)
                }
                snap?.taskItems?.take(3)?.forEach { ItemRow(it); Spacer(GlanceModifier.height(4.dp)) }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}
