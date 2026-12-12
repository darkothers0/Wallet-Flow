package com.example.ui.sheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.AccountEntity
import com.example.data.local.AccountType
import com.example.data.local.CategoryEntity
import com.example.data.local.PaymentMode
import com.example.data.local.VoiceShortcutEntity
import com.example.domain.CurrencyFormatter
import com.example.domain.ParsedVoiceEntry
import com.example.domain.VoiceEntryType
import com.example.domain.VoiceParser
import com.example.ui.components.AccountSelectorField
import com.example.ui.theme.LocalWalletFlowColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEntrySheet(
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    shortcuts: List<VoiceShortcutEntity>,
    isMasked: Boolean,
    defaultEntryType: VoiceEntryType = VoiceEntryType.EXPENSE,
    onDismiss: () -> Unit,
    onConfirmSave: (ParsedVoiceEntry, adjustLedgerAccountNow: Boolean) -> Unit,
    onConfirmBatchSave: (List<ParsedVoiceEntry>) -> Unit,
    onOpenInMultiExpense: (List<BatchExpenseDraft>) -> Unit,
    onSaveShortcut: (keyword: String, category: String, mode: PaymentMode?, accountId: Long?) -> Unit,
    onDeleteShortcut: (VoiceShortcutEntity) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalWalletFlowColors.current

    var transcript by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var speechStatus by remember {
        mutableStateOf(
            if (defaultEntryType == VoiceEntryType.REIMBURSEMENT) {
                "Claim Mode: Speak your paid expense to log under Claims"
            } else {
                "Speak 1 or multiple expenses (e.g. \"150 cash snacks and 300 UPI uber\")"
            }
        )
    }
    var parsed by remember { mutableStateOf<ParsedVoiceEntry?>(null) }
    var multiParsed by remember { mutableStateOf<List<ParsedVoiceEntry>>(emptyList()) }
    var showShortcutsDialog by remember { mutableStateOf(false) }

    // Editable fields inside the single confirmation card
    var entryType by remember { mutableStateOf(defaultEntryType) }
    var amountText by remember { mutableStateOf("") }
    var chargedText by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var toAccountId by remember { mutableStateOf(accounts.getOrNull(1)?.id) }
    var paymentMode by remember { mutableStateOf(PaymentMode.UPI) }
    var category by remember { mutableStateOf("Food") }
    var partyName by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var adjustLedgerNow by remember { mutableStateOf(true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    fun applyParsedResult(text: String) {
        if (text.isBlank()) {
            parsed = null
            multiParsed = emptyList()
            return
        }
        val results = VoiceParser.parseMulti(
            transcript = text,
            accounts = accounts,
            availableCategories = categories.map { it.name },
            shortcuts = shortcuts,
            defaultEntryType = defaultEntryType
        )
        if (results.size >= 2) {
            multiParsed = results
            parsed = results.first()
            validationError = null
            return
        }
        multiParsed = emptyList()
        val result = results.firstOrNull() ?: return
        parsed = result
        entryType = result.entryType
        amountText = result.amountPaise?.let { CurrencyFormatter.paiseToEditableString(it) } ?: ""
        chargedText = result.chargedToOfficePaise?.let { CurrencyFormatter.paiseToEditableString(it) } ?: amountText
        accountId = result.accountId ?: accounts.firstOrNull()?.id
        toAccountId = result.toAccountId ?: accounts.firstOrNull { it.id != accountId }?.id
        paymentMode = result.paymentMode
        category = result.category
        partyName = result.partyName
        purpose = result.purpose
        validationError = null
    }

    LaunchedEffect(shortcuts) {
        if (transcript.isNotBlank()) {
            applyParsedResult(transcript)
        }
    }

    val onDeviceAvailable = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
    val recognizerAvailable = remember {
        onDeviceAvailable || SpeechRecognizer.isRecognitionAvailable(context)
    }
    val speechRecognizer = remember {
        when {
            onDeviceAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizerAvailable ->
                SpeechRecognizer.createSpeechRecognizer(context)
            else -> null
        }
    }

    DisposableEffect(speechRecognizer) {
        onDispose {
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
        }
    }

    fun mapSpeechErrorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio input unavailable. Check mic or type below."
        SpeechRecognizer.ERROR_CLIENT -> "Speech session reset. Tap the mic to speak again."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied. Enable it in Settings or type below."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Speech service needs network or offline en-IN voice data. Type below instead."
        SpeechRecognizer.ERROR_NO_MATCH -> "No words recognized. Tap the mic and speak clearly, or type below."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer was busy. Tap the mic to retry."
        SpeechRecognizer.ERROR_SERVER -> "System speech service unavailable. Type or tap a phrase below."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Timed out waiting for speech. Tap the mic when ready."
        else -> "Speech cancelled (code $error). Tap the mic to retry or type below."
    }

    fun startSpeechListening() {
        if (speechRecognizer == null) {
            speechStatus = "On-device speech service unavailable; type or edit text below."
            return
        }
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                speechStatus = "Listening (en-IN)..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
                speechStatus = "Processing speech..."
            }
            override fun onError(error: Int) {
                isListening = false
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                    runCatching { speechRecognizer.cancel() }
                }
                if (transcript.isNotBlank() && parsed == null) {
                    applyParsedResult(transcript)
                    speechStatus = "Captured partial speech. Review details below."
                } else {
                    speechStatus = mapSpeechErrorMessage(error)
                }
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty()
                if (best.isNotBlank()) {
                    transcript = best
                    speechStatus = "Recognized! Review details below."
                    applyParsedResult(best)
                } else {
                    speechStatus = "No speech detected. Type below or retry."
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    transcript = partial
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDeviceAvailable)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            speechRecognizer.startListening(intent)
        } catch (_: Exception) {
            isListening = false
            speechStatus = "Speech recognition unavailable here; type or tap a phrase below."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechListening()
        } else {
            speechStatus = "Mic permission denied. Use the text box below as fallback."
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted && recognizerAvailable) {
            delay(250L)
            startSpeechListening()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Quick Entry",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = speechStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val micContainerColor by animateColorAsState(
                    targetValue = if (isListening) semantic.expense else MaterialTheme.colorScheme.primary,
                    animationSpec = tween(durationMillis = 200),
                    label = "voiceMicColor"
                )
                Box(contentAlignment = Alignment.Center) {
                    if (isListening) {
                        val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
                        val pulseScale by infiniteTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.32f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 700),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "pulseScale"
                        )
                        val pulseAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.42f,
                            targetValue = 0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 700),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "pulseAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(semantic.expense.copy(alpha = pulseAlpha))
                        )
                    }
                    FilledIconButton(
                        onClick = {
                            if (isListening) {
                                speechRecognizer?.stopListening()
                                isListening = false
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startSpeechListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = micContainerColor
                        ),
                        modifier = Modifier.size(52.dp).testTag("voice_mic_trigger")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isListening) "Stop listening" else "Start listening"
                        )
                    }
                }
            }

            OutlinedTextField(
                value = transcript,
                onValueChange = {
                    transcript = it
                    applyParsedResult(it)
                },
                label = { Text("Spoken or typed phrase (100% on-device)") },
                placeholder = { Text("e.g., Spent 250 by UPI from HDFC for lunch") },
                modifier = Modifier.fillMaxWidth().testTag("voice_transcript_input"),
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Local parser",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            // Quick phrase examples + Custom Shortcuts launcher
            val samplePhrases = if (defaultEntryType == VoiceEntryType.REIMBURSEMENT) {
                listOf(
                    "Spent 450 by UPI from HDFC for client lunch",
                    "Paid 300 cash for auto, charged 350",
                    "Paid 1200 by card from HDFC for printouts"
                )
            } else {
                listOf(
                    "Spent 150 cash on snacks and 300 by UPI from HDFC for uber",
                    "Spent 250 by UPI from HDFC for lunch",
                    "Received 5000 salary in ICICI",
                    "Lent 1000 cash to Rahul",
                    "Transferred 2000 from HDFC to Cash"
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SuggestionChip(
                    onClick = { showShortcutsDialog = true },
                    icon = { Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Shortcuts (${shortcuts.size})", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("voice_shortcuts_chip")
                )
                samplePhrases.forEach { sample ->
                    SuggestionChip(
                        onClick = {
                            transcript = sample
                            applyParsedResult(sample)
                        },
                        label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            AnimatedVisibility(
                visible = multiParsed.size >= 2,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("voice_multi_confirmation_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Multi-Expense Detected (${multiParsed.size} items)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        multiParsed.forEachIndexed { idx, item ->
                            val accName = accountsById[item.accountId]?.name ?: "Account"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${idx + 1}. ${item.purpose.ifBlank { item.category }}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "${item.category} • ${item.paymentMode.label} • $accName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatInr(item.amountPaise ?: 0L, masked = isMasked),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (item.entryType == VoiceEntryType.INCOME) semantic.income else semantic.expense
                                )
                            }
                            if (idx != multiParsed.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val drafts = multiParsed.mapIndexed { idx, entry ->
                                        BatchExpenseDraft(
                                            key = idx + 1,
                                            amountText = entry.amountPaise?.let { CurrencyFormatter.paiseToEditableString(it) } ?: "",
                                            purposeText = entry.purpose,
                                            category = entry.category,
                                            paymentMode = entry.paymentMode,
                                            accountId = entry.accountId ?: accounts.firstOrNull()?.id
                                        )
                                    }
                                    onDismiss()
                                    onOpenInMultiExpense(drafts)
                                },
                                modifier = Modifier.weight(1f).testTag("voice_open_multi_editor")
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit All")
                            }
                            Button(
                                onClick = {
                                    onConfirmBatchSave(multiParsed)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f).testTag("voice_save_multi_button")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save All (${multiParsed.size})")
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = multiParsed.size < 2 && (parsed != null || transcript.isNotBlank()),
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("voice_confirmation_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voice Confirmation Card (Editable)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = { showShortcutsDialog = true }) {
                                Text("+ Shortcut")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VoiceEntryType.entries.forEach { t ->
                                FilterChip(
                                    selected = entryType == t,
                                    onClick = { entryType = t },
                                    label = { Text(t.label) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { amountText = it; validationError = null },
                                label = { Text("Amount (₹)") },
                                prefix = { Text("₹ ") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("voice_confirm_amount")
                            )
                            if (entryType == VoiceEntryType.REIMBURSEMENT) {
                                OutlinedTextField(
                                    value = chargedText,
                                    onValueChange = { chargedText = it },
                                    label = { Text("Charged (₹)") },
                                    prefix = { Text("₹ ") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = purpose,
                            onValueChange = { purpose = it },
                            label = { Text("Purpose") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("voice_confirm_purpose")
                        )

                        if (entryType == VoiceEntryType.RECEIVABLE || entryType == VoiceEntryType.PAYABLE) {
                            OutlinedTextField(
                                value = partyName,
                                onValueChange = { partyName = it },
                                label = { Text("Party Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("voice_confirm_party")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (entryType == VoiceEntryType.RECEIVABLE) "Deduct from account now?" else "Credit account now?",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Switch(checked = adjustLedgerNow, onCheckedChange = { adjustLedgerNow = it })
                            }
                        }

                        AccountSelectorField(
                            label = if (entryType == VoiceEntryType.TRANSFER) "From Account" else "Account / Wallet / Card",
                            accounts = accounts,
                            selectedAccountId = accountId,
                            isMasked = isMasked,
                            onSelect = { acc ->
                                accountId = acc.id
                                when (acc.type) {
                                    AccountType.CREDIT_CARD -> paymentMode = PaymentMode.CARD
                                    AccountType.CASH -> paymentMode = PaymentMode.CASH
                                    AccountType.BANK -> if (paymentMode == PaymentMode.CASH) paymentMode = PaymentMode.UPI
                                }
                            }
                        )

                        if (entryType == VoiceEntryType.TRANSFER) {
                            AccountSelectorField(
                                label = "To Account",
                                accounts = accounts.filter { it.id != accountId },
                                selectedAccountId = toAccountId,
                                isMasked = isMasked,
                                onSelect = { toAccountId = it.id }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PaymentMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = paymentMode == mode,
                                    onClick = { paymentMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }

                        if (entryType == VoiceEntryType.EXPENSE || entryType == VoiceEntryType.INCOME) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = category.equals(cat.name, ignoreCase = true),
                                        onClick = { category = cat.name },
                                        label = { Text(cat.name) }
                                    )
                                }
                            }
                        }

                        validationError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }

                        Button(
                            onClick = {
                                val amt = CurrencyFormatter.rupeesInputToPaise(amountText)
                                if (amt == null || amt <= 0L) {
                                    validationError = "Enter a valid ₹ amount before saving."
                                    return@Button
                                }
                                val finalEntry = ParsedVoiceEntry(
                                    rawText = transcript,
                                    entryType = entryType,
                                    amountPaise = amt,
                                    accountId = accountId,
                                    toAccountId = toAccountId,
                                    paymentMode = paymentMode,
                                    category = category,
                                    partyName = partyName,
                                    purpose = purpose,
                                    chargedToOfficePaise = CurrencyFormatter.rupeesInputToPaise(chargedText) ?: amt
                                )
                                onConfirmSave(finalEntry, adjustLedgerNow)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("voice_save_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    if (showShortcutsDialog) {
        VoiceShortcutsDialog(
            shortcuts = shortcuts,
            categories = categories,
            accounts = accounts,
            isMasked = isMasked,
            initialKeyword = purpose.takeIf { it.isNotBlank() }.orEmpty(),
            onDismiss = { showShortcutsDialog = false },
            onSaveShortcut = onSaveShortcut,
            onDeleteShortcut = onDeleteShortcut
        )
    }
}
