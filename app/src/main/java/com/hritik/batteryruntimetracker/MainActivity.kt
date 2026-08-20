package com.hritik.batteryruntimetracker

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


// ============================================================
// APPLICATION
// ============================================================

class App : android.app.Application() {

    companion object {
        lateinit var instance: App
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}


// ============================================================
// MAIN ACTIVITY
// ============================================================

class MainActivity : ComponentActivity() {

    private val notificationPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            // Permission result
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 13+ notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }

        // Start battery monitoring service
        ContextCompat.startForegroundService(
            this,
            Intent(this, BatteryMonitorService::class.java)
        )

        setContent {
            MaterialTheme {
                BatteryApp()
            }
        }
    }
}


// ============================================================
// VIEW MODEL
// ============================================================

class BatteryViewModel : ViewModel() {

    private val dao =
        BatteryDatabase.get(App.instance).sessionDao()

    val sessions =
        dao.observeAll().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun clearHistory() {
        viewModelScope.launch {
            dao.deleteAll()
        }
    }
}


// ============================================================
// MAIN APP UI
// ============================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryApp(
    vm: BatteryViewModel = viewModel()
) {

    val sessions by vm.sessions.collectAsState()

    val completedSessions =
        sessions.filter {
            it.completed && it.endTime != null
        }

    val activeSession =
        sessions.firstOrNull {
            !it.completed
        }

    Scaffold(

        topBar = {

            TopAppBar(

                title = {
                    Text("Battery Runtime")
                },

                actions = {

                    if (sessions.isNotEmpty()) {

                        IconButton(
                            onClick = {
                                vm.clearHistory()
                            }
                        ) {

                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Clear history"
                            )
                        }
                    }
                }
            )
        }

    ) { padding ->

        LazyColumn(

            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),

            verticalArrangement =
                Arrangement.spacedBy(12.dp)
        ) {

            // ------------------------------------------------
            // CURRENT STATUS
            // ------------------------------------------------

            item {

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                StatusCard(
                    active = activeSession
                )
            }


            // ------------------------------------------------
            // BATTERY STATISTICS
            // ------------------------------------------------

            if (completedSessions.isNotEmpty()) {

                item {

                    BatterySummaryCard(
                        sessions = completedSessions
                    )
                }
            }


            // ------------------------------------------------
            // HISTORY TITLE
            // ------------------------------------------------

            item {

                Text(
                    text = "Completed sessions",
                    style = MaterialTheme.typography.titleLarge
                )
            }


            // ------------------------------------------------
            // NO HISTORY
            // ------------------------------------------------

            if (completedSessions.isEmpty()) {

                item {

                    Text(
                        text =
                            "No completed battery runs yet.\n\n" +
                                    "Charge your phone to 100%, unplug it, " +
                                    "and let the battery reach 1%."
                    )
                }

            } else {

                // --------------------------------------------
                // HISTORY
                // --------------------------------------------

                items(
                    items = completedSessions,
                    key = { it.id }
                ) { session ->

                    SessionCard(session)
                }
            }


            // ------------------------------------------------
            // INFORMATION
            // ------------------------------------------------

            item {

                Spacer(
                    modifier = Modifier.height(24.dp)
                )

                Text(
                    text =
                        "Android normally shuts down before a true " +
                                "electrical 0%, so 1% is used as the practical endpoint.",

                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(
                    modifier = Modifier.height(24.dp)
                )
            }
        }
    }
}


// ============================================================
// CURRENT STATUS CARD
// ============================================================

