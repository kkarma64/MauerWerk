package de.bauhaupt.mauerwerk

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.FileOutputStream
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun appLocale(): Locale {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return if (Build.VERSION.SDK_INT >= 24) config.locales[0] else {
        @Suppress("DEPRECATION")
        config.locale
    }
}

@Composable
fun formatiereCm(wert: Double): String = String.format(appLocale(), "%.2f cm", wert / 10.0)

@Composable
fun formatiereCm1(wert: Double): String = String.format(appLocale(), "%.1f cm", wert / 10.0)

fun teileDatei(context: Context, file: File, mimeType: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

fun teileDateien(context: Context, files: List<File>, titleShare: String) {
    if (files.isEmpty()) return
    if (files.size == 1) {
        val file = files[0]
        val mimeType = when {
            file.name.endsWith(".pdf") -> "application/pdf"
            file.name.endsWith(".svg") -> "image/svg+xml"
            else -> "text/csv"
        }
        teileDatei(context, file, mimeType, "MauerWerk Export")
    } else {
        val uris = files.map { file ->
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, titleShare))
    }
}

@SuppressLint("LocalContextGetResource")
suspend fun speichereDateienLokal(
    context: Context,
    files: List<File>,
    generationFailed: List<String>,
    successMsgFmt: (String) -> String,
    partialMsgFmt: (String, String) -> String,
    errorMsgFmt: (String) -> String
) {
    val successful = mutableListOf<String>()
    val cleanupWarnings = mutableListOf<String>()
    val failed = mutableListOf<String>().apply { addAll(generationFailed) }

    if (files.isEmpty() && failed.isNotEmpty()) {
        Toast.makeText(context, errorMsgFmt(failed.joinToString(", ")), Toast.LENGTH_LONG).show()
        return
    }
    if (files.isEmpty()) return

    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/MauerWerk"
            speichereDateienLokalMediaStore(context, files, relativePath, successful, failed)
        } else {
            val documentsDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "MauerWerk")
            speichereDateienLokalLegacy(documentsDir, files, successful, failed, cleanupWarnings)
        }
    }

    val toastMsg = when {
        successful.isNotEmpty() && failed.isEmpty() -> successMsgFmt(successful.joinToString(", "))
        successful.isNotEmpty() && failed.isNotEmpty() -> partialMsgFmt(successful.joinToString(", "), failed.joinToString(", "))
        else -> errorMsgFmt(failed.joinToString(", "))
    }
    Toast.makeText(context, toastMsg, Toast.LENGTH_LONG).show()
    if (cleanupWarnings.isNotEmpty()) {
        Toast.makeText(context, context.getString(R.string.export_cleanup_warning) + "\n" + cleanupWarnings.joinToString(", "), Toast.LENGTH_LONG).show()
    }
}

fun speichereDateienLokalMediaStore(
    context: Context,
    files: List<File>,
    relativePath: String,
    successful: MutableList<String>,
    failed: MutableList<String>,
    onUriInserted: ((Uri) -> Unit)? = null
) {
    val resolver = context.contentResolver
    val collectionUri = MediaStore.Files.getContentUri("external")
    val cleanupWarnings = mutableListOf<String>()

    files.forEach { file ->
        var uri: Uri? = null
        try {
            if (!file.exists()) {
                throw RuntimeException("Source file does not exist: ${file.name}")
            }
            var targetName = file.name
            val baseName = targetName.substringBeforeLast(".")
            var extension = targetName.substringAfterLast(".", "")
            if (extension.isNotEmpty()) extension = ".$extension"
            var counter = 1

            val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
            while (true) {
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                val selectionArgs = arrayOf("$relativePath/", targetName)
                val exists = try {
                    val cursor = resolver.query(collectionUri, projection, selection, selectionArgs, null)
                    cursor?.use { it.moveToFirst() } ?: throw RuntimeException("Cursor null or query failed")
                } catch (e: Exception) {
                    throw RuntimeException("Query failed for conflict check: ${e.localizedMessage}", e)
                }
                if (!exists) break
                targetName = "$baseName ($counter)$extension"
                counter++
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                put(MediaStore.MediaColumns.MIME_TYPE, when {
                    targetName.endsWith(".pdf", true) -> "application/pdf"
                    targetName.endsWith(".csv", true) -> "text/csv"
                    targetName.endsWith(".svg", true) -> "image/svg+xml"
                    else -> "application/octet-stream"
                })
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            uri = resolver.insert(collectionUri, values)
            if (uri == null) throw RuntimeException("Insert URI null")
            onUriInserted?.invoke(uri)

            resolver.openFileDescriptor(uri, "w")?.use { pfd ->
                ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { outputStream ->
                    file.inputStream().use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
            } ?: throw RuntimeException("FileDescriptor null")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            val updateRows = resolver.update(uri, values, null, null)
            if (updateRows <= 0) {
                throw RuntimeException("Update IS_PENDING failed")
            }

            var assignedName: String? = null
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    assignedName = cursor.getString(0)
                }
            }
            if (assignedName.isNullOrBlank()) {
                throw RuntimeException("Assigned name not queryable")
            }
            successful.add(assignedName)
        } catch (e: Exception) {
            if (uri != null) {
                try {
                    val deleted = resolver.delete(uri, null, null)
                    if (deleted <= 0) {
                        cleanupWarnings.add(context.getString(R.string.export_cleanup_warning))
                    }
                } catch (_: Exception) {
                    cleanupWarnings.add(context.getString(R.string.export_cleanup_warning))
                }
            }
            failed.add(file.name)
            e.printStackTrace()
        }
    }

    if (cleanupWarnings.isNotEmpty()) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(context, cleanupWarnings.distinct().joinToString("\n"), Toast.LENGTH_LONG).show()
        }
    }
}

