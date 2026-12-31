package pvz.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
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

private const val BEB = "beb"
private const val AZI = "azi"
private const val ALL = "all"

private sealed interface Dlg {
    data class Note(val date: LocalDate) : Dlg
    data class Override(val date: LocalDate, val obj: ObjectId) : Dlg
    data object Pin : Dlg
}

private fun currentMonthIndex(): Int =
    MONTHS.indexOf(YearMonth.now()).let { if (it < 0) 1 else it }

@Composable
private fun AppScreen(repo: ScheduleRepository) {
    val scope = rememberCoroutineScope()
    val overrides by repo.overrides.collectAsState(initial = emptyList())
    val myNotes by repo.myNotes.collectAsState(initial = emptyList())
    val me by repo.selectedEmployee.collectAsState(initial = null)
    val objKey by repo.selectedObject.collectAsState(initial = null)
    val isAdmin by repo.isAdmin.collectAsState()

    if (objKey == null) {
        ObjectChooser { key -> scope.launch { repo.setObject(key) } }
        return
    }

    val objFilter: ObjectId? = when (objKey) {
        BEB -> ObjectId.BEBELYA
        AZI -> ObjectId.AZINA
        else -> null
    }
    val people: List<Employee> = when (objFilter) {
        ObjectId.BEBELYA -> listOf(Employee.DENIS_SH, Employee.LYUDMILA_I)
        ObjectId.AZINA -> listOf(Employee.DENIS_V, Employee.ALEXANDRA_SH)
        else -> Employee.entries.toList()
    }

    val schedule = remember(overrides) { repo.buildSchedule(overrides) }
    var monthIdx by rememberSaveable { mutableStateOf(currentMonthIndex()) }
    var personFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<Dlg?>(null) }
    var pinError by remember { mutableStateOf(false) }
    val notesByDate = remember(myNotes) { myNotes.associate { it.date to it.text } }
    val month = MONTHS[monthIdx]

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

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (monthIdx > 0) monthIdx-- }) { Text("‹") }
            Text(
                text = month.format(MONTH_FMT).replaceFirstChar { it.uppercase() },
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = { if (monthIdx < MONTHS.lastIndex) monthIdx++ }) { Text("›") }
            TextButton(onClick = { monthIdx = currentMonthIndex() }) { Text("Сегодня") }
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

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(count = month.lengthOfMonth()) { index ->
                val date = month.atDay(index + 1)
                val shifts = schedule.shiftsOn(date).filter { s ->
                    (objFilter == null || s.objectId == objFilter) &&
                        (personFilter == null || s.employee.name == personFilter)
                }
                if (shifts.isEmpty() && personFilter != null) return@items
                DayCard(
                    date = date,
                    shifts = shifts,
                    isAdmin = isAdmin,
                    me = me,
                    note = notesByDate[date.toString()],
                    onEditShift = { obj -> dialog = Dlg.Override(date, obj) },
                    onEditNote = { dialog = Dlg.Note(date) }
                )
            }
            item {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text("Смены за месяц", fontWeight = FontWeight.Bold)
                    people.forEach { e ->
                        val count = schedule.countShifts(
                            e, month.atDay(1), month.atEndOfMonth(), objFilter
                        )
                        Text("${e.title}: $count")
                    }
                }
            }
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
        Dlg.Pin -> PinDialog(
            error = pinError,
            onDismiss = {
                dialog = null
                pinError = false
            },
            onSubmit = { pin ->
                scope.launch {
                    val ok = repo.tryAdminLogin(pin)
                    pinError = !ok
                    if (ok) {
                        dialog = null
                    }
                }
            }
        )
    }
}

@Composable
private fun ObjectChooser(onPick: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Выберите объект", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        listOf(
            BEB to "Бебеля 136",
            AZI to "Азина 55",
            ALL to "Все объекты"
        ).forEach { (key, title) ->
            Button(
                onClick = { onPick(key) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) { Text(title) }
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
    onEditNote: () -> Unit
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
