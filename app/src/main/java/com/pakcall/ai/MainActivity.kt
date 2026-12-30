package com.pakcall.ai

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pakcall.ai.ai.AiCallSummary
import com.pakcall.ai.ai.AiCommandParser
import com.pakcall.ai.ai.AiCommandResult
import com.pakcall.ai.ai.GeminiCallAssistant
import com.pakcall.ai.call.CallOverlayService
import com.pakcall.ai.call.ContactLookup
import com.pakcall.ai.call.ContactMatch
import com.pakcall.ai.call.WhatsAppNotificationListener
import com.pakcall.ai.data.CallLogStore
import com.pakcall.ai.data.ScreenedCall
import com.pakcall.ai.ui.theme.PakCallAITheme
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CallLogStore.init(this)
        setContent {
            PakCallAITheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PakCallAppShell()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PakCallAppShell() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var hasScreeningRole by remember { mutableStateOf(checkCallScreeningRole(context)) }
    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasPhonePerm by remember { mutableStateOf(hasPermission(context, Manifest.permission.READ_PHONE_STATE)) }
    var hasContactsPerm by remember { mutableStateOf(hasPermission(context, Manifest.permission.READ_CONTACTS)) }
    var hasNotificationsPerm by remember { mutableStateOf(hasNotificationPermission(context)) }
    var hasNotifListener by remember { mutableStateOf(isNotificationListenerEnabled(context)) }

    val recentCalls by CallLogStore.recentCalls.collectAsState()
    val blockedNumbers by CallLogStore.blockedNumbers.collectAsState()
    val savedApiKey by CallLogStore.geminiApiKey.collectAsState()
    val selectedLanguage by CallLogStore.aiLanguage.collectAsState()

    fun refreshStatus() {
        hasScreeningRole = checkCallScreeningRole(context)
        hasOverlay = Settings.canDrawOverlays(context)
        hasPhonePerm = hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        hasContactsPerm = hasPermission(context, Manifest.permission.READ_CONTACTS)
        hasNotificationsPerm = hasNotificationPermission(context)
        hasNotifListener = isNotificationListenerEnabled(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { refreshStatus() }

    val permsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshStatus() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("PakCall AI", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text("AI") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Call, contentDescription = null) },
                    label = { Text("Calls") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> HomeTab(
                modifier = Modifier.padding(padding),
                hasScreeningRole = hasScreeningRole,
                hasOverlay = hasOverlay,
                hasPhonePerm = hasPhonePerm,
                hasContactsPerm = hasContactsPerm,
                hasNotificationsPerm = hasNotificationsPerm,
                hasNotifListener = hasNotifListener,
                onRequestRole = {
                    val roleManager = context.getSystemService(RoleManager::class.java)
                    if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                        roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                    }
                },
                onRequestOverlay = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                },
                onRequestPerms = {
                    val list = mutableListOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.CALL_PHONE,
                        Manifest.permission.SEND_SMS
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        list.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permsLauncher.launch(list.toTypedArray())
                },
                onRequestNotifListener = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onTestOverlay = {
                    CallOverlayService.show(
                        context = context,
                        number = "+92 300 1234567",
                        displayName = "Ali (Demo Caller)",
                        mode = CallOverlayService.MODE_CALLER_ID,
                        status = "Screened · Allowed"
                    )
                }
            )

            1 -> AiAssistantTab(
                modifier = Modifier.padding(padding),
                savedApiKey = savedApiKey,
                selectedLanguage = selectedLanguage,
                hasOverlay = hasOverlay,
                onGoSettings = { selectedTab = 3 }
            )

            2 -> CallsTab(
                modifier = Modifier.padding(padding),
                recentCalls = recentCalls,
                blockedNumbers = blockedNumbers
            )

            3 -> SettingsTab(
                modifier = Modifier.padding(padding),
                savedApiKey = savedApiKey,
                selectedLanguage = selectedLanguage
            )
        }
    }
}

