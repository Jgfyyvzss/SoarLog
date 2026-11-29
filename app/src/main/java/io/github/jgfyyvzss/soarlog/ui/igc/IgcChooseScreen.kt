package io.github.jgfyyvzss.soarlog.ui.igc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jgfyyvzss.soarlog.R
import io.github.jgfyyvzss.soarlog.ui.appContainer
import kotlinx.coroutines.launch

/**
 * From IGC on the Home screen: Choose file opens the file picker, and the received IGC files are listed below it, so a
 * file already on the phone, for example a logger download whose flight form was closed, opens again without being
 * picked or downloaded. Tapping a file opens it in the logbook import; Remove from phone deletes it.
 */
@Composable
fun IgcChooseScreen() {
    val app = appContainer()
    val files by app.igcFiles.files.collectAsStateWithLifecycle()
    val pick = rememberIgcPicker()
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = pick, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.upload_choose_file)) }
        HorizontalDivider()
        Text(stringResource(R.string.upload_recent), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.igc_received_hint, LocalContext.current.packageName), style = MaterialTheme.typography.bodySmall)
        if (files.isEmpty()) Text(stringResource(R.string.igc_received_none))
        files.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable { app.igcImport.openStored(f.id) }.padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(f.name, style = MaterialTheme.typography.bodyLarge)
                    Text(fileSummary(f), style = MaterialTheme.typography.bodySmall)
                    Text("${logbookStatus(f)} · ${weglideStatus(f)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { scope.launch { app.igcFiles.remove(f.id) } }) { Text(stringResource(R.string.upload_remove)) }
            }
            HorizontalDivider()
        }
    }
}
