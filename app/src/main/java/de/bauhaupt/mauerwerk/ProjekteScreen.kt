package de.bauhaupt.mauerwerk

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjekteScreen(
    onZurueckClick: () -> Unit,
    onOeffneProjekt: (BerechnungsProjekt) -> Unit,
    onBearbeiteProjekt: (BerechnungsProjekt) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = appLocale()

    var loeschProjekt by remember { mutableStateOf<BerechnungsProjekt?>(null) }
    var umbenennProjekt by remember { mutableStateOf<BerechnungsProjekt?>(null) }
    var neuerNameText by remember { mutableStateOf("") }
    var zeigeWiederherstellung by remember { mutableStateOf(false) }
    var kandidaten by remember { mutableStateOf<List<SicherungsKandidat>>(emptyList()) }
    var auswahl by remember { mutableStateOf<SicherungsKandidat?>(null) }
    var recoveryBestaetigung by remember { mutableStateOf<SicherungsKandidat?>(null) }
    var loeschBestaetigung by remember { mutableStateOf<SicherungsKandidat?>(null) }
    var operationLaeuft by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf<String?>(null) }
    var importVorschau by remember { mutableStateOf<BackupVorschau?>(null) }
    var ersetzenBestaetigung by remember { mutableStateOf(false) }

    fun sicherungenOeffnen() {
        scope.launch {
            operationLaeuft = true
            try {
                kandidaten = ProjektRepository.sicherungskandidaten(context)
                auswahl = null
                zeigeWiederherstellung = true
            } finally { operationLaeuft = false }
        }
    }

    val strDeleteError = stringResource(R.string.delete_error_toast)
    val strRenameError = stringResource(R.string.rename_error_toast)
    val strBackupExportDone = stringResource(R.string.backup_export_done)
    val strBackupFailed = stringResource(R.string.backup_failed)
    val strBackupInvalid = stringResource(R.string.backup_invalid)
    val strBackupImportDone = stringResource(R.string.backup_import_done)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                operationLaeuft = true
                try {
                    val json = ProjektRepository.backupJson(context)
                    val geschrieben = if (json == null) {
                        false
                    } else {
                        withContext(Dispatchers.IO) {
                            try {
                                context.contentResolver.openOutputStream(uri)?.use {
                                    it.write(json.toByteArray(Charsets.UTF_8))
                                    true
                                } ?: false
                            } catch (_: Exception) {
                                false
                            }
                        }
                    }
                    Toast.makeText(
                        context,
                        if (geschrieben) strBackupExportDone else strBackupFailed,
                        Toast.LENGTH_LONG
                    ).show()
                } finally { operationLaeuft = false }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                operationLaeuft = true
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)
                            ?.use { leseTextBegrenzt(it) }
                    }
                    val vorschau = if (text == null) null else ProjektRepository.backupVorschau(context, text)
                    if (text == null || vorschau == null) {
                        Toast.makeText(context, strBackupInvalid, Toast.LENGTH_LONG).show()
                    } else {
                        importText = text
                        importVorschau = vorschau
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, strBackupInvalid, Toast.LENGTH_LONG).show()
                } finally { operationLaeuft = false }
            }
        }
    }

    fun exportStarten() {
        val name = "MauerWerk_Backup_" +
            SimpleDateFormat("yyyyMMdd_HHmm", Locale.GERMANY).format(Date()) + ".json"
        exportLauncher.launch(name)
    }

    fun importAusfuehren(ersetzen: Boolean) {
        val text = importText ?: return
        scope.launch {
            operationLaeuft = true
            try {
                val ergebnis = ProjektRepository.importiereBackup(context, text, ersetzen)
                importText = null
                importVorschau = null
                ersetzenBestaetigung = false
                if (ergebnis.erfolgreich) {
                    Toast.makeText(
                        context,
                        String.format(locale, strBackupImportDone, ergebnis.importiert, ergebnis.uebersprungen),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(context, strBackupFailed, Toast.LENGTH_LONG).show()
                }
            } finally { operationLaeuft = false }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.projekte_title)) },
                actions = {
                    ZurueckTextAktion(onClick = onZurueckClick)
                }
            )
        }
    ) { paddingValues ->
        val loadError = ProjektRepository.loadError
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (loadError != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.load_error_banner),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            OutlinedButton(onClick = { sicherungenOeffnen() }, enabled = !operationLaeuft) {
                Text(stringResource(R.string.recovery_manage))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { exportStarten() },
                    enabled = !operationLaeuft && loadError == null && ProjektRepository.projekte.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.backup_export))
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    enabled = !operationLaeuft && loadError == null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.backup_import))
                }
            }
            if (operationLaeuft) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (ProjektRepository.projekte.isEmpty() && loadError == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.projekte_empty), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (ProjektRepository.projekte.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ProjektRepository.projekte) { projekt ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = projekt.name,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (projekt.ergebnisSnapshot == null) {
                                        Text(stringResource(R.string.project_snapshot_missing),
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                    val formatAbbr = when (projekt.eingabe.format) {
                                        SteinFormat.DF -> "DF"
                                        SteinFormat.NF -> "NF"
                                        SteinFormat.ZWEI_DF -> "2DF"
                                        SteinFormat.DREI_DF -> "3DF"
                                        SteinFormat.VIER_DF -> "4DF"
                                        SteinFormat.FUENF_DF -> "5DF"
                                    }
                                    Text(
                                        text = "${projekt.datum} | ${String.format(locale, "%.1f", projekt.eingabe.wandstaerkeMm / 10.0)} cm | $formatAbbr",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Button(
                                        onClick = { onOeffneProjekt(projekt) },
                                        enabled = projekt.ergebnisSnapshot != null,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Text(stringResource(R.string.open), fontSize = 12.sp)
                                    }

                                    var menuExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(
                                            onClick = { menuExpanded = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MoreVert,
                                                contentDescription = stringResource(R.string.more_options)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.edit)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onBearbeiteProjekt(projekt)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.rename)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    umbenennProjekt = projekt
                                                    neuerNameText = projekt.name
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                                                onClick = {
                                                    menuExpanded = false
                                                    loeschProjekt = projekt
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (zeigeWiederherstellung && recoveryBestaetigung == null && loeschBestaetigung == null) {
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) zeigeWiederherstellung = false },
            title = { Text(stringResource(R.string.recovery_manage)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.recovery_choose))
                    if (kandidaten.isEmpty()) Text(stringResource(R.string.recovery_empty))
                    LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(kandidaten, key = { it.id }) { kandidat ->
                            Row(Modifier.fillMaxWidth().clickable { auswahl = kandidat }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = auswahl?.id == kandidat.id, onClick = { auswahl = kandidat })
                                Column(Modifier.weight(1f)) {
                                    Text(kandidat.id, style = MaterialTheme.typography.bodySmall)
                                    Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(kandidat.zeit)) + " · ${kandidat.groesse} B", style = MaterialTheme.typography.bodySmall)
                                    Text(if (kandidat.anzahlProjekte == null) stringResource(R.string.recovery_unreadable)
                                        else stringResource(R.string.recovery_counts, kandidat.anzahlProjekte, kandidat.ungueltigeSnapshots ?: 0),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { loeschBestaetigung = auswahl },
                        enabled = !operationLaeuft && auswahl?.id?.startsWith("mauerwerk_recovery/") == true) {
                        Text(stringResource(R.string.delete))
                    }
                    Button(onClick = { recoveryBestaetigung = auswahl },
                        enabled = !operationLaeuft && auswahl?.anzahlProjekte != null) {
                        Text(stringResource(R.string.recovery_action))
                    }
                }
            },
            dismissButton = { TextButton(onClick = { zeigeWiederherstellung = false }, enabled = !operationLaeuft) { Text(stringResource(R.string.cancel)) } }
        )
    }
    recoveryBestaetigung?.let { kandidat ->
        val erfolgreich = stringResource(R.string.recovery_success)
        val fehlgeschlagen = stringResource(R.string.recovery_failed)
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) recoveryBestaetigung = null },
            title = { Text(stringResource(R.string.recovery_action)) },
            text = { Text(stringResource(R.string.recovery_selected_confirm, kandidat.id)) },
            confirmButton = { Button(enabled = !operationLaeuft, onClick = {
                scope.launch {
                    operationLaeuft = true
                    try {
                        val ok = ProjektRepository.stelleSicherungWiederHer(context, kandidat)
                        recoveryBestaetigung = null
                        zeigeWiederherstellung = false
                        Toast.makeText(context, if (ok) erfolgreich else fehlgeschlagen, Toast.LENGTH_LONG).show()
                    } finally { operationLaeuft = false }
                }
            }) { Text(stringResource(R.string.recovery_action)) } },
            dismissButton = { TextButton(enabled = !operationLaeuft, onClick = { recoveryBestaetigung = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    loeschBestaetigung?.let { kandidat ->
        val deleteError = stringResource(R.string.recovery_delete_failed)
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) loeschBestaetigung = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.recovery_delete_confirm, kandidat.id)) },
            confirmButton = { Button(enabled = !operationLaeuft, onClick = {
                scope.launch {
                    operationLaeuft = true
                    try {
                        val ok = ProjektRepository.loescheArchivkopie(context, kandidat)
                        kandidaten = ProjektRepository.sicherungskandidaten(context)
                        auswahl = null
                        loeschBestaetigung = null
                        if (!ok) Toast.makeText(context, deleteError, Toast.LENGTH_LONG).show()
                    } finally { operationLaeuft = false }
                }
            }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(enabled = !operationLaeuft, onClick = { loeschBestaetigung = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (importVorschau != null && importText != null && !ersetzenBestaetigung) {
        val vorschau = importVorschau!!
        AlertDialog(
            onDismissRequest = {
                if (!operationLaeuft) {
                    importText = null
                    importVorschau = null
                }
            },
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_import_summary,
                        vorschau.gesamt,
                        vorschau.neueProjekte,
                        vorschau.bereitsVorhanden
                    )
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = { ersetzenBestaetigung = true },
                        enabled = !operationLaeuft
                    ) {
                        Text(
                            stringResource(R.string.backup_import_replace),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = { importAusfuehren(false) },
                        enabled = !operationLaeuft
                    ) {
                        Text(stringResource(R.string.backup_import_merge))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        importText = null
                        importVorschau = null
                    },
                    enabled = !operationLaeuft
                ) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (ersetzenBestaetigung && importText != null) {
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) ersetzenBestaetigung = false },
            title = { Text(stringResource(R.string.backup_import_replace)) },
            text = { Text(stringResource(R.string.backup_import_replace_msg)) },
            confirmButton = {
                Button(
                    onClick = { importAusfuehren(true) },
                    enabled = !operationLaeuft,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.backup_import_replace))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { ersetzenBestaetigung = false },
                    enabled = !operationLaeuft
                ) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    loeschProjekt?.let { projekt ->
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) loeschProjekt = null },
            title = { Text(stringResource(R.string.delete_projekt_title)) },
            text = { Text(stringResource(R.string.delete_projekt_msg, projekt.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        operationLaeuft = true
                        scope.launch {
                            try {
                                val res = ProjektRepository.loescheProjekt(context, projekt)
                                if (res == SaveResult.SUCCESS) loeschProjekt = null
                                else Toast.makeText(context, strDeleteError, Toast.LENGTH_SHORT).show()
                            } finally { operationLaeuft = false }
                        }
                    },
                    enabled = !operationLaeuft,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { loeschProjekt = null }, enabled = !operationLaeuft) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    umbenennProjekt?.let { projekt ->
        AlertDialog(
            onDismissRequest = { if (!operationLaeuft) umbenennProjekt = null },
            title = { Text(stringResource(R.string.rename_projekt_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.rename_projekt_msg))
                    OutlinedTextField(
                        value = neuerNameText,
                        onValueChange = { neuerNameText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        operationLaeuft = true
                        val name = neuerNameText
                        scope.launch {
                            try {
                                val res = ProjektRepository.benenneProjektUm(context, projekt.id, name)
                                if (res == SaveResult.SUCCESS) umbenennProjekt = null
                                else Toast.makeText(context, strRenameError, Toast.LENGTH_SHORT).show()
                            } finally { operationLaeuft = false }
                        }
                    },
                    enabled = neuerNameText.isNotBlank() && !operationLaeuft
                ) {
                    Text(stringResource(R.string.rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { umbenennProjekt = null }, enabled = !operationLaeuft) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/** Liest eine Backup-Datei streamend mit Groessenlimit (10 MB), statt sie komplett zu laden. */
private fun leseTextBegrenzt(input: InputStream, maxBytes: Int = 10_000_000): String {
    val ausgabe = java.io.ByteArrayOutputStream()
    val puffer = ByteArray(8192)
    var gesamt = 0
    while (true) {
        val gelesen = input.read(puffer)
        if (gelesen < 0) break
        gesamt += gelesen
        require(gesamt <= maxBytes) { "Backup zu gross" }
        ausgabe.write(puffer, 0, gelesen)
    }
    return ausgabe.toByteArray().toString(Charsets.UTF_8)
}