fun speichereDateienLokalLegacy(
    targetDir: File,
    files: List<File>,
    successful: MutableList<String>,
    failed: MutableList<String>,
    cleanupWarnings: MutableList<String> = mutableListOf()
) {
    if (!targetDir.exists()) targetDir.mkdirs()

    files.forEach { file ->
        var neuErstellteDatei: File? = null
        var dateiIdentitaet: Pair<Long, Long>? = null
        try {
            if (!file.exists()) {
                throw java.io.FileNotFoundException("Source file does not exist: ${file.name}")
            }
            val targetName = file.name
            val baseName = targetName.substringBeforeLast(".")
            var extension = targetName.substringAfterLast(".", "")
            if (extension.isNotEmpty()) extension = ".$extension"
            var counter = 1

            var destFile = File(targetDir, targetName)
            while (true) {
                try {
                    val fd = Os.open(
                        destFile.absolutePath,
                        OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_WRONLY,
                        420
                    )
                    neuErstellteDatei = destFile
                    FileOutputStream(fd).use { output ->
                        val stat = Os.fstat(fd)
                        dateiIdentitaet = stat.st_dev to stat.st_ino
                        file.inputStream().use { input ->
                            input.copyTo(output)
                        }
                    }
                    successful.add(destFile.name)
                    break
                } catch (e: android.system.ErrnoException) {
                    if (e.errno == OsConstants.EEXIST) {
                        destFile = File(targetDir, "$baseName ($counter)$extension")
                        counter++
                    } else {
                        throw e
                    }
                }
            }
        } catch (e: Exception) {
            // Nur die per O_EXCL angelegte Datei gehört diesem Kopiervorgang.
            neuErstellteDatei?.let { datei ->
                val entfernt = runCatching {
                    if (!datei.exists()) true else {
                        // Vor dem Löschen prüfen, ob der Pfad noch auf die exklusiv
                        // angelegte Datei zeigt (Schutz gegen Ersetzen des Pfades).
                        val stat = Os.lstat(datei.absolutePath)
                        dateiIdentitaet != null && dateiIdentitaet == (stat.st_dev to stat.st_ino) && datei.delete()
                    }
                }.getOrDefault(false)
                if (!entfernt) cleanupWarnings.add(datei.name)
            }
            failed.add(file.name)
            e.printStackTrace()
        }
    }
}

