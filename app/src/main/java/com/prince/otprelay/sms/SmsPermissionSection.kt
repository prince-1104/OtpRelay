package com.prince.otprelay.sms

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun SmsPermissionSection(activity: Activity, status: DetectionStatus) {
    fun isGranted() = ContextCompat.checkSelfPermission(activity, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(isGranted()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var rationale by remember { mutableStateOf(ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECEIVE_SMS)) }
    var requestInProgress by rememberSaveable { mutableStateOf(false) }
    var settingsError by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = isGranted()
        requested = true
        requestInProgress = false
        rationale = ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECEIVE_SMS)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = isGranted()
                rationale = ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECEIVE_SMS)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Permission and detection status", style = MaterialTheme.typography.titleMedium)
            Text(if (granted) "Incoming SMS permission: granted." else "Incoming SMS permission: not granted. Detection cannot run.")
            Text("Allow Receive SMS to inspect newly delivered messages from approved senders when the saved detection switch is on. Inbox history and sent messages are never read.")
            if (!granted) {
                if (rationale) Text("SMS permission was denied. You can keep detection off, or allow it to inspect eligible incoming messages.")
                if (requested && !rationale) {
                    Text("Android is not offering another prompt. Permission may be restricted by your installer or device. You can check app settings; access is not guaranteed.")
                    OutlinedButton(onClick = {
                        try {
                            activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", activity.packageName, null)))
                        } catch (_: ActivityNotFoundException) { settingsError = true }
                    }) { Text("Open app settings") }
                } else {
                    OutlinedButton(onClick = {
                        requestInProgress = true
                        requested = true
                        launcher.launch(Manifest.permission.RECEIVE_SMS)
                    }, enabled = !requestInProgress) { Text("Allow incoming SMS") }
                }
                if (settingsError) Text("App settings could not be opened. Use your phone’s Settings app.")
            }
            Text("Android can withhold or delay OTP broadcasts, including for hours. Permission does not guarantee bank OTP access. OtpRelay cannot know that an undelivered message existed and will not report it as detected.")
            Text(when (status) {
                DetectionStatus.WAITING -> "No eligible OTP has been observed in this app process. A missing broadcast does not prove that no OTP arrived."
                DetectionStatus.LIKELY_OTP_OBSERVED -> "An approved, delivered SMS with likely OTP context was observed in this app process. Its body was discarded; automatic forwarding checks follow."
                DetectionStatus.AUTO_FORWARD_STARTED -> "An eligible OTP was submitted for automatic forwarding. Check the send result below."
                DetectionStatus.AUTO_FORWARD_BLOCKED -> "Automatic forwarding could not start. Check SMS sending permission, the default SIM and the send result below. No automatic retry."
                DetectionStatus.INVALID_BROADCAST -> "A malformed incoming SMS broadcast was ignored. No detection was reported for it."
                DetectionStatus.UNAPPROVED_SENDER -> "Last received SMS: sender not approved. Compare the complete sender ID in your SMS app with your saved list, including its prefix and hyphens."
                DetectionStatus.NO_MATCHING_CODE -> "Last approved SMS: no unambiguous six-digit OTP matched. The message may use unsupported wording or a different code length."
                DetectionStatus.STALE_MESSAGE -> "An old or uncertain-timestamp SMS was ignored. Android may delay OTP delivery; no candidate was created."
                DetectionStatus.PROCESSING_UNAVAILABLE -> "An incoming broadcast could not be processed. No detection was reported for it."
                DetectionStatus.HELD_OVER_AMOUNT -> "Last OTP held: its amount is above your saved max amount. Nothing was sent automatically. Open the review notification and tap Send to Dad within two minutes to send it."
                DetectionStatus.HELD_UNKNOWN_AMOUNT -> "Last OTP held: no amount could be read and you chose to be asked in that case. Nothing was sent automatically. Open the review notification and tap Send to Dad within two minutes to send it."
                DetectionStatus.HELD_DAILY_LIMIT -> "Last OTP held: your saved limit of automatic sends in 24 hours is reached, or the count could not be read. Nothing was sent automatically. Open the review notification and tap Send to Dad within two minutes to send it."
            })
            Text("Status is temporary and contains no SMS content. When saved auto-forwarding is enabled, eligible OTPs are sent to your trusted number without a review popup, except those held by a saved safety limit.")
            Text("Contacts, inbox history and sent-message history: no access requested.")
        }
    }
}
