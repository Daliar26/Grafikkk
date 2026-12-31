package pvz.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import pvz.app.App
import pvz.app.data.ScheduleRepository
import pvz.schedule.Employee
import pvz.schedule.ObjectId
import pvz.schedule.PUBLIC_DAYS_OFF
import pvz.schedule.Schedule
import pvz.schedule.Shift

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as App).repo
        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            ) {
                Surface(modifier = Modifier.fillMaxSize()) { AppScreen(repo) }
            }
        }
    }
}

private val MONTHS: List<YearMonth> = listOf(
    YearMonth.of(2026, 11),
    YearMonth.of(2026, 12),
    YearMonth.of(2027, 1)
)

private val DATE_FMT = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("ru"))
private val MONTH_FMT = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru"))
private val WEEK_HEAD = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

private const val ALL = "all"

private sealed interface Dlg {
    data class Note(val date: LocalDate) : Dlg
    data class Override(val date: LocalDate, val obj: ObjectId) : Dlg
    data class AddShift(val date: LocalDate) : Dlg
    data class Day(val date: LocalDate) : Dlg
    data object Pin : Dlg
    data object AddObject : Dlg
    data class Pick(val start: Boolean) : Dlg
}

private fun currentMonthIndex(): Int =
    MONTHS.indexOf(YearMonth.now()).let { if (it < 0) 1 else it }

/** Короткое имя для сетки месяца: «Денис Ш» -> «Д.Ш». */
private fun short(e: Employee): String {
    val p = e.title.split(" ")
    return if (p.size >= 2) "${p[0].first()}.${p[1]}" else e.title
}

private const val MODE_LIST = 0
private const val MODE_MONTH = 1
private const val MODE_PERIOD = 2
private const val PERIOD_DAYS = 14
private val PERIOD_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))

