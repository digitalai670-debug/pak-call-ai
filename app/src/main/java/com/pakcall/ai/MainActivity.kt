package com.pakcall.ai

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.material.icons.filled.Security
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
import com.pakcall.ai.ai.GeminiCallAssistant
import com.pakcall.ai.call.CallOverlayService
import com.pakcall.ai.data.CallLogStore
import com.pakcall.ai.data.ScreenedCall
import com.pakcall.ai.ui.theme.PakCallAITheme
import kotlinx.coroutines.launch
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
                    PakCallHomeScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PakCallHomeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasScreeningRole by remember { mutableStateOf(checkCallScreeningRole(context)) }
    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasPhonePerm by remember { mutableStateOf(hasPermission(context, Manifest.permission.READ_PHONE_STATE)) }
    var hasContactsPerm by remember { mutableStateOf(hasPermission(context, Manifest.permission.READ_CONTACTS)) }
    var hasNotificationsPerm by remember { mutableStateOf(hasNotificationPermission(context)) }
    var blockInput by remember { mutableStateOf("") }

    val recentCalls by CallLogStore.recentCalls.collectAsState()
    val blockedNumbers by CallLogStore.blockedNumbers.collectAsState()
    val savedApiKey by CallLogStore.geminiApiKey.collectAsState()
    val selectedLanguage by CallLogStore.aiLanguage.collectAsState()

    var apiKeyInput by remember { mutableStateOf("") }
    var apiKeySavedMsg by remember { mutableStateOf(false) }
    var testCallerInput by remember { mutableStateOf("+92 300 1234567") }
    var testContextInput by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var aiSummaryResult by remember { mutableStateOf<AiCallSummary?>(null) }
    var aiErrorMsg by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(savedApiKey) {
        if (apiKeyInput.isEmpty() && savedApiKey.isNotEmpty()) {
            apiKeyInput = savedApiKey
        }
    }

    fun refreshStatus() {
        hasScreeningRole = checkCallScreeningRole(context)
        hasOverlay = Settings.canDrawOverlays(context)
        hasPhonePerm = hasPermission(context, Manifest.permission.READ_PHONE_STATE)
        hasContactsPerm = hasPermission(context, Manifest.permission.READ_CONTACTS)
        hasNotificationsPerm = hasNotificationPermission(context)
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
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            item {
                val allReady = hasScreeningRole && hasOverlay && hasPhonePerm && hasNotificationsPerm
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
                            Button(
                                onClick = {
                                    CallOverlayService.show(
                                        context = context,
                                        number = "+92 300 1234567",
                                        displayName = "Ali (Demo Caller)",
                                        mode = CallOverlayService.MODE_CALLER_ID,
                                        status = "Screened · Allowed"
                                    )
                                }
                            ) {
                                Text("Test Caller ID Overlay")
                            }
                        }
                    }
                }
            }

            item {
                PermissionCard(
                    title = "Call Screening Role",
                    description = "Lets PakCall AI inspect incoming calls.",
                    granted = hasScreeningRole,
                    actionLabel = "Set Default",
                    onAction = {
                        val roleManager = context.getSystemService(RoleManager::class.java)
                        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                            roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                        }
                    }
                )
            }

            item {
                PermissionCard(
                    title = "Overlay Window",
                    description = "Shows Caller ID and post-call summary cards.",
                    granted = hasOverlay,
                    actionLabel = "Allow",
                    onAction = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }
                )
            }

            item {
                val corePermsGranted = hasPhonePerm && hasContactsPerm && hasNotificationsPerm
                PermissionCard(
                    title = "Phone, Contacts & Notifications",
                    description = "Identify callers and alert you on screened calls.",
                    granted = corePermsGranted,
                    actionLabel = "Grant",
                    onAction = {
                        val list = mutableListOf(
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CONTACTS
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            list.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permsLauncher.launch(list.toTypedArray())
                    }
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Gemini AI Summary (Free Tier)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GeminiCallAssistant.supportedLanguages.forEach { lang ->
                                FilterChip(
                                    selected = selectedLanguage == lang,
                                    onClick = { CallLogStore.saveAiLanguage(lang) },
                                    label = { Text(lang) }
                                )
                            }
                        }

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
                                label = { Text("Gemini API Key") },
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
                            label = { Text("Call note / transcript (e.g. bank OTP scam, delivery)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            enabled = !isAnalyzing && savedApiKey.isNotBlank() && testContextInput.isNotBlank(),
                            onClick = {
                                isAnalyzing = true
                                aiErrorMsg = null
                                aiSummaryResult = null
                                coroutineScope.launch {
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Analyzing...")
                            } else {
                                Text("Analyze with Gemini ($selectedLanguage)")
                            }
                        }

                        aiErrorMsg?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        aiSummaryResult?.let { res ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Risk: ${res.riskLevel}",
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
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (recentCalls.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No screened calls yet. Once set as Call Screening app, incoming calls will appear here.",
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

            item { Spacer(Modifier.height(24.dp)) }
        }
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
