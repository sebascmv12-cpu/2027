package app.hibrido

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val dao = Db.create(app).dao()
    val plan = JSONObject(app.assets.open("plan.json").bufferedReader().use { it.readText() })
    val runs = dao.runs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val sets = dao.sets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val food = dao.food().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun io(block: suspend LogDao.() -> Unit) { viewModelScope.launch { dao.block() } }
    fun export(): String = JSONObject()
        .put("runs", JSONArray(runs.value.map { JSONObject().put("date", it.date).put("km", it.km).put("seconds", it.seconds).put("type", it.type).put("rpe", it.rpe).put("notes", it.notes) }))
        .put("sets", JSONArray(sets.value.map { JSONObject().put("date", it.date).put("exercise", it.exercise).put("reps", it.reps).put("rir", it.rir).put("technique", it.technique).put("kg", it.kg).put("rest", it.rest) }))
        .put("nutrition", JSONArray(food.value.map { JSONObject().put("date", it.date).put("kcal", it.kcal).put("protein", it.protein).put("carbs", it.carbs).put("fat", it.fat).put("water", it.water) }))
        .toString(2)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App(viewModel()) } }
    }
}

@Composable fun App(vm: MainViewModel) {
    var tab by remember { mutableStateOf(0) }
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Hoy", "Entreno", "Nutrición", "Historial").forEachIndexed { i, name ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text("●") }, label = { Text(name) })
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) { 0 -> Today(vm); 1 -> Training(vm); 2 -> Nutrition(vm); else -> History(vm) }
        }
    }
}

@Composable fun Title(t: String) = Text(t, style = MaterialTheme.typography.titleLarge)

@Composable fun Fields(labels: List<String>, button: String, onSave: (List<String>) -> Boolean) {
    val values = remember(button) { mutableStateListOf(*Array(labels.size) { "" }) }
    var error by remember(button) { mutableStateOf(false) }
    labels.forEachIndexed { i, l -> OutlinedTextField(values[i], { values[i] = it }, label = { Text(l) }, modifier = Modifier.fillMaxWidth()) }
    if (error) Text("Revisa los campos numéricos", color = MaterialTheme.colorScheme.error)
    Button({
        error = !onSave(values.map { it.trim() })
        if (!error) values.indices.forEach { values[it] = "" }
    }) { Text(button) }
}

@Composable fun Today(vm: MainViewModel) {
    val today = LocalDate.now()
    val day = vm.plan.getJSONArray("days").getJSONObject(today.dayOfWeek.value - 1)
    Text(today.toString())
    Title(day.getString("title"))
    val items = day.getJSONArray("items")
    repeat(items.length()) { Text("• " + items.getString(it)) }
    HorizontalDivider()
    Text(vm.plan.getString("zones"))
}

@Composable fun Training(vm: MainViewModel) {
    val date = LocalDate.now().toString()
    Title("Serie de calistenia")
    Fields(listOf("Ejercicio / variante", "Repeticiones", "Repeticiones en reserva", "Técnica (1-5)", "Lastre kg (opcional)", "Descanso s"), "Guardar serie") { v ->
        val reps = v[1].toIntOrNull()
        if (v[0].isEmpty() || reps == null || reps < 0) false
        else { vm.io { add(SetLog(date = date, exercise = v[0], reps = reps, rir = v[2], technique = v[3], kg = v[4], rest = v[5])) }; true }
    }
    HorizontalDivider()
    Title("Carrera")
    Fields(listOf("Distancia km", "Tiempo mm:ss", "Tipo", "Esfuerzo (1-10)", "Observaciones"), "Guardar carrera") { v ->
        val km = v[0].replace(',', '.').toDoubleOrNull()
        val t = v[1].split(":")
        val m = t.getOrNull(0)?.toIntOrNull()
        val s = t.getOrNull(1)?.toIntOrNull()
        if (km == null || km <= 0 || t.size != 2 || m == null || m < 0 || s == null || s !in 0..59) false
        else { vm.io { add(Run(date = date, km = km, seconds = m * 60 + s, type = v[2], rpe = v[3], notes = v[4])) }; true }
    }
}

@Composable fun Nutrition(vm: MainViewModel) {
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    val food by vm.food.collectAsState()
    Title("Nutrición diaria (estimada)")
    OutlinedTextField(date, { date = it }, label = { Text("Fecha AAAA-MM-DD") })
    Text("Guardar una fecha ya registrada la sustituye.")
    Fields(listOf("kcal", "Proteínas g", "Hidratos g", "Grasas g", "Agua L"), "Guardar día") { v ->
        val n = v.take(4).map { it.toIntOrNull() }
        if (n.any { it == null || it < 0 } || runCatching { LocalDate.parse(date) }.isFailure) false
        else { vm.io { save(Food(date, n[0]!!, n[1]!!, n[2]!!, n[3]!!, v[4])) }; true }
    }
    food.forEach { Text("${it.date}: ${it.kcal} kcal · P ${it.protein} · H ${it.carbs} · G ${it.fat} · ${it.water} L") }
}

@Composable fun History(vm: MainViewModel) {
    val runs by vm.runs.collectAsState()
    val sets by vm.sets.collectAsState()
    val context = LocalContext.current
    Button({
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.export())
        context.startActivity(Intent.createChooser(send, "Exportar datos"))
    }) { Text("Exportar datos (JSON)") }
    Title("Carreras")
    if (runs.isEmpty()) Text("Sin datos todavía")
    runs.forEach { r ->
        val pace = (r.seconds / r.km).toInt()
        Text("${r.date}: ${r.km} km · ${pace / 60}:${(pace % 60).toString().padStart(2, '0')}/km · ${r.type}")
        TextButton({ vm.io { delete(r) } }) { Text("Borrar") }
    }
    Title("Series")
    if (sets.isEmpty()) Text("Sin datos todavía")
    sets.forEach { s ->
        Text("${s.date}: ${s.exercise} × ${s.reps} (reserva ${s.rir})")
        TextButton({ vm.io { delete(s) } }) { Text("Borrar") }
    }
}
