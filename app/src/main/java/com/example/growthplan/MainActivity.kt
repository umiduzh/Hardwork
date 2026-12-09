package com.example.growthplan

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle
import java.util.Locale

// ---------- Colors ----------
val BG = Color(0xFF0F1020)
val Card = Color(0xFF1A1B33)
val Track = Color(0xFF2A2B4A)
val Purple = Color(0xFF7C5CFF)
val Teal = Color(0xFF3DDCC8)
val Green = Color(0xFF2ED47A)
val Red = Color(0xFFFF5C7A)
val Muted = Color(0xFF9A9CC0)

// ---------- Model ----------
enum class Period(val label: String, val vs: String) {
    DAILY("Daily", "vs yesterday"),
    WEEKLY("Weekly", "vs last week"),
    MONTHLY("Monthly", "vs last month");

    fun keyOf(d: LocalDate): Int = when (this) {
        DAILY -> d.toEpochDay().toInt()
        WEEKLY -> ((d.toEpochDay() + 3) / 7).toInt() // weeks start on Monday
        MONTHLY -> d.year * 12 + d.monthValue - 1
    }

    fun currentKey() = keyOf(LocalDate.now())

    fun labelOf(key: Int): String = when (this) {
        DAILY -> LocalDate.ofEpochDay(key.toLong()).dayOfWeek.getDisplayName(DateStyle.SHORT, Locale.ENGLISH)
        WEEKLY -> LocalDate.ofEpochDay(key * 7L - 3).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
        MONTHLY -> Month.of(key % 12 + 1).getDisplayName(DateStyle.SHORT, Locale.ENGLISH)
    }
}

data class Task(
    val id: Long,
    val title: String,
    val period: Period,
    val createdKey: Int,
    val done: Set<Int>
)

fun percentFor(tasks: List<Task>, period: Period, key: Int): Int {
    val ts = tasks.filter { it.period == period && it.createdKey <= key }
    if (ts.isEmpty()) return 0
    return ts.count { key in it.done } * 100 / ts.size
}

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("plans", Context.MODE_PRIVATE)

    fun load(): List<Task> =
        (p.getString("tasks", "") ?: "").lines().filter { it.isNotBlank() }.mapNotNull { l ->
            val s = l.split("|")
            if (s.size < 5) null else try {
                Task(
                    s[0].toLong(), s[3], Period.valueOf(s[1]), s[2].toInt(),
                    s[4].split(",").filter { it.isNotEmpty() }.map { it.toInt() }.toSet()
                )
            } catch (e: Exception) { null }
        }

    fun save(tasks: List<Task>) {
        p.edit().putString("tasks", tasks.joinToString("\n") {
            "${it.id}|${it.period.name}|${it.createdKey}|${it.title.replace("|", " ").replace("\n", " ")}|${it.done.joinToString(",")}"
        }).apply()
    }
}

// ---------- Activity ----------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = BG, surface = Card)) {
                App(store)
            }
        }
    }
}

// ---------- UI ----------
@Composable
fun App(store: Store) {
    var tasks by remember { mutableStateOf(store.load()) }
    var period by remember { mutableStateOf(Period.DAILY) }
    var adding by remember { mutableStateOf(false) }

    fun update(n: List<Task>) { tasks = n; store.save(n) }

    val curKey = period.currentKey()
    val pct = percentFor(tasks, period, curKey)
    val diff = pct - percentFor(tasks, period, curKey - 1)
    val list = tasks.filter { it.period == period }

    Scaffold(
        containerColor = BG,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { adding = true },
                containerColor = Purple, contentColor = Color.White, shape = CircleShape
            ) { Icon(Icons.Default.Add, contentDescription = "Add plan") }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 24.dp, bottom = 100.dp)
        ) {
            item {
                Column {
                    Text(
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)),
                        color = Muted, fontSize = 14.sp
                    )
                    Text("Growth Planner", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            item { Tabs(period) { period = it } }
            item { HeroCard(period, pct, diff) }
            item { ChartCard(tasks, period, curKey) }
            item {
                Text("Your ${period.label.lowercase()} plan", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            if (list.isEmpty()) {
                item { Text("Nothing here yet. Tap + to add your first plan.", color = Muted, fontSize = 14.sp) }
            }
            items(list, key = { it.id }) { t ->
                TaskRow(
                    t, curKey,
                    onToggle = {
                        update(tasks.map {
                            if (it.id == t.id) it.copy(done = if (curKey in it.done) it.done - curKey else it.done + curKey) else it
                        })
                    },
                    onDelete = { update(tasks.filter { it.id != t.id }) }
                )
            }
        }
    }

    if (adding) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = Card,
            title = { Text("New ${period.label.lowercase()} plan", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("e.g. Read 20 pages") }, singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) {
                        update(tasks + Task(System.currentTimeMillis(), text.trim(), period, curKey, emptySet()))
                    }
                    adding = false
                }) { Text("Add", color = Teal) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel", color = Muted) } }
        )
    }
}

@Composable
fun Tabs(selected: Period, onSelect: (Period) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Period.values().forEach { p ->
            val on = p == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) Purple else Color.Transparent)
                    .clickable { onSelect(p) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(p.label, color = if (on) Color.White else Muted, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun HeroCard(period: Period, pct: Int, diff: Int) {
    val color = when { diff > 0 -> Green; diff < 0 -> Red; else -> Muted }
    val text = when { diff > 0 -> "▲ +$diff%"; diff < 0 -> "▼ $diff%"; else -> "● 0%" }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ring(pct)
        Spacer(Modifier.width(20.dp))
        Column {
            Text("Completed", color = Muted, fontSize = 14.sp)
            Text("$pct%", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(period.vs, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun Ring(pct: Int) {
    val anim by animateFloatAsState(pct / 100f, tween(800), label = "ring")
    Canvas(Modifier.size(120.dp)) {
        val sw = 14.dp.toPx()
        val tl = Offset(sw / 2, sw / 2)
        val sz = Size(size.width - sw, size.height - sw)
        drawArc(Track, 0f, 360f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        drawArc(
            Brush.linearGradient(listOf(Purple, Teal)), -90f, 360f * anim, false, tl, sz,
            style = Stroke(sw, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun ChartCard(tasks: List<Task>, period: Period, curKey: Int) {
    val keys = (curKey - 6..curKey).toList()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Card).padding(20.dp)) {
        Text("Last 7 ${when (period) { Period.DAILY -> "days"; Period.WEEKLY -> "weeks"; Period.MONTHLY -> "months" }}",
            color = Color.White, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            keys.forEach { k ->
                val v = percentFor(tasks, period, k)
                val h by animateFloatAsState(maxOf(v, 4) / 100f, tween(700), label = "bar")
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$v", color = Muted, fontSize = 10.sp)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.fillMaxWidth().height((80 * h).dp).clip(RoundedCornerShape(8.dp))
                            .background(if (k == curKey) Brush.verticalGradient(listOf(Teal, Purple)) else Brush.verticalGradient(listOf(Track, Track)))
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(period.labelOf(k), color = if (k == curKey) Color.White else Muted, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun TaskRow(t: Task, curKey: Int, onToggle: () -> Unit, onDelete: () -> Unit) {
    val done = curKey in t.done
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card)
            .clickable { onToggle() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (done) Green else Track),
            contentAlignment = Alignment.Center
        ) { if (done) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(
            t.title, Modifier.weight(1f),
            color = if (done) Muted else Color.White,
            textDecoration = if (done) TextDecoration.LineThrough else null,
            fontSize = 16.sp
        )
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete", tint = Muted) }
    }
}
