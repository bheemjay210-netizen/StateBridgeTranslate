package com.statebridge.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

data class LangOption(
    val name: String,
    val speechTag: String,
    val mlKitCode: String,
    val ttsLocale: Locale
)

data class SubtitleEntry(
    val id: Long,
    val original: String,
    val translated: String
)

class MainActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
            }
        }

        setContent {
            BhashaSetuApp(
                onSpeakText = { text, locale ->
                    if (isTtsReady && text.isNotBlank()) {
                        tts?.language = locale
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sub_speak")
                    }
                }
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BhashaSetuApp(
    onSpeakText: (String, Locale) -> Unit
) {
    val context = LocalContext.current

    val languages = remember {
        listOf(
            LangOption("Tamil", "ta-IN", TranslateLanguage.TAMIL, Locale("ta", "IN")),
            LangOption("Hindi", "hi-IN", TranslateLanguage.HINDI, Locale("hi", "IN")),
            LangOption("English", "en-IN", TranslateLanguage.ENGLISH, Locale.ENGLISH),
            LangOption("Telugu", "te-IN", TranslateLanguage.TELUGU, Locale("te", "IN")),
            LangOption("Kannada", "kn-IN", TranslateLanguage.KANNADA, Locale("kn", "IN")),
            LangOption("Malayalam", "ml-IN", TranslateLanguage.MALAYALAM, Locale("ml", "IN")),
            LangOption("Marathi", "mr-IN", TranslateLanguage.MARATHI, Locale("mr", "IN")),
            LangOption("Bengali", "bn-IN", TranslateLanguage.BENGALI, Locale("bn", "IN")),
            LangOption("Gujarati", "gu-IN", TranslateLanguage.GUJARATI, Locale("gu", "IN")),
            LangOption("Punjabi", "pa-IN", TranslateLanguage.PUNJABI, Locale("pa", "IN"))
        )
    }

    var sourceLang by remember { mutableStateOf(languages[0]) } // Tamil default
    var targetLang by remember { mutableStateOf(languages[1]) } // Hindi default

    var isListening by remember { mutableStateOf(false) }
    var autoSpeak by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Mic dabakar aas-paas ki baat suno") }
    var liveOriginal by remember { mutableStateOf("") }
    var liveTranslated by remember { mutableStateOf("") }
    var subtitles by remember { mutableStateOf(listOf<SubtitleEntry>()) }

    var sourceExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(Unit) {
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun translateAndShow(spokenText: String, isFinal: Boolean) {
        liveOriginal = spokenText
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang.mlKitCode)
            .setTargetLanguage(targetLang.mlKitCode)
            .build()
        val translator = Translation.getClient(options)
        val conditions = DownloadConditions.Builder().build()

        translator.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                translator.translate(spokenText)
                    .addOnSuccessListener { translated ->
                        liveTranslated = translated
                        if (isFinal && translated.isNotBlank()) {
                            subtitles = (listOf(
                                SubtitleEntry(
                                    id = System.currentTimeMillis(),
                                    original = spokenText,
                                    translated = translated
                                )
                            ) + subtitles).take(25)

                            if (autoSpeak) {
                                onSpeakText(translated, targetLang.ttsLocale)
                            }
                        }
                        translator.close()
                    }
                    .addOnFailureListener {
                        liveTranslated = spokenText
                        translator.close()
                    }
            }
            .addOnFailureListener {
                statusText = "Language pack download ke liye net check karein"
                translator.close()
            }
    }

    fun startListeningSession() {
        if (speechRecognizer == null) {
            statusText = "Is device par Speech Recognizer available nahi hai"
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceLang.speechTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                statusText = "Sun raha hai (${sourceLang.name})..."
            }

            override fun onBeginningOfSpeech() {
                statusText = "Awaaz aa rahi hai..."
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (isListening) {
                    statusText = "Process ho raha hai..."
                }
            }

            override fun onError(error: Int) {
                if (isListening) {
                    // Restart loop for continuous surrounding listening
                    speechRecognizer.startListening(intent)
                } else {
                    statusText = "Ruka hua hai"
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()
                if (!best.isNullOrBlank()) {
                    translateAndShow(best, isFinal = true)
                }
                if (isListening) {
                    speechRecognizer.startListening(intent)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    translateAndShow(partial, isFinal = false)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        isListening = true
        speechRecognizer.startListening(intent)
    }

    fun stopListeningSession() {
        isListening = false
        speechRecognizer?.stopListening()
        statusText = "Band kar diya gaya"
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListeningSession()
        } else {
            statusText = "Mic permission zaroori hai aas-paas ki awaaz sunne ke liye"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BhashaSetu", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            "Surroundings Live Subtitles & Voice",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Language Selector Row
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Source Dropdown
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { sourceExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sunega: ${sourceLang.name}", maxLines = 1)
                        }
                        DropdownMenu(
                            expanded = sourceExpanded,
                            onDismissRequest = { sourceExpanded = false }
                        ) {
                            languages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.name) },
                                    onClick = {
                                        sourceLang = lang
                                        sourceExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val temp = sourceLang
                            sourceLang = targetLang
                            targetLang = temp
                        }
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap languages")
                    }

                    // Target Dropdown
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { targetExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Bhasha: ${targetLang.name}", maxLines = 1)
                        }
                        DropdownMenu(
                            expanded = targetExpanded,
                            onDismissRequest = { targetExpanded = false }
                        ) {
                            languages.forEach { lang ->
                                DropdownMenuItem(
                                    text = { Text(lang.name) },
                                    onClick = {
                                        targetLang = lang
                                        targetExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Live Subtitle Hero Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF101828))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = statusText,
                        color = Color(0xFF98A2B3),
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (liveTranslated.isNotBlank()) liveTranslated else "Yahan live translated subtitle dikhega...",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 28.sp
                    )
                    if (liveOriginal.isNotBlank()) {
                        Text(
                            text = "Aas-paas: $liveOriginal",
                            color = Color(0xFFD0D5DD),
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Controls: Mic + Volume Readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (isListening) {
                            stopListeningSession()
                        } else {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPerm) {
                                startListeningSession()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isListening) "Sunna Roko" else "Sunna Shuru Karo")
                }

                // Volume / Speak Button
                FilledTonalIconButton(
                    onClick = {
                        autoSpeak = !autoSpeak
                        if (autoSpeak && liveTranslated.isNotBlank()) {
                            onSpeakText(liveTranslated, targetLang.ttsLocale)
                        }
                    },
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Auto speak translation",
                        tint = if (autoSpeak) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = if (autoSpeak) "Volume mode: ON (Translated line bol kar sunayega)" else "Volume mode: OFF (Tap volume icon to speak aloud)",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Recent Lines Feed
            Text(
                text = "Haal ki Baatcheet",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(subtitles, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.translated,
                                fontWeight = FontWeight.Medium,
                                fontSize = 16.sp
                            )
                            Text(
                                text = item.original,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
