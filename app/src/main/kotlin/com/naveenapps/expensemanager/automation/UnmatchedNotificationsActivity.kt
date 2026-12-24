package com.naveenapps.expensemanager.automation

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.naveenapps.designsystem.theme.NaveenAppsTheme
import com.naveenapps.expensemanager.core.banking.BankParsers
import com.naveenapps.expensemanager.core.common.utils.toCompleteDateWithDate
import com.naveenapps.expensemanager.core.common.utils.toTimeAndMinutes
import com.naveenapps.expensemanager.core.model.UnmatchedNotification
import com.naveenapps.expensemanager.core.repository.BankCaptureRepository
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** Messages about money that no parser could read, so nothing is lost silently. */
class UnmatchedNotificationsActivity : AppCompatActivity() {
    private val captures: BankCaptureRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val messages by captures.getUnmatched().collectAsStateWithLifecycle(initialValue = null)
            NaveenAppsTheme(isDarkTheme = isSystemInDarkTheme()) {
                UnmatchedScreen(
                    messages = messages,
                    onBack = ::finish,
                    onDismiss = { lifecycleScope.launch { captures.dismissUnmatched(it.id) } },
                    onDismissAll = { lifecycleScope.launch { captures.dismissAllUnmatched() } },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnmatchedScreen(
    messages: List<UnmatchedNotification>?,
    onBack: () -> Unit,
    onDismiss: (UnmatchedNotification) -> Unit,
    onDismissAll: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Messages to review") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
                actions = {
                    if (!messages.isNullOrEmpty()) TextButton(onClick = onDismissAll) { Text("Dismiss all") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    when {
                        messages == null -> ""
                        messages.isEmpty() -> "Nothing to review."
                        else -> "Finzy could not read these messages, so they are not in your transactions. " +
                            "Add any that matter by hand, then dismiss them."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(messages.orEmpty(), key = { it.id }) { message ->
                Card(modifier = Modifier.fillMaxWidth().animateItem()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            BankParsers.find(message.bankId)?.displayName ?: message.sender ?: "Unknown sender",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "${message.postedAt.toCompleteDateWithDate()} ${message.postedAt.toTimeAndMinutes()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(message.text, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onDismiss(message) }) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}
