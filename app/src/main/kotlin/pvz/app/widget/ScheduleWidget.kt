package pvz.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import pvz.app.App
import pvz.app.ui.MainActivity
import pvz.schedule.upcomingFor

/** Горизонт виджета в днях (допустимо от 3 до 31). */
private const val HORIZON_DAYS = 14

private const val KIND_WORK = 0
private const val KIND_OFF = 1
private const val KIND_NOTE = 2

private val DATE_FMT = DateTimeFormatter.ofPattern("dd.MM EEE", Locale.forLanguageTag("ru"))
private val TEXT_COLOR = ColorProvider(day = Color(0xFF172033), night = Color(0xFFF3F4F6))

data class WidgetRow(val date: String, val status: String, val kind: Int)

class ScheduleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(DpSize(180.dp, 110.dp), DpSize(250.dp, 180.dp), DpSize(320.dp, 260.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as App).repo
        val me = repo.selectedEmployee.first()
        val schedule = repo.buildSchedule(repo.overrides.first(), repo.catalog.first())
        val notes = if (me == null) emptyMap() else repo.notesOnce(me).associate { it.date to it.text }
        val rows = if (me == null) emptyList() else
            upcomingFor(schedule, me, LocalDate.now(), HORIZON_DAYS).map { day ->
                val note = notes[day.date.toString()]
                val base = if (day.isWorkDay) {
                    "Смена · " + day.shifts.joinToString { it.objectId.title }
                } else {
                    "Выходной"
                }
                val status = base +
                    (if (day.isPublicDayOff) " · общий выходной" else "") +
                    (note?.let { " · 📝 $it" } ?: "")
                val kind = when {
                    note != null -> KIND_NOTE
                    day.isWorkDay -> KIND_WORK
                    else -> KIND_OFF
                }
                WidgetRow(day.date.format(DATE_FMT), status, kind)
            }
        val title = me?.title ?: "Выберите себя в приложении"
        provideContent {
            GlanceTheme { WidgetBody(title, rows) }
        }
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
}

@Composable
private fun WidgetBody(title: String, rows: List<WidgetRow>) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(day = Color.White, night = Color(0xFF111827)))
            .padding(10.dp)
            .clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java)))
    ) {
        Text(
            text = title,
            style = TextStyle(color = TEXT_COLOR, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(GlanceModifier.height(4.dp))
        LazyColumn {
            items(rows) { row -> RowItem(row) }
        }
    }
}

@Composable
private fun RowItem(row: WidgetRow) {
    val (day, night) = when (row.kind) {
        KIND_WORK -> Color(0xFFE8F7F1) to Color(0xFF14392F)
        KIND_NOTE -> Color(0xFFFFF7CC) to Color(0xFF4A3F12)
        else -> Color(0xFFF3F4F6) to Color(0xFF1F2937)
    }
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(ColorProvider(day = day, night = night))
            .padding(6.dp)
    ) {
        Text(
            text = row.date,
            style = TextStyle(color = TEXT_COLOR, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        )
        Text(
            text = row.status,
            style = TextStyle(color = TEXT_COLOR, fontSize = 11.sp)
        )
    }
}
