package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.StudyAssistantViewModel
import com.example.ui.ChatMessage
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.io.OutputStreamWriter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val systemInDarkTheme = isSystemInDarkTheme()
            var isDarkMode by remember { mutableStateOf(systemInDarkTheme) }
            MyApplicationTheme(darkTheme = isDarkMode) {
                StudyAssistantApp(
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = { isDarkMode = !isDarkMode }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyAssistantApp(
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit,
    viewModel: StudyAssistantViewModel = viewModel()
) {
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // Pomodoro Timer State
    var timeRemaining by remember { mutableLongStateOf(25 * 60L) }
    var isTimerRunning by remember { mutableStateOf(false) }
    var timerMode by remember { mutableStateOf("Focus") } // Focus, Break

    // Study Goal State
    var dailyGoalMinutes by remember { mutableIntStateOf(120) } // Default 2 hours
    var studyMinutesCompleted by remember { mutableIntStateOf(0) }
    var showGoalDialog by remember { mutableStateOf(false) }

    // Study Streak State
    var studyStreak by remember { mutableIntStateOf(0) }
    var lastGoalDate by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(studyMinutesCompleted) {
        if (studyMinutesCompleted >= dailyGoalMinutes && dailyGoalMinutes > 0) {
            val today = LocalDate.now()
            if (lastGoalDate != today) {
                if (lastGoalDate == today.minusDays(1)) {
                    studyStreak++
                } else {
                    studyStreak = 1
                }
                lastGoalDate = today
                Toast.makeText(context, "Daily goal met! Streak: $studyStreak days 🔥", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(isTimerRunning) {
        if (isTimerRunning) {
            while (timeRemaining > 0) {
                kotlinx.coroutines.delay(1000)
                timeRemaining--
                // Increment study progress every minute during focus mode
                if (timerMode == "Focus" && timeRemaining % 60 == 0L && timeRemaining != (25 * 60L)) {
                    studyMinutesCompleted++
                }
            }
            if (timeRemaining == 0L && timerMode == "Focus") {
                // Add the last minute when session ends
                studyMinutesCompleted++
            }
            isTimerRunning = false
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.openOutputStream(it)?.use { outputStream ->
                    OutputStreamWriter(outputStream).use { writer ->
                        writer.write("# Study Session Export\n\n")
                        messages.forEach { msg ->
                            val role = if (msg.role == "user") "## Me" else "## Assistant"
                            writer.write("$role\n${msg.text}\n\n")
                        }
                    }
                }
                Toast.makeText(context, "Exported successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
             listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
         topBar = {
             TopAppBar(
                 title = { },
                 actions = {
                     IconButton(
                         onClick = onToggleDarkMode
                     ) {
                         Icon(
                             imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                             contentDescription = "Toggle Dark Mode",
                             tint = MaterialTheme.colorScheme.onSurface
                         )
                     }
                     Spacer(modifier = Modifier.width(8.dp))
                     IconButton(
                         onClick = { exportLauncher.launch("study_notes_${System.currentTimeMillis()}.md") },
                         enabled = messages.size > 1
                     ) {
                         Icon(
                             imageVector = Icons.Default.SaveAlt,
                             contentDescription = "Export Notes",
                             tint = MaterialTheme.colorScheme.onSurface
                         )
                     }
                     Spacer(modifier = Modifier.width(8.dp))
                     Box(
                         modifier = Modifier
                             .padding(end = 16.dp)
                             .size(40.dp)
                             .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp)),
                         contentAlignment = Alignment.Center
                     ) {
                         Text(
                             text = "A",
                             color = MaterialTheme.colorScheme.onPrimaryContainer,
                             fontWeight = FontWeight.Bold,
                             style = MaterialTheme.typography.titleLarge
                         )
                     }
                 },
                 navigationIcon = {
                     Column(modifier = Modifier.padding(start = 16.dp)) {
                         Text(
                             text = "Good morning,",
                             style = MaterialTheme.typography.labelMedium,
                             color = MaterialTheme.colorScheme.onSurfaceVariant
                         )
                         Text(
                             text = "Alex Chen",
                             style = MaterialTheme.typography.titleLarge,
                             fontWeight = FontWeight.Bold,
                             color = MaterialTheme.colorScheme.onSurface
                         )
                     }
                 },
                 colors = TopAppBarDefaults.topAppBarColors(
                     containerColor = MaterialTheme.colorScheme.background,
                 )
             )
         },
         modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
         Column(
             modifier = Modifier
                 .fillMaxSize()
                 .padding(innerPadding)
                 .background(MaterialTheme.colorScheme.background)
         ) {
             PomodoroTimerCard(
                 timeRemaining = timeRemaining,
                 isTimerRunning = isTimerRunning,
                 timerMode = timerMode,
                 onToggleTimer = { isTimerRunning = !isTimerRunning },
                 onReset = { 
                     isTimerRunning = false
                     timeRemaining = if (timerMode == "Focus") 25 * 60L else 5 * 60L
                 },
                 onModeChange = { mode ->
                     timerMode = mode
                     isTimerRunning = false
                     timeRemaining = if (mode == "Focus") 25 * 60L else 5 * 60L
                 }
             )

             StudyGoalCard(
                 completedMinutes = studyMinutesCompleted,
                 goalMinutes = dailyGoalMinutes,
                 onEditGoal = { showGoalDialog = true }
             )

             StudyStreakCard(streak = studyStreak)

             if (showGoalDialog) {
                 AlertDialog(
                     onDismissRequest = { showGoalDialog = false },
                     title = { Text("Set Daily Study Goal") },
                     text = {
                         Column {
                             Text("Enter your goal in minutes:")
                             OutlinedTextField(
                                 value = dailyGoalMinutes.toString(),
                                 onValueChange = { dailyGoalMinutes = it.toIntOrNull() ?: dailyGoalMinutes },
                                 modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                 singleLine = true
                             )
                         }
                     },
                     confirmButton = {
                         TextButton(onClick = { showGoalDialog = false }) {
                             Text("Save")
                         }
                     }
                 )
             }

             var notesText by remember { mutableStateOf("") }
             
             Surface(
                 modifier = Modifier
                     .fillMaxWidth()
                     .padding(horizontal = 16.dp, vertical = 8.dp),
                 shape = RoundedCornerShape(24.dp),
                 color = MaterialTheme.colorScheme.surfaceVariant
             ) {
                 Column(modifier = Modifier.padding(16.dp)) {
                     Text(
                         text = "Study Material",
                         style = MaterialTheme.typography.titleMedium,
                         color = MaterialTheme.colorScheme.onSurfaceVariant,
                         modifier = Modifier.padding(bottom = 8.dp)
                     )
                     OutlinedTextField(
                         value = notesText,
                         onValueChange = { notesText = it },
                         modifier = Modifier
                             .fillMaxWidth()
                             .height(120.dp),
                         placeholder = { Text("Paste your notes or textbook content here...") },
                         trailingIcon = {
                             SpeechToTextButton(onRecognitionMatch = { recognizedText ->
                                 notesText = if (notesText.isEmpty()) recognizedText else "$notesText $recognizedText"
                             })
                         },
                         colors = OutlinedTextFieldDefaults.colors(
                             focusedBorderColor = MaterialTheme.colorScheme.primary,
                             unfocusedBorderColor = MaterialTheme.colorScheme.outline
                         )
                     )
                     Spacer(modifier = Modifier.height(12.dp))
                     @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                     FlowRow(
                         modifier = Modifier.fillMaxWidth(),
                         horizontalArrangement = Arrangement.End,
                     ) {
                         OutlinedButton(
                             onClick = {
                                 if (notesText.isNotBlank()) {
                                     viewModel.sendMessage("Please summarize these notes:\n\n$notesText")
                                     notesText = ""
                                 }
                             },
                             modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                             enabled = notesText.isNotBlank() && !isLoading
                         ) {
                             Text("Summarize")
                         }
                         OutlinedButton(
                             onClick = {
                                 if (notesText.isNotBlank()) {
                                     viewModel.sendMessage("Generate a list of the 5 most important questions and their answers from these notes to help me study:\n\n$notesText")
                                     notesText = ""
                                 }
                             },
                             modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                             enabled = notesText.isNotBlank() && !isLoading
                         ) {
                             Text("Key Q&A")
                         }
                         OutlinedButton(
                             onClick = {
                                 if (notesText.isNotBlank()) {
                                     viewModel.sendMessage("Create clearly formatted study flashcards (Q&A pairs) from these notes:\n\n$notesText")
                                     notesText = ""
                                 }
                             },
                             modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                             enabled = notesText.isNotBlank() && !isLoading
                         ) {
                             Text("Flashcards")
                         }
                         Button(
                             onClick = {
                                 if (notesText.isNotBlank()) {
                                     viewModel.sendMessage("Start a multiple-choice quiz based on these notes. Ask me 5 questions one by one and wait for my answer each time. Keep track of my score and let me know how I'm doing after each question. When the quiz is over, give me my final score. Notes:\n\n$notesText")
                                     notesText = ""
                                 }
                             },
                             modifier = Modifier.padding(bottom = 4.dp),
                             enabled = notesText.isNotBlank() && !isLoading
                         ) {
                             Text("Quiz Me")
                         }
                     }
                 }
             }

             LazyColumn(
                 state = listState,
                 modifier = Modifier
                     .weight(1f)
                     .fillMaxWidth()
                     .padding(horizontal = 16.dp),
                 contentPadding = PaddingValues(vertical = 16.dp),
                 verticalArrangement = Arrangement.spacedBy(16.dp)
             ) {
                  items(messages) { message ->
                      MessageBubble(message)
                  }
                  if (isLoading) {
                      item {
                          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                              CircularProgressIndicator(modifier = Modifier.size(24.dp))
                          }
                      }
                  }
             }

             Box(
                 modifier = Modifier
                     .fillMaxWidth()
                     .padding(16.dp)
                     .navigationBarsPadding()
                     .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(32.dp))
             ) {
                 Row(
                     modifier = Modifier
                         .padding(horizontal = 20.dp, vertical = 8.dp)
                         .fillMaxWidth(),
                     verticalAlignment = Alignment.CenterVertically
                 ) {
                     Text(text = "⚡", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 12.dp))
                     BasicTextField(
                         value = inputText,
                         onValueChange = { inputText = it },
                         modifier = Modifier.weight(1f),
                         textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                         maxLines = 4,
                         decorationBox = { innerTextField ->
                             Box(
                                 modifier = Modifier.fillMaxWidth(),
                                 contentAlignment = Alignment.CenterStart
                             ) {
                                 if (inputText.isEmpty()) {
                                     Text(
                                         text = "Ask your study buddy anything...",
                                         style = MaterialTheme.typography.bodyLarge,
                                         color = MaterialTheme.colorScheme.onSurfaceVariant
                                     )
                                 }
                                 innerTextField()
                             }
                         }
                     )
                     Spacer(modifier = Modifier.width(12.dp))
                     IconButton(
                         onClick = {
                             if (inputText.isNotBlank()) {
                                 viewModel.sendMessage(inputText)
                                 inputText = ""
                             }
                         },
                         modifier = Modifier
                             .size(40.dp)
                             .background(
                                 if (inputText.isNotBlank() && !isLoading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                 RoundedCornerShape(20.dp)
                             ),
                         enabled = !isLoading && inputText.isNotBlank()
                     ) {
                         Icon(
                             imageVector = Icons.AutoMirrored.Filled.Send,
                             contentDescription = "Send message",
                             tint = if (inputText.isNotBlank() && !isLoading) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                             modifier = Modifier.size(20.dp)
                         )
                     }
                 }
             }
         }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val bubbleColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val shape = if (isUser) {
        RoundedCornerShape(28.dp, 28.dp, 8.dp, 28.dp)
    } else {
        RoundedCornerShape(28.dp, 28.dp, 28.dp, 8.dp)
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (message.isError) MaterialTheme.colorScheme.errorContainer else bubbleColor)
                    .padding(20.dp)
            ) {
                Column {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge.copy(fontStyle = if (!isUser) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal),
                        color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer else textColor
                    )
                    
                    if (!isUser && !message.isError) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(message.text))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.height(32.dp).align(Alignment.End)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy text",
                                modifier = Modifier.size(16.dp),
                                tint = textColor.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpeechToTextButton(
    onRecognitionMatch: (String) -> Unit
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    
    val speechRecognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
    }
    
    val listener = remember {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isRecording = false }
            override fun onError(error: Int) { isRecording = false }
            override fun onResults(results: Bundle?) {
                isRecording = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    onRecognitionMatch(matches[0])
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }
    
    LaunchedEffect(speechRecognizer, listener) {
        speechRecognizer.setRecognitionListener(listener)
    }

    DisposableEffect(Unit) {
        onDispose {
            speechRecognizer.destroy()
        }
    }
    
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                isRecording = true
                speechRecognizer.startListening(intent)
            } else {
                Toast.makeText(context, "Microphone permission denied", Toast.LENGTH_SHORT).show()
            }
        }
    )

    IconButton(
        onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                if (isRecording) {
                    speechRecognizer.stopListening()
                    isRecording = false
                } else {
                    isRecording = true
                    speechRecognizer.startListening(intent)
                }
            } else {
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    ) {
        Icon(
            imageVector = if (isRecording) Icons.Default.MicOff else Icons.Default.Mic,
            contentDescription = if (isRecording) "Stop Recording" else "Start Recording",
            tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun StudyGoalCard(
    completedMinutes: Int,
    goalMinutes: Int,
    onEditGoal: () -> Unit
) {
    val progress = (completedMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f)
    val percentage = (progress * 100).toInt()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Daily Study Goal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "$completedMinutes / $goalMinutes minutes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                }
                IconButton(onClick = onEditGoal) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Goal",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.1f),
            )
            
            Text(
                text = if (progress >= 1f) "Goal Achieved! 🎉" else "$percentage% of your goal reached",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun StudyStreakCard(streak: Int) {
    if (streak == 0) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "🔥",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "Study Streak",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                )
                Text(
                    text = "$streak Days",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Keep going!",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
fun PomodoroTimerCard(
    timeRemaining: Long,
    isTimerRunning: Boolean,
    timerMode: String,
    onToggleTimer: () -> Unit,
    onReset: () -> Unit,
    onModeChange: (String) -> Unit
) {
    val minutes = timeRemaining / 60
    val seconds = timeRemaining % 60
    val timeStr = String.format("%02d:%02d", minutes, seconds)
    
    val totalTime = if (timerMode == "Focus") 25 * 60f else 5 * 60f
    val progress = timeRemaining / totalTime

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (timerMode == "Focus") "Focus Session" else "Short Break",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    TextButton(onClick = { onModeChange("Focus") }) {
                        Text("Focus", color = if (timerMode == "Focus") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    TextButton(onClick = { onModeChange("Break") }) {
                        Text("Break", color = if (timerMode == "Break") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }

            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(120.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 8.dp,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.1f),
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = onToggleTimer,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(if (isTimerRunning) "Pause" else "Start")
                }
                OutlinedButton(
                    onClick = onReset,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("Reset")
                }
            }
        }
    }
}
