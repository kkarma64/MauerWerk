package de.bauhaupt.mauerwerk

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EinstellungenScreen(
    onZurueckClick: () -> Unit,
    onNavigiereZuHilfe: () -> Unit
) {
    val context = LocalContext.current
    val locale = appLocale()
    val exportOrdner = stringResource(R.string.export_folder_path_documents)
    var expanded by remember { mutableStateOf(false) }
    var erscheinungDialog by rememberSaveable { mutableStateOf(false) }
    var erscheinung by remember { mutableStateOf(SettingsManager.getErscheinungsbild(context)) }
    var updateLaeuft by remember { mutableStateOf(false) }
    val appVersion = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    val savedSicht = SettingsManager.getToleranz(context, Mauerwerksart.SICHTMAUERWERK)
    val savedHinter = SettingsManager.getToleranz(context, Mauerwerksart.HINTERMAUERWERK)
    val savedMinSchnitt = SettingsManager.getMindestSchnitt(context)

    fun formatToleranz(value: Double): String {
        val gerundet = kotlin.math.round(value * 1000.0) / 1000.0
        val zahl = if (kotlin.math.abs(value - gerundet) < 0.000001) gerundet else value
        val text = java.math.BigDecimal.valueOf(zahl).stripTrailingZeros().toPlainString()
        return (if ('.' in text) text else "$text.0").replace('.', java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    }

    var sichtTolText by rememberSaveable { mutableStateOf(formatToleranz(savedSicht)) }
    var hinterTolText by rememberSaveable { mutableStateOf(formatToleranz(savedHinter)) }
    var mindestSchnittText by rememberSaveable { mutableStateOf(savedMinSchnitt.toString()) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var warningDialogData by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val errInvalidNumber = stringResource(R.string.error_invalid_number)
    val errMinCutRange = stringResource(R.string.error_min_cut_range)
    val warnTolTitle = stringResource(R.string.warning_tolerance_exceeded_title)
    val warnMinCutTitle = stringResource(R.string.warning_min_cut_low_title)
    val warnTolExceededMsg = stringResource(R.string.warning_tolerance_exceeded_msg)
    val warnMinCutLowMsg = stringResource(R.string.warning_min_cut_low_msg)

    fun normalisiereZahl(s: String): String {
        val dezimalzeichen = java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator
        return buildString {
            for (zeichen in s.trim()) {
                val ziffer = Character.digit(zeichen, 10)
                append(when {
                    ziffer >= 0 -> ('0'.code + ziffer).toChar()
                    zeichen == ',' || zeichen == dezimalzeichen -> '.'
                    else -> zeichen
                })
            }
        }
    }
    fun parseDouble(s: String): Double? = normalisiereZahl(s).toDoubleOrNull()
    fun parseInt(s: String): Int? = normalisiereZahl(s).toIntOrNull()

    fun handleApply() {
        errorMessage = null
        val sicht = parseDouble(sichtTolText)
        val hinter = parseDouble(hinterTolText)
        val minSchnitt = parseInt(mindestSchnittText)

        if (sicht == null || hinter == null || minSchnitt == null ||
            !sicht.isFinite() || !hinter.isFinite() || sicht < 0.0 || hinter < 0.0) {
            errorMessage = errInvalidNumber
            return
        }

        // Mindestschnitt muss zwischen 10 mm und 70 mm liegen
        if (minSchnitt !in 10..70) {
            errorMessage = errMinCutRange
            return
        }

        val sichtChanged = sicht != savedSicht
        val hinterChanged = hinter != savedHinter
        val minSchnittChanged = minSchnitt != savedMinSchnitt

        val warnings = mutableListOf<String>()
        if (sichtChanged && sicht > 1.5) {
            warnings.add(warnTolExceededMsg)
        }
        if (hinterChanged && hinter > 4.0) {
            warnings.add(warnTolExceededMsg)
        }
        if (minSchnittChanged && minSchnitt < 30) {
            warnings.add(warnMinCutLowMsg)
        }

        val applyAction: () -> Unit = {
            SettingsManager.setSichtToleranz(context, sicht)
            SettingsManager.setHinterToleranz(context, hinter)
            SettingsManager.setMindestSchnitt(context, minSchnitt)
            onZurueckClick()
        }

        if (warnings.isNotEmpty()) {
            val title = if (minSchnittChanged && minSchnitt < 30) {
                warnMinCutTitle
            } else {
                warnTolTitle
            }
            val msg = warnings.distinct().joinToString("\n\n")
            warningDialogData = Triple(title, msg, applyAction)
        } else {
            applyAction()
        }
    }

    fun handleCancel() {
        sichtTolText = formatToleranz(savedSicht)
        hinterTolText = formatToleranz(savedHinter)
        mindestSchnittText = savedMinSchnitt.toString()
        errorMessage = null
        onZurueckClick()
    }

    val currentLocales = AppCompatDelegate.getApplicationLocales()
    val currentTag = if (currentLocales.isEmpty) "" else currentLocales.toLanguageTags().split(",")[0]

    val languages = listOf(
        stringResource(R.string.lang_system) to "",
        stringResource(R.string.lang_de) to "de",
        stringResource(R.string.lang_en) to "en",
        stringResource(R.string.lang_pl) to "pl",
        stringResource(R.string.lang_tr) to "tr",
        stringResource(R.string.lang_ro) to "ro",
        stringResource(R.string.lang_sr) to "sr",
        stringResource(R.string.lang_hr) to "hr",
        stringResource(R.string.lang_bs) to "bs",
        stringResource(R.string.lang_uk) to "uk",
        stringResource(R.string.lang_ru) to "ru",
        stringResource(R.string.lang_mk) to "mk",
        stringResource(R.string.lang_sl) to "sl"
    )

    val selectedLanguageLabel = languages.find { it.second == currentTag }?.first ?: stringResource(R.string.lang_system)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.einstellungen_title)) },
                actions = {
                    ZurueckTextAktion(onClick = { handleCancel() })
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            MauerWerkKarte(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AbschnittTitel(Icons.Default.Update, stringResource(R.string.update_title))
                    Text(stringResource(R.string.update_current_version, appVersion),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = {
                            (context as? AppCompatActivity)?.let { activity ->
                                UpdateChecker.checkForUpdateManuell(activity) { laeuft -> updateLaeuft = laeuft }
                            }
                        },
                        enabled = !updateLaeuft,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (updateLaeuft) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(if (updateLaeuft) R.string.update_checking else R.string.update_check_button))
                    }
                }
            }

            MauerWerkKarte(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AbschnittTitel(Icons.Default.Language, stringResource(R.string.language_title))

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedLanguageLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.language_title)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            languages.forEach { (label, tag) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        expanded = false
                                        if (tag.isEmpty()) {
                                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                                        } else {
                                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val erscheinungLabel = when (erscheinung) {
                Erscheinungsbild.SYSTEM -> stringResource(R.string.appearance_system)
                Erscheinungsbild.HELL -> stringResource(R.string.appearance_light)
                Erscheinungsbild.DUNKEL -> stringResource(R.string.appearance_dark)
            }

            MauerWerkKarte(onClick = { erscheinungDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AbschnittTitel(Icons.Default.DarkMode, stringResource(R.string.appearance_title))
                    Text(stringResource(R.string.appearance_current, erscheinungLabel),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            MauerWerkKarte(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AbschnittTitel(Icons.Default.Tune, stringResource(R.string.fugenregeln_title))

                    OutlinedTextField(
                        value = sichtTolText,
                        onValueChange = { sichtTolText = it },
                        label = { Text(stringResource(R.string.sichtmauerwerk_toleranz_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = hinterTolText,
                        onValueChange = { hinterTolText = it },
                        label = { Text(stringResource(R.string.hintermauerwerk_toleranz_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = mindestSchnittText,
                        onValueChange = { mindestSchnittText = it },
                        label = { Text(stringResource(R.string.mindest_schnitt_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    errorMessage?.let { err ->
                        Text(text = err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { handleCancel() }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(8.dp))
                        MauerWerkPrimaerButton(
                            text = stringResource(R.string.apply),
                            onClick = { handleApply() }
                        )
                    }
                }
            }

            MauerWerkKarte(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AbschnittTitel(Icons.Default.Folder, stringResource(R.string.export_folder_title))
                    Text(stringResource(R.string.export_folder_path, exportOrdner), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

                        OutlinedButton(
                onClick = onNavigiereZuHilfe,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.go_to_help))
            }
        }
    }

    if (erscheinungDialog) {
        val optionen = listOf(
            Triple(Erscheinungsbild.SYSTEM, stringResource(R.string.appearance_system), stringResource(R.string.appearance_system_desc)),
            Triple(Erscheinungsbild.HELL, stringResource(R.string.appearance_light), stringResource(R.string.appearance_light_desc)),
            Triple(Erscheinungsbild.DUNKEL, stringResource(R.string.appearance_dark), stringResource(R.string.appearance_dark_desc))
        )
        AlertDialog(
            onDismissRequest = { erscheinungDialog = false },
            title = { Text(stringResource(R.string.appearance_dialog_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    optionen.forEach { (modus, titel, beschreibung) ->
                        val ausgewaehlt = modus == erscheinung
                        Card(
                            onClick = {
                                erscheinungDialog = false
                                erscheinung = modus
                                SettingsManager.setErscheinungsbild(context, modus)
                                AppCompatDelegate.setDefaultNightMode(SettingsManager.nightMode(modus))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = if (ausgewaehlt)
                                MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(titel, fontWeight = if (ausgewaehlt) FontWeight.Bold else FontWeight.Medium)
                                    Text(beschreibung, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (ausgewaehlt) Icon(Icons.Default.Check, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { erscheinungDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    warningDialogData?.let { (title, msg, onConfirm) ->
        AlertDialog(
            onDismissRequest = { warningDialogData = null },
            title = { Text(title) },
            text = { Text(msg) },
            confirmButton = {
                Button(
                    onClick = {
                        onConfirm()
                        warningDialogData = null
                    }
                ) {
                    Text(stringResource(R.string.calculate))
                }
            },
            dismissButton = {
                TextButton(onClick = { warningDialogData = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

