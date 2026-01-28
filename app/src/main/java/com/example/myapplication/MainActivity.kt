package com.example.myapplication

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.myapplication.ui.theme.MyApplicationTheme
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class TodoItem(
    val id: String = UUID.randomUUID().toString(),
    val task: String,
    val timestamp: LocalDateTime = LocalDateTime.now()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme { TodoApp() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodoApp() {
    val context = LocalContext.current
    val todoList = remember { mutableStateListOf<TodoItem>() }
    var textInput by remember { mutableStateOf("") }
    // android 13 notification er jonno
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (!isGranted) {
                Toast.makeText(context, "Notifications disabled. Reminders won't work.", Toast.LENGTH_SHORT).show()
            }
        }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val groupedTasks = todoList.groupBy { it.timestamp.toLocalDate() }
    val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a")

    Scaffold(
        topBar = { CenterAlignedTopAppBar(title = { Text("To-Do & Reminders") }) }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("e.g. Call Mom at 18:30") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            val input = textInput.trim()
                            todoList.add(TodoItem(task = input))
                            handleReminderLogic(input, context)
                            textInput = ""
                        }
                    },
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                ) { Icon(Icons.Default.Add, "Add", tint = Color.White) }
            }

            LazyColumn(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
                groupedTasks.keys.sortedDescending().forEach { date ->
                    stickyHeader {
                        Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                            Text(
                                text = date.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    items(groupedTasks[date] ?: emptyList(), key = { it.id }) { item ->
                        TodoRow(item, timeFormatter) { todoList.remove(item) }
                    }
                }
            }
        }
    }
}

private fun handleReminderLogic(input: String, context: Context) {
    if (input.contains(" at ", ignoreCase = true)) {
        val parts = input.split(" at ", ignoreCase = true)
        val timeStr = parts.last().trim()
        try {
            // Flexible parsing (H:m handles 9:5 as well as 09:05)
            val time = LocalTime.parse(timeStr, DateTimeFormatter.ofPattern("H:m"))
            var target = LocalDateTime.now().with(time)

            // Bug Fix: If time already passed today, set for tomorrow
            if (target.isBefore(LocalDateTime.now())) target = target.plusDays(1)

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra("task", parts[0].trim())
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                UUID.randomUUID().hashCode(), // Unique ID for multiple alarms
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )

            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                pendingIntent
            )
            Toast.makeText(context, "Reminder set for ${timeStr}!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            // Toast for debugging invalid formats
            Toast.makeText(context, "Invalid time format. Use HH:mm", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun TodoRow(item: TodoItem, formatter: DateTimeFormatter, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.task, style = MaterialTheme.typography.bodyLarge)
                Text("Added: ${item.timestamp.format(formatter)}", style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete", tint = Color.Red) }
        }
    }
}