@Composable
private fun AppScreen(repo: ScheduleRepository) {
    val scope = rememberCoroutineScope()
    val overrides by repo.overrides.collectAsState(initial = emptyList())
    val catalog by repo.catalog.collectAsState(initial = ObjectId.BASE)
    val myNotes by repo.myNotes.collectAsState(initial = emptyList())
    val me by repo.selectedEmployee.collectAsState(initial = null)
    val objKey by repo.selectedObject.collectAsState(initial = null)
    val isAdmin by repo.isAdmin.collectAsState()

    val schedule: Schedule = remember(overrides, catalog) { repo.buildSchedule(overrides, catalog) }
    var monthIdx by rememberSaveable { mutableStateOf(currentMonthIndex()) }
    var viewMode by rememberSaveable { mutableStateOf(MODE_LIST) }
    var fromEpoch by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var toEpoch by rememberSaveable {
        mutableStateOf(LocalDate.now().plusDays(PERIOD_DAYS.toLong()).toEpochDay())
    }
    var personFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<Dlg?>(null) }
    var pinError by remember { mutableStateOf(false) }
    var todayTick by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val notesByDate = remember(myNotes) { myNotes.associate { it.date to it.text } }
    val month = MONTHS[monthIdx]
    val periodFrom = LocalDate.ofEpochDay(fromEpoch)
    val periodTo = LocalDate.ofEpochDay(toEpoch)
    val objFilter: ObjectId? = catalog.firstOrNull { it.id == objKey }
    val people: List<Employee> = when (objFilter) {
        ObjectId.BEBELYA -> listOf(Employee.DENIS_SH, Employee.LYUDMILA_I)
        ObjectId.AZINA -> listOf(Employee.DENIS_V, Employee.ALEXANDRA_SH)
        else -> Employee.entries.toList()
    }

    fun visibleShifts(date: LocalDate): List<Shift> =
        schedule.shiftsOn(date).filter { s ->
            (objFilter == null || s.objectId == objFilter) &&
                (personFilter == null || s.employee.name == personFilter)
        }

    val listDays: List<LocalDate> = if (viewMode == MODE_PERIOD) {
        generateSequence(periodFrom) { it.plusDays(1) }
            .takeWhile { !it.isAfter(periodTo) }
            .take(400)
            .filter { personFilter == null || visibleShifts(it).isNotEmpty() }
            .toList()
    } else {
        (1..month.lengthOfMonth())
            .map { month.atDay(it) }
            .filter { personFilter == null || visibleShifts(it).isNotEmpty() }
    }
    val statsFrom = if (viewMode == MODE_PERIOD) periodFrom else month.atDay(1)
    val statsTo = if (viewMode == MODE_PERIOD) periodTo else month.atEndOfMonth()

    LaunchedEffect(todayTick) {
        if (todayTick > 0) {
            val idx = listDays.indexOf(LocalDate.now())
            if (idx >= 0) listState.animateScrollToItem(idx)
        }
    }

    fun submitPin(pin: String) {
        if (pin.length != 4) {
            pinError = true
            return
        }
        scope.launch {
            val ok = repo.tryAdminLogin(pin)
            pinError = !ok
            if (ok) {
                dialog = null
            }
        }
    }

    fun applyPick(start: Boolean, picked: LocalDate) {
        if (start) {
            fromEpoch = picked.toEpochDay()
            if (periodTo.isBefore(picked)) toEpoch = picked.toEpochDay()
        } else {
            toEpoch = picked.toEpochDay()
            if (periodFrom.isAfter(picked)) fromEpoch = picked.toEpochDay()
        }
    }

    when (val d = dialog) {
        null -> Unit
        is Dlg.Note -> NoteDialog(
            date = d.date,
            initial = notesByDate[d.date.toString()].orEmpty(),
            onDismiss = { dialog = null },
            onSave = { text ->
                dialog = null
                scope.launch { repo.saveNote(d.date, text) }
            }
        )
        is Dlg.Override -> OverrideDialog(
            date = d.date,
            obj = d.obj,
            people = Employee.entries.toList(),
            onDismiss = { dialog = null },
            onPick = { e ->
                dialog = null
                scope.launch { repo.setOverride(d.date, d.obj, e) }
            },
            onReset = {
                dialog = null
                scope.launch { repo.resetOverride(d.date, d.obj) }
            }
        )
        is Dlg.AddShift -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Назначить смену · " + d.date.format(DATE_FMT)) },
            text = {
                Column {
                    catalog.forEach { o ->
                        TextButton(
                            onClick = { dialog = Dlg.Override(d.date, o) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(o.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Закрыть") } }
        )
        is Dlg.Day -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(d.date.format(DATE_FMT)) },
            text = {
                DayCard(
                    date = d.date,
                    shifts = visibleShifts(d.date),
                    isAdmin = isAdmin,
                    me = me,
                    note = notesByDate[d.date.toString()],
                    onEditShift = { o -> dialog = Dlg.Override(d.date, o) },
                    onEditNote = { dialog = Dlg.Note(d.date) },
                    onAddShift = { dialog = Dlg.AddShift(d.date) }
                )
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Закрыть") } }
        )
        is Dlg.Pick -> DatePickDialog(
            initial = if (d.start) periodFrom else periodTo,
            onDismiss = { dialog = null },
            onPick = { picked ->
                dialog = null
                applyPick(d.start, picked)
            }
        )
        Dlg.Pin -> PinDialog(
            error = pinError,
            onDismiss = {
                dialog = null
                pinError = false
            },
            onSubmit = { pin -> submitPin(pin) }
        )
        Dlg.AddObject -> AddObjectDialog(
            onDismiss = { dialog = null },
            onSave = { title ->
                dialog = null
                scope.launch { repo.addObject(title) }
            }
        )
    }

    if (objKey == null) {
        ObjectChooser(
            catalog = catalog,
            isAdmin = isAdmin,
            onPick = { key -> scope.launch { repo.setObject(key) } },
            onAdmin = {
                dialog = if (isAdmin) null else Dlg.Pin
                if (isAdmin) repo.exitAdmin()
            },
            onAddObject = { dialog = Dlg.AddObject }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { scope.launch { repo.setObject(null) } }) { Text("← Объекты") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                dialog = if (isAdmin) null else Dlg.Pin
                if (isAdmin) repo.exitAdmin()
            }) {
                Text(if (isAdmin) "Выйти из админа" else "🔒 Админ")
            }
        }

        if (viewMode == MODE_PERIOD) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { dialog = Dlg.Pick(true) }) {
                    Text("с " + periodFrom.format(PERIOD_FMT))
                }
                Text("—")
                TextButton(onClick = { dialog = Dlg.Pick(false) }) {
                    Text("по " + periodTo.format(PERIOD_FMT))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    todayTick++
                    fromEpoch = LocalDate.now().toEpochDay()
                    toEpoch = LocalDate.now().plusDays(PERIOD_DAYS.toLong()).toEpochDay()
                }) { Text("Сегодня") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { if (monthIdx > 0) monthIdx-- }) { Text("‹") }
                Text(
                    text = month.format(MONTH_FMT).replaceFirstChar { it.uppercase() },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { if (monthIdx < MONTHS.lastIndex) monthIdx++ }) { Text("›") }
                TextButton(onClick = {
                    monthIdx = currentMonthIndex()
                    todayTick++
                }) { Text("Сегодня") }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = viewMode == MODE_LIST,
                onClick = { viewMode = MODE_LIST },
                label = { Text("Список") }
            )
            FilterChip(
                selected = viewMode == MODE_MONTH,
                onClick = { viewMode = MODE_MONTH },
                label = { Text("Месяц") }
            )
            FilterChip(
                selected = viewMode == MODE_PERIOD,
                onClick = { viewMode = MODE_PERIOD },
                label = { Text("Период") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Я:")
            people.forEach { e ->
                FilterChip(
                    selected = me == e,
                    onClick = { scope.launch { repo.setEmployee(if (me == e) null else e) } },
                    label = { Text(e.title) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Показать:")
            FilterChip(
                selected = personFilter == null,
                onClick = { personFilter = null },
                label = { Text("Все") }
            )
            people.forEach { e ->
                FilterChip(
                    selected = personFilter == e.name,
                    onClick = { personFilter = e.name },
                    label = { Text(e.title) }
                )
            }
        }

        if (viewMode == MODE_MONTH) {
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                CalendarGrid(
                    month = month,
                    today = LocalDate.now(),
                    shiftsOf = { d -> visibleShifts(d) },
                    onDay = { d -> dialog = Dlg.Day(d) }
                )
                StatsBlock(people, schedule, statsFrom, statsTo, objFilter)
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
                items(listDays) { date ->
                    DayCard(
                        date = date,
                        shifts = visibleShifts(date),
                        isAdmin = isAdmin,
                        me = me,
                        note = notesByDate[date.toString()],
                        onEditShift = { o -> dialog = Dlg.Override(date, o) },
                        onEditNote = { dialog = Dlg.Note(date) },
                        onAddShift = { dialog = Dlg.AddShift(date) }
                    )
                }
                item { StatsBlock(people, schedule, statsFrom, statsTo, objFilter) }
            }
        }
    }
}

@Composable
private fun ObjectChooser(
    catalog: List<ObjectId>,
    isAdmin: Boolean,
    onPick: (String) -> Unit,
    onAdmin: () -> Unit,
    onAddObject: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Выберите объект", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        catalog.forEach { o ->
            Button(
                onClick = { onPick(o.id) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) { Text(o.title) }
        }
        Button(
            onClick = { onPick(ALL) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
        ) { Text("Все объекты") }
        Spacer(Modifier.height(16.dp))
        if (isAdmin) {
            OutlinedButton(onClick = onAddObject, modifier = Modifier.fillMaxWidth()) {
                Text("+ Добавить объект")
            }
            TextButton(onClick = onAdmin) { Text("Выйти из админа") }
        } else {
            TextButton(onClick = onAdmin) { Text("🔒 Админ") }
        }
    }
}

@Composable
private fun CalendarGrid(
    month: YearMonth,
    today: LocalDate,
    shiftsOf: (LocalDate) -> List<Shift>,
    onDay: (LocalDate) -> Unit
) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    val count = month.lengthOfMonth()
    val rows = (lead + count + 6) / 7
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            WEEK_HEAD.forEach { w ->
                Text(
                    text = w,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val idx = r * 7 + c - lead
                    if (idx in 0 until count) {
                        val date = month.atDay(idx + 1)
                        DayCell(
                            date = date,
                            shifts = shiftsOf(date),
                            isToday = date == today,
                            modifier = Modifier.weight(1f),
                            onClick = { onDay(date) }
                        )
                    } else {
                        Spacer(Modifier.weight(1f).height(78.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    shifts: List<Shift>,
    isToday: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val isOff = date in PUBLIC_DAYS_OFF
    val bg = when {
        isToday -> MaterialTheme.colorScheme.primaryContainer
        date.dayOfWeek.value >= 6 -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Column(
        modifier = modifier
            .height(78.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (isOff) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        shifts.forEach { s ->
            Text(
                text = short(s.employee) + (if (s.note != null) "*" else ""),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatsBlock(
    people: List<Employee>,
    schedule: Schedule,
    from: LocalDate,
    to: LocalDate,
    obj: ObjectId?
) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text("Смены за период", fontWeight = FontWeight.Bold)
        people.forEach { e ->
            Text("${e.title}: ${schedule.countShifts(e, from, to, obj)}")
        }
    }
}

@Composable
private fun DayCard(
    date: LocalDate,
    shifts: List<Shift>,
    isAdmin: Boolean,
    me: Employee?,
    note: String?,
    onEditShift: (ObjectId) -> Unit,
    onEditNote: () -> Unit,
    onAddShift: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = date.format(DATE_FMT).replaceFirstChar { it.uppercase() },
                fontWeight = FontWeight.Bold
            )
            if (date in PUBLIC_DAYS_OFF) {
                Text("Общий выходной", color = MaterialTheme.colorScheme.error)
            }
            shifts.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = s.objectId.title + " — " + s.employee.title +
                            (s.note?.let { " ($it)" } ?: ""),
                        modifier = Modifier.weight(1f)
                    )
                    if (isAdmin) {
                        TextButton(onClick = { onEditShift(s.objectId) }) { Text("Изменить") }
                    }
                }
            }
            if (isAdmin) {
                TextButton(onClick = onAddShift) { Text("+ Назначить смену") }
            }
            if (me != null) {
                if (note != null) {
                    Text(
                        text = "📝 $note",
                        modifier = Modifier.clickable { onEditNote() }.padding(top = 6.dp)
                    )
                } else {
                    TextButton(onClick = onEditNote) { Text("+ Заметка") }
                }
            }
        }
    }
}

@Composable
private fun NoteDialog(
    date: LocalDate,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Заметка · " + date.format(DATE_FMT)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 2,
                supportingText = { Text("Пустой текст удаляет заметку") }
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun OverrideDialog(
    date: LocalDate,
    obj: ObjectId,
    people: List<Employee>,
    onDismiss: () -> Unit,
    onPick: (Employee) -> Unit,
    onReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(obj.title + ", " + date.format(DATE_FMT)) },
        text = {
            Column {
                people.forEach { e ->
                    TextButton(onClick = { onPick(e) }, modifier = Modifier.fillMaxWidth()) {
                        Text(e.title)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onReset) { Text("Сбросить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun AddObjectDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый объект") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Название") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name) }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toEpochDay() * 86_400_000L)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) onPick(LocalDate.ofEpochDay(millis / 86_400_000L))
            }) { Text("Выбрать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun PinDialog(
    error: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Вход администратора") },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> if (v.length <= 4 && v.all { it.isDigit() }) { pin = v } },
                    label = { Text("PIN-код") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (error) {
                    Text("Неверный PIN-код", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(pin) }) { Text("Войти") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