@Composable
fun StatusCard(
    active: BatterySession?
) {

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {

        Column(
            modifier = Modifier.padding(20.dp)
        ) {

            Text(
                text = "Current status",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(
                modifier = Modifier.height(10.dp)
            )


            if (active == null) {

                Text(
                    text =
                        "Waiting for a full charge.\n\n" +
                                "When the phone reaches 100% and you " +
                                "unplug it, a runtime session will start automatically."
                )

            } else {

                Text(
                    text = "⏱️ Runtime session is running",
                    style = MaterialTheme.typography.titleMedium
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                Text(
                    text =
                        "Started: ${formatDate(active.startTime)}"
                )

                Text(
                    text =
                        "Starting battery: ${active.startBattery}%"
                )

                Spacer(
                    modifier = Modifier.height(12.dp)
                )

                LiveRuntime(
                    startTime = active.startTime
                )
            }
        }
    }
}


// ============================================================
// LIVE RUNTIME COUNTER
// ============================================================

@Composable
fun LiveRuntime(
    startTime: Long
) {

    var currentTime by remember {
        mutableLongStateOf(
            System.currentTimeMillis()
        )
    }

    LaunchedEffect(startTime) {

        while (true) {

            currentTime =
                System.currentTimeMillis()

            delay(1000)
        }
    }

    val elapsed =
        currentTime - startTime

    Text(
        text =
            "Current runtime: ${formatDurationWithSeconds(elapsed)}",

        style = MaterialTheme.typography.headlineSmall
    )
}


// ============================================================
// BATTERY SUMMARY
// ============================================================

@Composable
fun BatterySummaryCard(
    sessions: List<BatterySession>
) {

    val runtimes =
        sessions.mapNotNull {

            it.endTime?.let { endTime ->
                endTime - it.startTime
            }
        }

    if (runtimes.isEmpty()) {
        return
    }

    // Total runtime
    val totalRuntime =
        runtimes.sum()

    // Average runtime
    val averageRuntime =
        totalRuntime / runtimes.size

    // Best runtime
    val bestRuntime =
        runtimes.maxOrNull() ?: 0L

    // Worst runtime
    val worstRuntime =
        runtimes.minOrNull() ?: 0L


    // --------------------------------------------------------
    // A normal session uses approximately 99% battery:
    // 100% -> 1%
    //
    // Calculate average percentage consumed per hour.
    // --------------------------------------------------------

    val averageDrainPerHour =

        if (averageRuntime > 0) {

            99.0 /
                    (averageRuntime.toDouble() / 3_600_000.0)

        } else {

            0.0
        }


    Card(
        modifier = Modifier.fillMaxWidth()
    ) {

        Column(
            modifier = Modifier.padding(20.dp)
        ) {

            Text(
                text = "📊 Battery statistics",
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(
                modifier = Modifier.height(16.dp)
            )


            SummaryRow(
                label = "Completed cycles",
                value = sessions.size.toString()
            )

            SummaryRow(
                label = "Average runtime",
                value = formatDuration(averageRuntime)
            )

            SummaryRow(
                label = "🏆 Best runtime",
                value = formatDuration(bestRuntime)
            )

            SummaryRow(
                label = "📉 Worst runtime",
                value = formatDuration(worstRuntime)
            )

            SummaryRow(
                label = "🔋 Average drain",
                value =
                    String.format(
                        Locale.getDefault(),
                        "%.1f%% / hour",
                        averageDrainPerHour
                    )
            )
        }
    }
}


// ============================================================
// SUMMARY ROW
// ============================================================

@Composable
fun SummaryRow(
    label: String,
    value: String
) {

    Row(

        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),

        horizontalArrangement =
            Arrangement.SpaceBetween
    ) {

        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}


// ============================================================
// SESSION HISTORY CARD
// ============================================================

@Composable
fun SessionCard(
    session: BatterySession
) {

    val endTime =
        session.endTime ?: return

    val runtime =
        endTime - session.startTime

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {

        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Text(
                text = formatDuration(runtime),
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(
                modifier = Modifier.height(6.dp)
            )

            Text(
                text =
                    "Start: ${formatDate(session.startTime)}"
            )

            Text(
                text =
                    "End: ${formatDate(endTime)}"
            )

            Text(
                text =
                    "Battery: ${session.startBattery}% → " +
                            "${session.endBattery ?: "—"}%"
            )
        }
    }
}


// ============================================================
// DATE FORMAT
// ============================================================

fun formatDate(
    time: Long
): String {

    return SimpleDateFormat(
        "dd MMM yyyy, hh:mm a",
        Locale.getDefault()
    ).format(
        Date(time)
    )
}


// ============================================================
// DURATION FORMAT
// ============================================================

fun formatDuration(
    milliseconds: Long
): String {

    if (milliseconds < 0) {
        return "0m"
    }

    val totalMinutes =
        milliseconds / 60_000

    val days =
        totalMinutes / 1_440

    val hours =
        (totalMinutes % 1_440) / 60

    val minutes =
        totalMinutes % 60

    return buildString {

        if (days > 0) {
            append("${days}d ")
        }

        if (hours > 0 || days > 0) {
            append("${hours}h ")
        }

        append("${minutes}m")
    }.trim()
}


// ============================================================
// DURATION FORMAT WITH SECONDS
// ============================================================

fun formatDurationWithSeconds(
    milliseconds: Long
): String {

    if (milliseconds < 0) {
        return "0s"
    }

    val totalSeconds =
        milliseconds / 1_000

    val hours =
        totalSeconds / 3_600

    val minutes =
        (totalSeconds % 3_600) / 60

    val seconds =
        totalSeconds % 60

    return buildString {

        if (hours > 0) {
            append("${hours}h ")
        }

        if (minutes > 0 || hours > 0) {
            append("${minutes}m ")
        }

        append("${seconds}s")
    }.trim()
}