@Composable
private fun HomeTab(
    modifier: Modifier,
    hasScreeningRole: Boolean,
    hasOverlay: Boolean,
    hasPhonePerm: Boolean,
    hasContactsPerm: Boolean,
    hasNotificationsPerm: Boolean,
    hasNotifListener: Boolean,
    onRequestRole: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestPerms: () -> Unit,
    onRequestNotifListener: () -> Unit,
    onTestOverlay: () -> Unit
) {
    val allReady = hasScreeningRole && hasOverlay && hasPhonePerm && hasNotificationsPerm
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (allReady) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = if (allReady) "Protection Active" else "Setup Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (allReady) {
                            "Incoming calls are being screened on your device."
                        } else {
                            "Grant the permissions below to enable AI call screening."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (hasOverlay) {
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onTestOverlay) {
                            Text("Test Caller ID Overlay")
                        }
                    }
                }
            }
        }

        item {
            PermissionCard(
                title = "Call Screening Role",
                description = "Lets PakCall AI inspect incoming SIM calls.",
                granted = hasScreeningRole,
                actionLabel = "Set Default",
                onAction = onRequestRole
            )
        }

        item {
            PermissionCard(
                title = "Overlay Window",
                description = "Shows Caller ID and post-call summary cards.",
                granted = hasOverlay,
                actionLabel = "Allow",
                onAction = onRequestOverlay
            )
        }

        item {
            PermissionCard(
                title = "Phone, Contacts & Notifications",
                description = "Identify callers and find contacts for AI commands.",
                granted = hasPhonePerm && hasContactsPerm && hasNotificationsPerm,
                actionLabel = "Grant",
                onAction = onRequestPerms
            )
        }

        item {
            PermissionCard(
                title = "WhatsApp Call Alerts (Optional)",
                description = "Shows Caller ID popup for incoming WhatsApp calls.",
                granted = hasNotifListener,
                actionLabel = "Enable",
                onAction = onRequestNotifListener
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun AiAssistantTab(
    modifier: Modifier,
    savedApiKey: String,
    selectedLanguage: String,
    hasOverlay: Boolean,
    onGoSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var commandInput by remember { mutableStateOf("") }
    var isParsingCommand by remember { mutableStateOf(false) }
    var commandResult by remember { mutableStateOf<AiCommandResult?>(null) }
    var matchedContact by remember { mutableStateOf<ContactMatch?>(null) }

    var testCallerInput by remember { mutableStateOf("+92 300 1234567") }
    var testContextInput by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var aiSummaryResult by remember { mutableStateOf<AiCallSummary?>(null) }
    var aiErrorMsg by remember { mutableStateOf<String?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                commandInput = spoken
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "AI Voice / Text Command",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Example: \"Mama ko call lagao aur bolo aaj nahi aunga\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = { commandInput = it },
                            label = { Text("Command likho ya mic dabao") },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(
                                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                    )
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Command bolain...")
                                }
                                try {
                                    voiceLauncher.launch(intent)
                                } catch (_: Exception) {
                                    aiErrorMsg = "Speech recognizer available nahi hai."
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Speak",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Button(
                        enabled = !isParsingCommand && commandInput.isNotBlank(),
                        onClick = {
                            isParsingCommand = true
                            commandResult = null
                            matchedContact = null
                            scope.launch {
                                val parsed = AiCommandParser.parseCommand(
                                    apiKey = savedApiKey,
                                    language = selectedLanguage,
                                    userCommand = commandInput
                                )
                                commandResult = parsed
                                if (parsed.contactQuery.isNotBlank()) {
                                    matchedContact = ContactLookup.findContactByName(
                                        context,
                                        parsed.contactQuery
                                    )
                                }
                                isParsingCommand = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isParsingCommand) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Samajh raha hoon...")
                        } else {
                            Text("Prepare Action ($selectedLanguage)")
                        }
                    }

                    commandResult?.let { res ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(res.replyText, fontWeight = FontWeight.SemiBold)
                                matchedContact?.let { contact ->
                                    Text(
                                        "Contact: ${contact.displayName} (${contact.phoneNumber})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } ?: Text(
                                    "Contact: ${res.contactQuery.ifBlank { "Not found" }} (enter/select manually if needed)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (res.messageText.isNotBlank()) {
                                    Text(
                                        "Message: \"${res.messageText}\"",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                val targetNumber = matchedContact?.phoneNumber.orEmpty()
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            placeDirectCall(context, targetNumber)
                                        }
                                    ) {
                                        Text("Call")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            openWhatsAppMessage(context, targetNumber, res.messageText)
                                        }
                                    ) {
                                        Text("WhatsApp")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            sendDirectSms(context, targetNumber, res.messageText)
                                        }
                                    ) {
                                        Text("SMS")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Gemini Call Summary",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (savedApiKey.isBlank()) {
                        Text(
                            "Gemini API key set nahi hai — Settings tab mein ja kar free key add karo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onGoSettings) {
                            Text("Open Settings")
                        }
                    }

                    OutlinedTextField(
                        value = testCallerInput,
                        onValueChange = { testCallerInput = it },
                        label = { Text("Caller number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = testContextInput,
                        onValueChange = { testContextInput = it },
                        label = { Text("Call note / transcript") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !isAnalyzing && savedApiKey.isNotBlank() && testContextInput.isNotBlank(),
                        onClick = {
                            isAnalyzing = true
                            aiErrorMsg = null
                            aiSummaryResult = null
                            scope.launch {
                                val result = GeminiCallAssistant.summarizeCall(
                                    apiKey = savedApiKey,
                                    language = selectedLanguage,
                                    callerName = "Screened Caller",
                                    phoneNumber = testCallerInput.trim(),
                                    callContext = testContextInput.trim()
                                )
                                isAnalyzing = false
                                result.onSuccess { summary ->
                                    aiSummaryResult = summary
                                    CallLogStore.record(
                                        ScreenedCall(
                                            number = testCallerInput.trim().ifBlank { "Unknown" },
                                            displayName = "AI Analyzed (${summary.riskLevel})",
                                            timestampMillis = System.currentTimeMillis(),
                                            action = if (summary.riskLevel == "HIGH") "BLOCKED" else "ALLOWED",
                                            note = "${summary.summary} → ${summary.suggestedAction}"
                                        )
                                    )
                                }.onFailure { err ->
                                    aiErrorMsg = err.message ?: "Failed to call Gemini API."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing...")
                        } else {
                            Text("Analyze with Gemini ($selectedLanguage)")
                        }
                    }

                    aiErrorMsg?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    aiSummaryResult?.let { res ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Risk: ${res.riskLevel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (res.riskLevel == "HIGH") {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(res.summary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Action: ${res.suggestedAction}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                if (hasOverlay) {
                                    TextButton(
                                        onClick = {
                                            CallOverlayService.show(
                                                context = context,
                                                number = testCallerInput.trim(),
                                                displayName = "AI Risk: ${res.riskLevel}",
                                                mode = CallOverlayService.MODE_POST_CALL,
                                                status = res.suggestedAction
                                            )
                                        }
                                    ) {
                                        Text("Preview as Post-Call Overlay")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun CallsTab(
    modifier: Modifier,
    recentCalls: List<ScreenedCall>,
    blockedNumbers: Set<String>
) {
    var blockInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Quick Blocklist (${blockedNumbers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = blockInput,
                            onValueChange = { blockInput = it },
                            label = { Text("Phone number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleaned = blockInput.trim()
                                if (cleaned.isNotEmpty()) {
                                    CallLogStore.toggleBlock(cleaned)
                                    blockInput = ""
                                }
                            }
                        ) {
                            Text("Add")
                        }
                    }
                    blockedNumbers.forEach { number ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(number, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { CallLogStore.toggleBlock(number) }) {
                                Icon(Icons.Default.Block, contentDescription = "Unblock")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Recent Screened Calls",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (recentCalls.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No screened calls yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(recentCalls) { call ->
                CallRow(call)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsTab(
    modifier: Modifier,
    savedApiKey: String,
    selectedLanguage: String
) {
    var apiKeyInput by remember { mutableStateOf(savedApiKey) }
    var apiKeySavedMsg by remember { mutableStateOf(false) }

    LaunchedEffect(savedApiKey) {
        if (apiKeyInput.isEmpty() && savedApiKey.isNotEmpty()) {
            apiKeyInput = savedApiKey
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "AI Language",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GeminiCallAssistant.supportedLanguages.forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { CallLogStore.saveAiLanguage(lang) },
                                label = { Text(lang) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Gemini API Key (Free Tier)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = {
                                apiKeyInput = it
                                apiKeySavedMsg = false
                            },
                            label = { Text("Paste key from AI Studio") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                CallLogStore.saveGeminiApiKey(apiKeyInput)
                                apiKeySavedMsg = true
                            }
                        ) {
                            Text("Save")
                        }
                    }
                    if (apiKeySavedMsg || savedApiKey.isNotEmpty()) {
                        Text(
                            text = if (apiKeySavedMsg) "API key saved on device." else "API key configured.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!granted) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun CallRow(call: ScreenedCall) {
    val timeText = remember(call.timestampMillis) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(call.timestampMillis))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (call.action == "BLOCKED") Icons.Default.Block else Icons.Default.Call,
                contentDescription = null,
                tint = if (call.action == "BLOCKED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (call.displayName.isNotBlank() && call.displayName != "Unknown Caller") {
                        call.displayName
                    } else {
                        call.number
                    },
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "${call.number} · $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (call.note.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        call.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Text(
                call.action,
                style = MaterialTheme.typography.labelMedium,
                color = if (call.action == "BLOCKED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun placeDirectCall(context: Context, rawPhone: String) {
    val uri = if (rawPhone.isNotBlank()) Uri.parse("tel:$rawPhone") else Uri.parse("tel:")
    val canDirectCall = rawPhone.isNotBlank() && hasPermission(context, Manifest.permission.CALL_PHONE)
    val intent = Intent(if (canDirectCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri)
    try {
        context.startActivity(intent)
        if (!canDirectCall && rawPhone.isNotBlank()) {
            Toast.makeText(
                context,
                "Grant Phone permission on Home tab for instant Auto-Call.",
                Toast.LENGTH_SHORT
            ).show()
        }
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to place call.", Toast.LENGTH_SHORT).show()
    }
}

private fun sendDirectSms(context: Context, rawPhone: String, message: String) {
    val canDirectSms = rawPhone.isNotBlank() &&
        message.isNotBlank() &&
        hasPermission(context, Manifest.permission.SEND_SMS)

    if (canDirectSms) {
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(rawPhone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(rawPhone, null, message, null, null)
            }
            Toast.makeText(context, "SMS sent to $rawPhone!", Toast.LENGTH_SHORT).show()
            return
        } catch (_: Exception) {
            // Fall through to SMS composer
        }
    }

    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("smsto:$rawPhone")
        putExtra("sms_body", message)
    }
    try {
        context.startActivity(smsIntent)
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open SMS app.", Toast.LENGTH_SHORT).show()
    }
}

private fun openWhatsAppMessage(context: Context, rawPhone: String, message: String) {
    val encodedMsg = URLEncoder.encode(message, "UTF-8")
    val digits = rawPhone.replace(Regex("[^0-9]"), "")
    val formatted = when {
        digits.startsWith("0") && digits.length == 11 -> "92${digits.drop(1)}"
        else -> digits
    }
    val uri = if (formatted.isNotBlank()) {
        Uri.parse("https://wa.me/$formatted?text=$encodedMsg")
    } else {
        Uri.parse("https://api.whatsapp.com/send?text=$encodedMsg")
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: Exception) {
        // WhatsApp not installed or no handler
    }
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        ?: return false
    val expected = ComponentName(context, WhatsAppNotificationListener::class.java).flattenToString()
    return flat.contains(expected)
}

private fun checkCallScreeningRole(context: Context): Boolean {
    val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
    return roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        true
    }
}