// Kombi-Auswahl (Phase 3b): Jede Datei ist unabhaengig waehlbar, z. B.
// PDF + SVG + XLSX in einem Durchgang. Reihenfolge: Bericht, Zeichnung, Daten.
private fun exportDateienErzeugen(context: Context, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis,
    pdf: Boolean, svg: Boolean, png: Boolean, xlsx: Boolean, csv: Boolean,
    projektName: String?): Pair<List<File>, List<String>> {
    val files = mutableListOf<File>()
    val failed = mutableListOf<String>()
    fun erzeugen(name: String, action: () -> File) {
        try { files.add(action()) } catch (_: Exception) { failed.add(name) }
    }
    if (pdf) erzeugen("MauerWerk_Report.pdf") { MauerWerkExporter.generierePdf(context, eingabe, ergebnis, projektName = projektName) }
    if (svg) erzeugen("MauerWerk_Skizze.svg") {
        val text = MauerWerkExporter.generiereSvgSkizze(eingabe, ergebnis, context)
        val datei = ExportDateien.neueDatei(context, "MauerWerk_Skizze.svg")
        try { datei.writeText(text); datei } catch (e: Exception) { datei.delete(); throw e }
    }
    if (png) erzeugen("MauerWerk_Skizze.png") { MauerWerkExporter.generierePng(context, eingabe, ergebnis) }
    if (xlsx) erzeugen("MauerWerk_Daten.xlsx") { MauerWerkExporter.generiereXlsx(context, eingabe, ergebnis) }
    if (csv) erzeugen("MauerWerk_Schichtliste.csv") {
        val text = MauerWerkExporter.generiereCsv(eingabe, ergebnis)
        val datei = ExportDateien.neueDatei(context, "MauerWerk_Schichtliste.csv")
        try { datei.writeText(text, Charsets.UTF_8); datei } catch (e: Exception) { datei.delete(); throw e }
    }
    return files to failed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErgebnisScreen(
    eingabe: BerechnungsEingabe,
    ergebnisSnapshot: BerechnungsErgebnis? = null,
    onSchnittPositionChange: (SchnittPosition) -> Unit = {},
    bearbeitetesProjektId: String? = null,
    projektName: String? = null,
    onZurueckClick: () -> Unit,
    onNeueBerechnungClick: () -> Unit
) {
    val context = LocalContext.current
    val locale = appLocale()
    val exportScope = rememberCoroutineScope()
    var exportLaeuft by remember { mutableStateOf(false) }
    var aktuelleSchnittPosition by rememberSaveable { mutableStateOf(eingabe.schnittPosition) }
    var zeigeExportDialog by rememberSaveable { mutableStateOf(false) }
    
    val ausgang = remember(eingabe, ergebnisSnapshot, aktuelleSchnittPosition) {
        if (ergebnisSnapshot != null) SchichtBerechnung.pruefeSnapshot(eingabe, ergebnisSnapshot)
        else SchichtBerechnung.pruefeUndBerechne(eingabe.copy(schnittPosition = aktuelleSchnittPosition))
    }
    if (ausgang is BerechnungsAusgang.Fehler) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(title = { Text(stringResource(R.string.ergebnis_title)) },
                    actions = {
                        ZurueckTextAktion(onClick = onZurueckClick)
                    })
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(berechnungsFehlerText(ausgang.grund), color = MaterialTheme.colorScheme.error)
                Button(onClick = onZurueckClick) { Text(stringResource(R.string.back)) }
            }
        }
        return
    }
    val ergebnis = (ausgang as BerechnungsAusgang.Erfolg).ergebnis
    val effektiveSchnittPosition = if (ergebnisSnapshot != null)
        ergebnis.schnittPosition ?: eingabe.schnittPosition else aktuelleSchnittPosition
    val aktuelleEingabe = eingabe.copy(schnittPosition = effektiveSchnittPosition)
    
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var zeigeSpeichernDialog by rememberSaveable { mutableStateOf(false) }
    var projektNameText by rememberSaveable { mutableStateOf("") }
    var reportProjektName by rememberSaveable(projektName) { mutableStateOf(projektName) }
    var projektSpeichernLaeuft by remember { mutableStateOf(false) }

    var pendingFilePathsToSave by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var pendingGenerationFailed by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val permissionDeniedText = stringResource(R.string.export_permission_denied)

    val successMsgPattern = stringResource(R.string.export_success_msg)
    val partialMsgPattern = stringResource(R.string.export_partial_success_msg)
    val errorMsgPattern = stringResource(R.string.export_error_msg)
    val successMsgFmt: (String) -> String = { names -> String.format(successMsgPattern, names) }
    val partialMsgFmt: (String, String) -> String = { succ, fail -> String.format(partialMsgPattern, succ, fail) }
    val errorMsgFmt: (String) -> String = { names -> String.format(errorMsgPattern, names) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val paths = pendingFilePathsToSave
            if (paths != null) {
                val files = paths.map { File(it) }
                val failed = pendingGenerationFailed ?: emptyList()
                exportScope.launch { speichereDateienLokal(context, files, failed, successMsgFmt, partialMsgFmt, errorMsgFmt) }
            } else {
                Toast.makeText(context, errorMsgFmt("Export"), Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, permissionDeniedText, Toast.LENGTH_LONG).show()
        }
        pendingFilePathsToSave = null
        pendingGenerationFailed = null
    }

    val strHoehenartOeffnung = stringResource(R.string.oeffnungsmass_title)
    val strHoehenartBruestung = stringResource(R.string.bruestungsmass_title)
    val strShareMultiple = stringResource(R.string.toast_share_multiple)
    val strSuccessDownloads = stringResource(R.string.toast_saved_downloads)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ergebnis_title)) },
                actions = {
                    ZurueckTextAktion(onClick = onZurueckClick)
                    IconButton(onClick = { zeigeExportDialog = true }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.export_label))
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.tab_overview), softWrap = false, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.tab_layer_list), softWrap = false, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.tab_sketch), softWrap = false, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = {
                        Text(
                            stringResource(R.string.tab_pdf_preview),
                            softWrap = false,
                            textAlign = TextAlign.Center
                        )
                    }
                )
            }

            // Inhaltsbreite auf breiten Geraeten begrenzen und zentrieren (Phase 2)
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(Modifier.widthIn(max = 840.dp).fillMaxHeight()) {
            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val hoehenartText = if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) strHoehenartOeffnung else strHoehenartBruestung
                        val gesamtHoeheText = String.format(locale, "%.1f cm", aktuelleEingabe.zielhoeheMm / 10.0)
                        val wandstaerkeText = String.format(locale, "%.1f cm", aktuelleEingabe.wandstaerkeMm / 10.0)
                        val formatStr = when (aktuelleEingabe.format) {
                            SteinFormat.DF -> "DF"
                            SteinFormat.NF -> "NF"
                            SteinFormat.ZWEI_DF -> "2DF"
                            SteinFormat.DREI_DF -> "3DF"
                            SteinFormat.VIER_DF -> "4DF"
                            SteinFormat.FUENF_DF -> "5DF"
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            // Zweizeilig: Hoehenart + Zielhoehe oben, Wandstaerke + Format darunter.
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = hoehenartText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text(text = gesamtHoeheText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = wandstaerkeText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = formatStr, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.layers_count_format, ergebnis.anzahlSchichten),
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround
                                ) {
                                    Text(stringResource(R.string.layer_height_label, formatiereCm(ergebnis.schichthoeheMm)), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text(stringResource(R.string.bed_joint_label, formatiereCm(ergebnis.lagerfugeMm)), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) {
                                    Text(stringResource(R.string.upper_joint_separate, formatiereCm(ergebnis.obereFugeMm.toDouble())), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        val diffMm = ergebnis.lagerfugeMm - ergebnis.normfugeMm
                        val (titelInfo, subInfo) = if (abs(diffMm) <= 0.05) {
                            Pair(stringResource(R.string.no_deviation), "(${formatiereCm(ergebnis.normfugeMm)})")
                        } else {
                            val vorzeichen = if (diffMm > 0) "+${String.format(locale, "%.1f", diffMm)}" else String.format(locale, "%.1f", diffMm)
                            Pair(stringResource(R.string.deviation_to_norm, "$vorzeichen mm"), stringResource(R.string.value_instead, formatiereCm(ergebnis.lagerfugeMm), formatiereCm(ergebnis.normfugeMm)))
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = stringResource(R.string.joint_info_header), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.height(4.dp))
                                Text(text = titelInfo, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text(text = subInfo, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                            }
                        }

                        // Die Formel wird aus den tatsächlichen Schichten abgeleitet.
                        // Eine Nachkommastelle in cm; ≈ kennzeichnet die gerundete Anzeige.
                        val schnittBezeichnung = stringResource(R.string.stone_cut)
                        val obereFugeBezeichnung = stringResource(R.string.upper_joint_row)
                        val formelText = buildString {
                            val teile = formelBausteine(ergebnis).map { teil ->
                                val stein = String.format(locale, "%.1f cm", teil.steinMm / 10.0)
                                val fuge = String.format(locale, "%.1f cm", teil.fugeMm / 10.0)
                                val bezeichnung = if (teil.geschnitten) "$schnittBezeichnung: " else ""
                                "${teil.anzahl} × ($bezeichnung$stein + $fuge)"
                            }.toMutableList()
                            if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) {
                                teile.add("$obereFugeBezeichnung ${formatiereCm1(ergebnis.obereFugeMm.toDouble())}")
                            }
                            append(teile.joinToString(" + "))
                            append(" ≈ $gesamtHoeheText")
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = stringResource(R.string.calc_formula_header), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(text = formelText, fontSize = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                                val gerundeteSummeMm = formelBausteine(ergebnis).sumOf { teil ->
                                    fun gerundet(wertMm: Double) = String.format(java.util.Locale.ROOT, "%.1f", wertMm / 10.0).toDouble() * 10.0
                                    teil.anzahl * (gerundet(teil.steinMm) + gerundet(teil.fugeMm))
                                } + if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) ergebnis.obereFugeMm else 0
                                val exakteSummeMm = ergebnis.schichten.sumOf { it.steinhoeheMm + it.fugendickeMm } +
                                    if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) ergebnis.obereFugeMm else 0
                                Text(stringResource(R.string.formula_rounding_detail,
                                    String.format(locale, "%.1f", gerundeteSummeMm / 10.0),
                                    String.format(locale, "%.3f", exakteSummeMm)), fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) {
                                    Text(
                                        text = stringResource(R.string.formula_info_oeffnung),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        val dunkel = androidx.compose.foundation.isSystemInDarkTheme()
                        val schnittFarbe = if (dunkel) {
                            if (ergebnis.schnittStatus) Color(0xFF503620) else Color(0xFF203D2B)
                        } else {
                            if (ergebnis.schnittStatus) Color(0xFFFFF3E0) else Color(0xFFE8F5E9)
                        }
                        val schnittTextFarbe = if (dunkel) {
                            if (ergebnis.schnittStatus) Color(0xFFFFC187) else Color(0xFFA8DDB3)
                        } else {
                            if (ergebnis.schnittStatus) Color(0xFF984000) else Color(0xFF24622A)
                        }
                        val schnittInhalt = if (dunkel) Color(0xFFFFEDE0) else Color(0xFF252019)

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = schnittFarbe, contentColor = schnittInhalt)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = if (ergebnis.schnittStatus) stringResource(R.string.cut_required) else stringResource(R.string.no_cut_required),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = schnittTextFarbe
                                )
                                if (ergebnis.schnittStatus) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val defaultMinSchnitt = 30
                                    val activeMinSchnitt = aktuelleEingabe.customMindestSchnittMm ?: SchichtBerechnung.MINDEST_SCHNITT_MM
                                    val isCustomCut = activeMinSchnitt != defaultMinSchnitt
                                    val schnittHoeheStr = ergebnis.schnitthoeheMm?.let { formatiereCm(it) } ?: ""
                                    val cutHeightText = if (isCustomCut) {
                                        stringResource(R.string.cut_height_label, schnittHoeheStr) + " (${stringResource(R.string.hint_custom_cut)})"
                                    } else {
                                        stringResource(R.string.cut_height_label, schnittHoeheStr)
                                    }
                                    Text(text = cutHeightText, fontSize = 14.sp)
                                    
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(text = stringResource(R.string.cut_position_label), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = schnittTextFarbe)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                aktuelleSchnittPosition = SchnittPosition.OBEN
                                                onSchnittPositionChange(SchnittPosition.OBEN)
                                            },
                                            enabled = ergebnisSnapshot == null,
                                            modifier = Modifier.weight(1f).height(40.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (effektiveSchnittPosition == SchnittPosition.OBEN) schnittTextFarbe.copy(alpha = 0.15f) else Color.Transparent
                                            )
                                        ) {
                                            Text(stringResource(R.string.cut_top), fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                aktuelleSchnittPosition = SchnittPosition.UNTEN
                                                onSchnittPositionChange(SchnittPosition.UNTEN)
                                            },
                                            enabled = ergebnisSnapshot == null,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (effektiveSchnittPosition == SchnittPosition.UNTEN) schnittTextFarbe.copy(alpha = 0.15f) else Color.Transparent
                                            )
                                        ) {
                                            Text(stringResource(R.string.cut_bottom), fontSize = 12.sp)
                                        }
                                    }
                                    if (ergebnisSnapshot != null) {
                                        val gespeichertePosition = stringResource(
                                            if (effektiveSchnittPosition == SchnittPosition.OBEN) R.string.cut_top else R.string.cut_bottom
                                        )
                                        Text("${stringResource(R.string.snapshot_cut_read_only)}\n$gespeichertePosition",
                                            style = MaterialTheme.typography.bodySmall, color = schnittInhalt)
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = stringResource(R.string.no_cut_needed_text), fontSize = 14.sp)
                                }
                            }
                        }

                        if (ergebnis.warnungen.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(text = stringResource(R.string.attention), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                    ergebnis.warnungen.forEach { warnung ->
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(text = warnung.text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }

                        val formatNameForDefault = when (aktuelleEingabe.format) {
                            SteinFormat.DF -> "DF"
                            SteinFormat.NF -> "NF"
                            SteinFormat.ZWEI_DF -> "2DF"
                            SteinFormat.DREI_DF -> "3DF"
                            SteinFormat.VIER_DF -> "4DF"
                            SteinFormat.FUENF_DF -> "5DF"
                        }
                        val typText = if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) stringResource(R.string.oeffnungsmass_title) else stringResource(R.string.bruestungsmass_title)
                        val defaultProjektName = "$typText ${aktuelleEingabe.zielhoeheMm / 10.0}cm ($formatNameForDefault)"

                        Button(
                            onClick = {
                                projektNameText = ProjektRepository.findeProjekt(bearbeitetesProjektId)?.name ?: defaultProjektName
                                zeigeSpeichernDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.save_projekt_btn), fontSize = 16.sp)
                        }

                        Button(
                            onClick = { zeigeExportDialog = true },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.share_report), fontSize = 16.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onZurueckClick,
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Text(stringResource(R.string.change), fontSize = 14.sp)
                            }
                            Button(
                                onClick = onNeueBerechnungClick,
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Text(stringResource(R.string.new_calc), fontSize = 14.sp)
                            }
                        }
                    }
                }
                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val formatName = when (aktuelleEingabe.format) {
                            SteinFormat.DF -> "DF"
                            SteinFormat.NF -> "NF"
                            SteinFormat.ZWEI_DF -> "2DF"
                            SteinFormat.DREI_DF -> "3DF"
                            SteinFormat.VIER_DF -> "4DF"
                            SteinFormat.FUENF_DF -> "5DF"
                        }

                        val schnittPosStr = if (effektiveSchnittPosition == SchnittPosition.OBEN) stringResource(R.string.cut_top) else stringResource(R.string.cut_bottom)
                        val hoehenartKopfText = if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) strHoehenartOeffnung else strHoehenartBruestung
                        val zielMeterText = String.format(locale, "%.2f m", aktuelleEingabe.zielhoeheMm / 1000.0)

                        // Zweizeilig: Hoehenart + Zielhoehe (m) und Schnittposition oben,
                        // darunter Format und Lagerfuge.
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$hoehenartKopfText $zielMeterText",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(schnittPosStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = "Format: $formatName · " + stringResource(R.string.bed_joint_label, formatiereCm(ergebnis.lagerfugeMm)),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(stringResource(R.string.table_nr), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(0.6f))
                                    Text(stringResource(R.string.table_stone), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1.4f))
                                    Text(stringResource(R.string.table_layer_height), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1.5f), textAlign = TextAlign.End)
                                    Text(stringResource(R.string.table_cumulative_height), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1.5f), textAlign = TextAlign.End)
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                                if (aktuelleEingabe.hoehenart == Hoehenart.OEFFNUNG) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("–", modifier = Modifier.weight(0.6f))
                                        Text(stringResource(R.string.upper_joint_row), modifier = Modifier.weight(1.4f), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text(formatiereCm(ergebnis.obereFugeMm.toDouble()), modifier = Modifier.weight(1.5f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text("–", modifier = Modifier.weight(1.5f), textAlign = TextAlign.End)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }

                                var laufendeHoehe = 0.0
                                val schichtenMitKumuliert = ergebnis.schichten.map { schicht ->
                                    val h = schicht.steinhoeheMm + schicht.fugendickeMm
                                    laufendeHoehe += h
                                    Triple(schicht, h, laufendeHoehe)
                                }

                                schichtenMitKumuliert.reversed().forEach { (schicht, schichtHoehe, kumHoehe) ->
                                    val nrStr = String.format(locale, "%02d", schicht.nummer)
                                    val steinText = if (schicht.geschnitten) formatiereCm(schicht.steinhoeheMm) else stringResource(R.string.stone_full)
                                    val hoeheText = formatiereCm(schichtHoehe)
                                    val kumText = formatiereCm1(kumHoehe)

                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(nrStr, modifier = Modifier.weight(0.6f), fontWeight = FontWeight.Medium)
                                        Text(steinText, modifier = Modifier.weight(1.4f), color = if (schicht.geschnitten) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                        Text(hoeheText, modifier = Modifier.weight(1.5f), textAlign = TextAlign.End)
                                        Text(kumText, modifier = Modifier.weight(1.5f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }

                        if (abs(ergebnis.lagerfugeMm - ergebnis.normfugeMm) > 0.05) {
                            Spacer(Modifier.height(8.dp))
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = stringResource(R.string.joint_adjustment_note_title), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    val diffMm = ergebnis.lagerfugeMm - ergebnis.normfugeMm
                                    val vorzeichen = if (diffMm > 0) "+${String.format(locale, "%.1f", diffMm)}" else String.format(locale, "%.1f", diffMm)
                                    val normfugeCmStr = String.format(locale, "%.2f cm", ergebnis.normfugeMm / 10.0)
                                    val lagerfugeCmStr = String.format(locale, "%.2f cm", ergebnis.lagerfugeMm / 10.0)
                                    val zielText = formatiereCm1(aktuelleEingabe.zielhoeheMm.toDouble())
                                    val noteText = stringResource(R.string.joint_adjustment_note_text,
                                        vorzeichen, lagerfugeCmStr, normfugeCmStr, zielText)
                                    Text(
                                        text = noteText,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        Text(
                            stringResource(R.string.layer_list_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }
                2 -> {
                    WandSkizzeView(ergebnis = ergebnis, eingabe = aktuelleEingabe)
                }
                3 -> {
                    PdfVorschauView(eingabe = aktuelleEingabe, ergebnis = ergebnis, projektName = reportProjektName)
                }
            }
                }
            }
        }
    }

    if (exportLaeuft) {
        AlertDialog(onDismissRequest = {}, title = { Text(stringResource(R.string.export_progress)) },
            text = { CircularProgressIndicator() }, confirmButton = {})
    }
    if (zeigeExportDialog && !exportLaeuft) {
        // Kombi-Auswahl (Phase 3b): Bericht/Zeichnung/Daten sind nur
        // Ueberschriften; jede Datei ist einzeln waehlbar (Default: PDF).
        var exportPdf by rememberSaveable { mutableStateOf(true) }
        var exportSvg by rememberSaveable { mutableStateOf(false) }
        var exportPng by rememberSaveable { mutableStateOf(false) }
        var exportXlsx by rememberSaveable { mutableStateOf(false) }
        var exportCsv by rememberSaveable { mutableStateOf(false) }
        val exportAuswahlVorhanden = exportPdf || exportSvg || exportPng || exportXlsx || exportCsv

        val toastSavedDirPattern = stringResource(R.string.toast_saved_dir)
        val toastSaveErrorPattern = stringResource(R.string.toast_save_error)
        val toastSavedDirFmt: (String) -> String = { path -> String.format(toastSavedDirPattern, path) }
        val toastSaveErrorFmt: (String) -> String = { err -> String.format(toastSaveErrorPattern, err) }

        AlertDialog(
            onDismissRequest = { zeigeExportDialog = false },
            title = { Text(stringResource(R.string.export_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.export_dialog_text), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.export_scope_report), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { exportPdf = !exportPdf },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exportPdf, onCheckedChange = { v -> exportPdf = v })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_pdf))
                    }
                    Text(stringResource(R.string.export_scope_drawing), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { exportSvg = !exportSvg },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exportSvg, onCheckedChange = { v -> exportSvg = v })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_svg))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { exportPng = !exportPng },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exportPng, onCheckedChange = { v -> exportPng = v })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_png))
                    }
                    Text(stringResource(R.string.export_scope_data), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { exportXlsx = !exportXlsx },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exportXlsx, onCheckedChange = { v -> exportXlsx = v })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_xlsx))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { exportCsv = !exportCsv },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exportCsv, onCheckedChange = { v -> exportCsv = v })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_csv))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.export_cache_hint), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val pdf = exportPdf
                            val svg = exportSvg
                            val png = exportPng
                            val xlsx = exportXlsx
                            val csv = exportCsv
                            zeigeExportDialog = false
                            exportLaeuft = true
                            exportScope.launch {
                                try {
                                    val (files, failed) = withContext(Dispatchers.IO) {
                                        exportDateienErzeugen(context, aktuelleEingabe, ergebnis, pdf, svg, png, xlsx, csv, reportProjektName)
                                    }
                                    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED && files.isNotEmpty()) {
                                        pendingFilePathsToSave = files.map { it.absolutePath }
                                        pendingGenerationFailed = failed
                                        permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    } else {
                                        speichereDateienLokal(context, files, failed, successMsgFmt, partialMsgFmt, errorMsgFmt)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    Toast.makeText(context, errorMsgFmt("Export"), Toast.LENGTH_LONG).show()
                                } finally { exportLaeuft = false }
                            }
                        },
                        enabled = !exportLaeuft && exportAuswahlVorhanden
                    ) { Text(stringResource(R.string.save_locally)) }
                    Button(
                        onClick = {
                            val pdf = exportPdf
                            val svg = exportSvg
                            val png = exportPng
                            val xlsx = exportXlsx
                            val csv = exportCsv
                            zeigeExportDialog = false
                            exportLaeuft = true
                            exportScope.launch {
                                try {
                                    val (files, failed) = withContext(Dispatchers.IO) {
                                        exportDateienErzeugen(context, aktuelleEingabe, ergebnis, pdf, svg, png, xlsx, csv, reportProjektName)
                                    }
                                    if (failed.isNotEmpty()) {
                                        Toast.makeText(context, errorMsgFmt(failed.joinToString(", ")), Toast.LENGTH_LONG).show()
                                    }
                                    if (files.isNotEmpty()) teileDateien(context, files, strShareMultiple)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    Toast.makeText(context, errorMsgFmt("Export"), Toast.LENGTH_LONG).show()
                                } finally { exportLaeuft = false }
                            }
                        },
                        enabled = !exportLaeuft && exportAuswahlVorhanden
                    ) { Text(stringResource(R.string.share)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { zeigeExportDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (zeigeSpeichernDialog) {
        AlertDialog(
            onDismissRequest = { if (!projektSpeichernLaeuft) zeigeSpeichernDialog = false },
            title = { Text(stringResource(R.string.save_projekt_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (bearbeitetesProjektId != null) R.string.project_update_confirm else R.string.save_projekt_msg))
                    OutlinedTextField(
                        value = projektNameText,
                        onValueChange = { projektNameText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (projektSpeichernLaeuft) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val savedToast = stringResource(R.string.project_saved_toast)
                val duplicateToast = stringResource(R.string.project_duplicate_toast)
                val saveErrorToast = stringResource(R.string.project_save_error_toast)
                Button(
                    onClick = {
                        projektSpeichernLaeuft = true
                        val name = projektNameText
                        exportScope.launch {
                            try {
                                val res = if (bearbeitetesProjektId != null) {
                                    ProjektRepository.aktualisiereProjekt(context, bearbeitetesProjektId, name, aktuelleEingabe, ergebnis)
                                } else {
                                    ProjektRepository.speichereProjekt(context, name, aktuelleEingabe, ergebnis)
                                }
                                when (res) {
                                    SaveResult.SUCCESS -> {
                                        reportProjektName = name.trim()
                                        Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                                    }
                                    SaveResult.DUPLICATE -> Toast.makeText(context, duplicateToast, Toast.LENGTH_SHORT).show()
                                    SaveResult.ERROR -> Toast.makeText(context, saveErrorToast, Toast.LENGTH_SHORT).show()
                                }
                                zeigeSpeichernDialog = false
                            } finally { projektSpeichernLaeuft = false }
                        }
                    },
                    enabled = projektNameText.isNotBlank() && !projektSpeichernLaeuft
                ) {
                    Text(stringResource(R.string.save_locally))
                }
            },
            dismissButton = {
                TextButton(onClick = { zeigeSpeichernDialog = false }, enabled = !projektSpeichernLaeuft) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

