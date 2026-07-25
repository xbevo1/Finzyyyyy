package com.naveenapps.expensemanager.automation

import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.lifecycle.lifecycleScope
import com.naveenapps.designsystem.theme.NaveenAppsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.util.Locale

private sealed class ImportUiState {
    data object Empty : ImportUiState()
    data object Loading : ImportUiState()
    data class Ready(val statement: ParsedStatement, val fileName: String) : ImportUiState()
    data class Importing(val statement: ParsedStatement, val fileName: String) : ImportUiState()
    data class Done(val result: StatementImportResult) : ImportUiState()
    data class Error(val message: String) : ImportUiState()
}

@OptIn(ExperimentalMaterial3Api::class)
class BankStatementImportActivity : AppCompatActivity() {
    private var state by mutableStateOf<ImportUiState>(ImportUiState.Empty)

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadStatement(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NaveenAppsTheme(isDarkTheme = isSystemInDarkTheme()) {
                BankStatementImportScreen(
                    state = state,
                    onBack = ::finish,
                    onChooseFile = { filePicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain")) },
                    onImport = { ready -> importStatement(ready.statement, ready.fileName) },
                )
            }
        }
    }

    private fun loadStatement(uri: Uri) {
        state = ImportUiState.Loading
        lifecycleScope.launch {
            state = runCatching {
                val parsed = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        AdcbCsvParser.parse(InputStreamReader(stream, Charsets.UTF_8))
                    } ?: error("The selected file could not be opened.")
                }
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "ADCB statement.csv"
                ImportUiState.Ready(parsed, fileName)
            }.getOrElse { ImportUiState.Error(it.message ?: "The CSV could not be read.") }
        }
    }

    private fun importStatement(statement: ParsedStatement, fileName: String) {
        state = ImportUiState.Importing(statement, fileName)
        lifecycleScope.launch {
            state = runCatching {
                val result = withContext(Dispatchers.IO) {
                    BankStatementImporter(this@BankStatementImportActivity).import(statement)
                }
                ImportUiState.Done(result)
            }.getOrElse { ImportUiState.Error(it.message ?: "The import failed.") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BankStatementImportScreen(
    state: ImportUiState,
    onBack: () -> Unit,
    onChooseFile: () -> Unit,
    onImport: (ImportUiState.Ready) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import ADCB statement") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Local import", style = MaterialTheme.typography.titleMedium)
                    Text("The CSV is read only on this phone. It is not uploaded or sent anywhere.")
                    Text("Supported columns: Posting Date, Reference No, Description, Debit Amount, Credit Amount and Balance.")
                }
            }

            when (state) {
                ImportUiState.Empty -> {
                    Button(onClick = onChooseFile, modifier = Modifier.fillMaxWidth()) { Text("Choose CSV statement") }
                }
                ImportUiState.Loading -> LoadingRow("Reading statement…")
                is ImportUiState.Ready -> {
                    StatementPreview(state)
                    Button(onClick = { onImport(state) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Import ${state.statement.rows.size} transactions")
                    }
                    TextButton(onClick = onChooseFile, modifier = Modifier.fillMaxWidth()) { Text("Choose another file") }
                }
                is ImportUiState.Importing -> LoadingRow("Importing ${state.statement.rows.size} transactions…")
                is ImportUiState.Done -> ImportResultView(state.result, onChooseFile)
                is ImportUiState.Error -> {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            state.message,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(onClick = onChooseFile, modifier = Modifier.fillMaxWidth()) { Text("Choose another CSV") }
                }
            }
        }
    }
}

@Composable
private fun StatementPreview(state: ImportUiState.Ready) {
    val statement = state.statement
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(state.fileName, style = MaterialTheme.typography.titleMedium)
            Text("Detected ${statement.rows.size} transactions")
            Text("Currency: ${statement.currencyCode}")
            statement.openingBalance?.let { Text("Opening balance: AED ${money(it)}") }
            statement.closingBalance?.let { Text("Closing balance: AED ${money(it)}") }
            Text("Debit rows become expenses. Credit rows become income. Salary and refunds are recognized separately.")
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator()
        Text(text)
    }
}

@Composable
private fun ImportResultView(result: StatementImportResult, onChooseFile: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Import complete", style = MaterialTheme.typography.titleMedium)
            Text("Imported: ${result.imported}")
            Text("Duplicates skipped: ${result.skippedDuplicates}")
            Text("Failed: ${result.failed}")
            Text("Account: ${result.accountName}")
            if (result.openingBalanceApplied) Text("The statement opening balance was applied before importing.")
            result.expectedClosingBalance?.let { expected ->
                Text("Statement closing balance: AED ${money(expected)}")
            }
            result.calculatedClosingBalance?.let { calculated ->
                Text("App account balance: AED ${money(calculated)}")
            }
        }
    }
    TextButton(onClick = onChooseFile, modifier = Modifier.fillMaxWidth()) { Text("Import another statement") }
}

private fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)
