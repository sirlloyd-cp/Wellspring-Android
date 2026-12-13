package com.lloyd.wellspring.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.PeriodicWorkRequest
import com.lloyd.wellspring.R
import com.lloyd.wellspring.data.BibleRepository
import java.util.concurrent.TimeUnit

private enum class RefreshUnit(val minutes: Long, val label: Int) {
    MINUTES(1, R.string.widget_refresh_minutes),
    HOURS(60, R.string.widget_refresh_hours),
    DAYS(1440, R.string.widget_refresh_days)
}

private val minimumRefreshMinutes =
    TimeUnit.MILLISECONDS.toMinutes(PeriodicWorkRequest.MIN_PERIODIC_INTERVAL_MILLIS)

class VerseWidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Set the result to CANCELED. This will cause the widget host to cancel
        // out of the widget placement if the user presses the back button.
        setResult(RESULT_CANCELED)

        // Find the widget id from the intent.
        val intent = intent
        val extras = intent.extras
        if (extras != null) {
            appWidgetId = extras.getInt(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
            )
        }

        // If this activity was started with an invalid widget ID, finish with an error.
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colorScheme = if (darkTheme) {
                darkColorScheme(primary = Color(0xFF90CAF9))
            } else {
                lightColorScheme(primary = Color(0xFF2196F3))
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ConfigurationScreen(
                        onFinished = { type, topic, interval, customUnit ->
                            saveConfiguration(type, topic, interval, customUnit)
                            finishWithSuccess()
                        }
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ConfigurationScreen(onFinished: (String, String, Long, RefreshUnit?) -> Unit) {
        val repository = remember { BibleRepository(this) }
        var topics by remember { mutableStateOf(listOf<String>()) }
        
        LaunchedEffect(Unit) {
            topics = repository.getAllTopics()
        }

        // Load existing configuration if this is a reconfiguration
        val prefs = remember { getSharedPreferences(VerseWidgetProvider.PREFS_NAME, MODE_PRIVATE) }
        val existingTopic = remember(appWidgetId) { prefs.getString(VerseWidgetProvider.PREF_TOPIC_KEY + appWidgetId, "") ?: "" }
        val existingInterval = remember(appWidgetId) { prefs.getLong(VerseWidgetProvider.PREF_INTERVAL_KEY + appWidgetId, 60L) }
        val existingType = remember(appWidgetId) { prefs.getString(VerseWidgetProvider.PREF_TYPE_KEY + appWidgetId, VerseWidgetProvider.TYPE_RANDOM) ?: VerseWidgetProvider.TYPE_RANDOM }
        
        var selectedType by remember { mutableStateOf(existingType) }
        var selectedTopic by remember { mutableStateOf(existingTopic) }
        var showTopicPicker by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        val existingCustomUnit = remember(appWidgetId) {
            val unitName = prefs.getString(VerseWidgetProvider.PREF_CUSTOM_INTERVAL_UNIT_KEY + appWidgetId, null)
            RefreshUnit.entries.firstOrNull { it.name == unitName }
        }
        var selectedInterval by rememberSaveable {
            mutableStateOf(existingInterval.takeIf { existingCustomUnit == null })
        }
        var customUnit by rememberSaveable { mutableStateOf(existingCustomUnit ?: RefreshUnit.HOURS) }
        var customAmount by rememberSaveable {
            mutableStateOf(existingCustomUnit?.let { (existingInterval / it.minutes).toString() } ?: "1")
        }

        val customMinutes = customAmount.trim().toIntOrNull()?.times(customUnit.minutes)
        val refreshInterval = selectedInterval ?: customMinutes?.takeIf { it >= minimumRefreshMinutes }

        val filteredTopics = remember(topics, searchQuery) {
            if (searchQuery.isEmpty()) {
                topics
            } else {
                topics.filter { it.contains(searchQuery, ignoreCase = true) }
            }
        }

        val intervals = listOf(
            "Every Hour" to 60L,
            "Every 4 Hours" to 240L,
            "Every 12 Hours" to 720L,
            "Every Day" to 1440L,
            "Manual Only" to -1L,
            stringResource(R.string.widget_refresh_custom) to null
        )

        if (showTopicPicker) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Select Topic") },
                        navigationIcon = {
                            IconButton(onClick = { 
                                showTopicPicker = false
                                searchQuery = ""
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    )
                }
            ) { padding ->
                Column(modifier = Modifier.padding(padding)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search topics...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filteredTopics) { topic ->
                            ListItem(
                                headlineContent = { Text(topic) },
                                modifier = Modifier.clickable {
                                    selectedTopic = topic
                                    showTopicPicker = false
                                    searchQuery = ""
                                }
                            )
                        }
                        
                        if (filteredTopics.isEmpty() && topics.isNotEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No topics match your search.", color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.widget_edit_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 32.dp)
                )

                Text(
                    text = "Source",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
                )

                OutlinedButton(
                    onClick = { selectedType = VerseWidgetProvider.TYPE_RANDOM },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = if (selectedType == VerseWidgetProvider.TYPE_RANDOM)
                        ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    else ButtonDefaults.outlinedButtonColors()
                ) {
                    Text("Random Verses")
                }

                OutlinedButton(
                    onClick = { 
                        selectedType = VerseWidgetProvider.TYPE_TOPIC
                        showTopicPicker = true 
                    },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = if (selectedType == VerseWidgetProvider.TYPE_TOPIC)
                        ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    else ButtonDefaults.outlinedButtonColors()
                ) {
                    Text(if (selectedTopic.isEmpty()) "By Topic" else "Topic: $selectedTopic")
                }

                OutlinedButton(
                    onClick = { selectedType = VerseWidgetProvider.TYPE_BOOKMARKS },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = if (selectedType == VerseWidgetProvider.TYPE_BOOKMARKS)
                        ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    else ButtonDefaults.outlinedButtonColors()
                ) {
                    Text("My Bookmarks")
                }

                Text(
                    text = "Refresh Frequency",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
                )

                Column(Modifier.selectableGroup()) {
                    intervals.forEach { (label, minutes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedInterval == minutes,
                                    role = Role.RadioButton,
                                    onClick = { selectedInterval = minutes }
                                )
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedInterval == minutes, onClick = null)
                            Text(text = label, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }

                if (selectedInterval == null) {
                    OutlinedTextField(
                        value = customAmount,
                        onValueChange = { customAmount = it },
                        label = { Text(stringResource(R.string.widget_refresh_every)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = customAmount.isNotBlank() && refreshInterval == null,
                        supportingText = {
                            Text(
                                if (customAmount.isNotBlank() && customMinutes == null) {
                                    stringResource(R.string.widget_refresh_whole_number)
                                } else {
                                    stringResource(R.string.widget_refresh_minimum, minimumRefreshMinutes)
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        RefreshUnit.entries.forEachIndexed { index, unit ->
                            SegmentedButton(
                                selected = customUnit == unit,
                                onClick = { customUnit = unit },
                                shape = SegmentedButtonDefaults.itemShape(index, RefreshUnit.entries.size),
                                label = { Text(stringResource(unit.label)) }
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        if (refreshInterval != null) {
                            val finalTopic = if (selectedType == VerseWidgetProvider.TYPE_TOPIC) selectedTopic else ""
                            onFinished(selectedType, finalTopic, refreshInterval, customUnit.takeIf { selectedInterval == null })
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    enabled = refreshInterval != null &&
                        (selectedType != VerseWidgetProvider.TYPE_TOPIC || selectedTopic.isNotEmpty())
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Apply Settings")
                }
            }
        }
    }

    private fun saveConfiguration(type: String, topic: String, interval: Long, customUnit: RefreshUnit?) {
        val prefs = getSharedPreferences(VerseWidgetProvider.PREFS_NAME, MODE_PRIVATE)
        prefs.edit().apply {
            putString(VerseWidgetProvider.PREF_TYPE_KEY + appWidgetId, type)
            putString(VerseWidgetProvider.PREF_TOPIC_KEY + appWidgetId, topic)
            putLong(VerseWidgetProvider.PREF_INTERVAL_KEY + appWidgetId, interval)
            putString(VerseWidgetProvider.PREF_CUSTOM_INTERVAL_UNIT_KEY + appWidgetId, customUnit?.name)
            apply()
        }
    }

    private fun finishWithSuccess() {
        // Push initial update for this widget
        val intent = Intent(this, VerseWidgetProvider::class.java).apply {
            action = VerseWidgetProvider.ACTION_CONFIGURED
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        sendBroadcast(intent)

        // Make sure we pass back the original appWidgetId
        val resultValue = Intent()
        resultValue.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultValue)
        finish()
    }
}
