package com.prince.otprelay.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onRecipient: (String) -> Unit,
    onSenderDraft: (String) -> Unit,
    onAddSender: () -> Unit,
    onRemoveSender: (String) -> Unit,
    onDetection: (Boolean) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onHistory: () -> Unit,
    onMaxAmount: (String) -> Unit,
    onMaxSends: (String) -> Unit,
    onHoldUnknownAmount: (Boolean) -> Unit,
    /** Automatic sends in the last 24 hours; null while loading or unavailable. */
    autoSentInLast24h: Int?,
    permissionContent: @Composable () -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    var showPermissionDetails by remember { mutableStateOf(true) }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it) }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.message?.let {
                        Text(it, Modifier.widthIn(max = 552.dp).semantics {
                            liveRegion = LiveRegionMode.Polite
                        }, style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(onClick = onSave, enabled = state.editable,
                        modifier = Modifier.widthIn(max = 552.dp).fillMaxWidth()) {
                        if (state.saving) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (state.saving) "Saving…" else "Save forwarding settings")
                    }
                }
            }
        }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().imePadding()
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("OtpRelay", style = MaterialTheme.typography.headlineLarge)
                Text("Your OTPs, a simpler handoff.", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Configure once. Forward automatically.", style = MaterialTheme.typography.bodyMedium)
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Private by design", style = MaterialTheme.typography.titleMedium)
                        Text("Eligible OTPs go directly to your trusted number without a Send tap, unless a safety limit you set below holds one for manual review. Settings stay on this device.",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (state.loading) {
                    CircularProgressIndicator()
                    Text("Loading settings…")
                }
                if (state.loadFailed) OutlinedButton(onClick = onRetry) { Text("Retry loading") }
                ConfigurationCard("01", "Trusted recipient", "Where OTPs will be forwarded automatically") {
                    OutlinedTextField(
                        value = state.recipient, onValueChange = onRecipient,
                        modifier = Modifier.fillMaxWidth(), enabled = state.editable,
                        label = { Text("Phone number") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        isError = state.errors.recipient != null,
                        supportingText = { Text(state.errors.recipient ?: "Include + and the country code, or use 00. Leave empty only when detection is off.") }
                    )
                }
                ConfigurationCard("02", "Approved senders", "Only messages from your saved list are checked") {
                    Text("Enter an exact sender ID or short code. Letters are saved in uppercase; hyphens are preserved. Approval does not verify a sender’s identity.")
                    if (state.senders.isEmpty()) Text("No approved senders yet. Add one before enabling detection.")
                    state.senders.sorted().forEach { sender ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(sender, Modifier.weight(1f))
                                TextButton(onClick = { onRemoveSender(sender) }, enabled = state.editable,
                                    modifier = Modifier.semantics { contentDescription = "Remove $sender" }) { Text("Remove") }
                            }
                        }
                    }
                    state.errors.senders?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedTextField(
                        value = state.senderDraft, onValueChange = onSenderDraft,
                        modifier = Modifier.fillMaxWidth(), enabled = state.editable,
                        label = { Text("Sender ID or short code") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        isError = state.senderError != null,
                        supportingText = { Text(state.senderError ?: "For example, VM-HDFCBK or 567890. Changes take effect after Save.") }
                    )
                    OutlinedButton(onClick = onAddSender, enabled = state.editable && state.senderDraft.isNotBlank()) { Text("Add sender") }
                }
                ConfigurationCard("03", "Auto-send safety limits", "An OTP over a limit waits for you to send it manually") {
                    Text("Leave a field empty for no limit. A held OTP is never sent automatically: you get a review notification (or a popup while OtpRelay is open) and choose Send to Dad within two minutes.")
                    OutlinedTextField(
                        value = state.maxAmountDraft, onValueChange = onMaxAmount,
                        modifier = Modifier.fillMaxWidth(), enabled = state.editable,
                        label = { Text("Max amount to auto-send") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = state.errors.maxAmount != null,
                        supportingText = { Text(state.errors.maxAmount ?: "For example 5000. An OTP for a higher amount is held. Up to and including this amount is auto-sent.") }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ask me when the amount is not detected", Modifier.weight(1f))
                        Switch(checked = state.holdUnknownAmount, onCheckedChange = onHoldUnknownAmount, enabled = state.editable,
                            modifier = Modifier.semantics { contentDescription = "Ask me when the amount is not detected" })
                    }
                    Text("Applies only while a max amount is set. On: an OTP with no readable amount is held. Off: it is auto-sent as “amount : not provided”.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = state.maxSendsDraft, onValueChange = onMaxSends,
                        modifier = Modifier.fillMaxWidth(), enabled = state.editable,
                        label = { Text("Max auto-sends in 24 hours") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = state.errors.maxSends != null,
                        supportingText = { Text(state.errors.maxSends ?: "For example 10 or 20. Once reached, further OTPs are held until earlier sends are more than 24 hours old.") }
                    )
                    Text(when {
                        autoSentInLast24h == null -> "Auto-sent in the last 24 hours: unavailable."
                        state.savedMaxSends != null -> "Auto-sent in the last 24 hours: $autoSentInLast24h of ${state.savedMaxSends}."
                        else -> "Auto-sent in the last 24 hours: $autoSentInLast24h (no limit saved)."
                    }, style = MaterialTheme.typography.bodyMedium)
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-forward OTPs", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(checked = state.detectionEnabled, onCheckedChange = onDetection, enabled = state.editable,
                                modifier = Modifier.semantics { contentDescription = "Auto-forward OTPs" })
                        }
                        Text("After Save, newly delivered OTPs from approved senders are automatically sent to the trusted number above, even while the app is in the background, unless a saved safety limit holds one for manual review. Receiving and sending SMS permissions are required.")
                        Text("Carrier SMS charges may apply. Turn this off and save to stop future forwarding. Failed sends are not automatically retried.")
                    }
                }
                OutlinedButton(onClick = { showPermissionDetails = !showPermissionDetails },
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (showPermissionDetails) "Hide permissions & detection status" else "Permissions & detection status")
                }
                if (showPermissionDetails) permissionContent()
                HorizontalDivider()
                TextButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) {
                    Text("Open manual verification history")
                }
                Text("Changes apply only after you save.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ConfigurationCard(number: String, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                    Text(number, Modifier.padding(10.dp), style = MaterialTheme.typography.labelLarge)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}
