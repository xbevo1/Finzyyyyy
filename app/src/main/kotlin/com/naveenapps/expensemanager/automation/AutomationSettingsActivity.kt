package com.naveenapps.expensemanager.automation

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.naveenapps.designsystem.theme.NaveenAppsTheme

@OptIn(ExperimentalMaterial3Api::class)
class AutomationSettingsActivity : AppCompatActivity() {
    private var listenerEnabled by mutableStateOf(false)
    private var trackingEnabled by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        trackingEnabled = AutomationPreferences(this).enabled
        refreshListenerState()
        setContent {
            NaveenAppsTheme(isDarkTheme = isSystemInDarkTheme()) {
                AutomationSettingsScreen(
                    listenerEnabled = listenerEnabled,
                    trackingEnabled = trackingEnabled,
                    onBack = ::finish,
                    onTrackingChange = {
                        trackingEnabled = it
                        AutomationPreferences(this).enabled = it
                    },
                    onOpenUnmatched = {
                        startActivity(Intent(this, UnmatchedNotificationsActivity::class.java))
                    },
                    onOpenAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshListenerState()
    }

    private fun refreshListenerState() {
        listenerEnabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutomationSettingsScreen(
    listenerEnabled: Boolean,
    trackingEnabled: Boolean,
    onBack: () -> Unit,
    onTrackingChange: (Boolean) -> Unit,
    onOpenUnmatched: () -> Unit,
    onOpenAccess: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Automatic tracking") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Capture transaction alerts", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Reads visible bank-app and messaging-app notifications only.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = trackingEnabled, onCheckedChange = onTrackingChange)
                    }
                    Text(
                        if (listenerEnabled) "Notification access is enabled." else "Notification access is not enabled.",
                        color = if (listenerEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = onOpenAccess, modifier = Modifier.fillMaxWidth()) {
                        Text(if (listenerEnabled) "Review notification access" else "Enable notification access")
                    }
                    TextButton(onClick = onOpenUnmatched, modifier = Modifier.fillMaxWidth()) {
                        Text("Review messages Finzy could not read")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Privacy", style = MaterialTheme.typography.titleMedium)
                    Text("No READ_SMS or RECEIVE_SMS permission is used.")
                    Text("Transactions, balances and the last digits of your account number are stored on this device only.")
                    Text("Messages about money that Finzy could not read are kept on this device until you dismiss them. One-time codes are never stored.")
                    Text("The app stays offline for transactions in your account's own currency.")
                    Text(
                        "For foreign currencies only, it requests a historical currency/date rate from cdn.jsdelivr.net. Merchant and transaction details are never sent.",
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
