package de.bauhaupt.mauerwerk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Zweispaltig ab 680 dp (Phase 1b-2b); Grenze per Test gesichert (Phase 4). */
internal fun istZweispaltig(breite: Dp): Boolean = breite >= 680.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EingabeScreen(
    wandstaerkeMm: Int,
    format: SteinFormat,
    hoehenart: Hoehenart,
    viewModel: MauerWerkViewModel,
    onZurueckClick: () -> Unit,
    onBerechnenClick: (Int, Mauerwerksart, Int) -> Unit
) {
    var hoeheText by remember { mutableStateOf(viewModel.zielhoeheText) }
    var mauerwerksart by remember { mutableStateOf(viewModel.mauerwerksart) }
    var obereFugeText by remember { mutableStateOf(viewModel.obereFugeText) }

    val istOeffnung = hoehenart == Hoehenart.OEFFNUNG

    val hoeheMm = zentimeterAlsMillimeter(hoeheText)
    val obereFugeMm = if (istOeffnung) zentimeterAlsMillimeter(obereFugeText) else 0
    val hoeheGueltig = hoeheMm != null && hoeheMm in 1..SchichtBerechnung.MAX_ZIELHOEHE_MM
    val fugeGueltig = !istOeffnung || (obereFugeMm != null && obereFugeMm >= 0 &&
        hoeheMm != null && obereFugeMm < hoeheMm)
    val istGueltig = hoeheGueltig && fugeGueltig
    var berechnungsFehler by remember { mutableStateOf<BerechnungsFehler?>(null) }
    val context = LocalContext.current
    val locale = appLocale()
    val sichtTol = SettingsManager.ermittleToleranz(context, viewModel, Mauerwerksart.SICHTMAUERWERK)
    val hinterTol = SettingsManager.ermittleToleranz(context, viewModel, Mauerwerksart.HINTERMAUERWERK)
    val mindestSchnitt = SettingsManager.ermittleMindestSchnitt(context, viewModel)

    // Beide Buttons mit gleicher, ausreichend genauer Stellenzahl anzeigen.
    // Auch ältere, als Float gespeicherte Werte werden nicht künstlich aufgebläht.
    fun normalisiert(d: Double): Double {
        val gerundet = kotlin.math.round(d * 1000.0) / 1000.0
        return if (kotlin.math.abs(d - gerundet) < 0.000001) gerundet else d
    }
    val stellen = listOf(sichtTol, hinterTol,
        Mauerwerksart.SICHTMAUERWERK.toleranzMm, Mauerwerksart.HINTERMAUERWERK.toleranzMm
    ).maxOf { java.math.BigDecimal.valueOf(normalisiert(it)).stripTrailingZeros().scale().coerceAtLeast(1) }
        .coerceAtMost(12)
    fun formatNumber(d: Double): String = String.format(locale, "%.${stellen}f", normalisiert(d))

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.eingabe_title)) },
                actions = {
                    ZurueckTextAktion(onClick = onZurueckClick)
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (hoeheMm != null && obereFugeMm != null && istGueltig) {
                                val pruefEingabe = BerechnungsEingabe(
                                    wandstaerkeMm = wandstaerkeMm,
                                    format = format,
                                    hoehenart = hoehenart,
                                    zielhoeheMm = hoeheMm,
                                    mauerwerksart = mauerwerksart,
                                    obereFugeMm = obereFugeMm,
                                    customToleranzMm = if (mauerwerksart == Mauerwerksart.SICHTMAUERWERK) sichtTol else hinterTol,
                                    customMindestSchnittMm = mindestSchnitt
                                )
                                when (val ausgang = SchichtBerechnung.pruefeUndBerechne(pruefEingabe)) {
                                    is BerechnungsAusgang.Fehler -> berechnungsFehler = ausgang.grund
                                    is BerechnungsAusgang.Erfolg -> {
                                        berechnungsFehler = null
                                        viewModel.zielhoeheText = hoeheText
                                        viewModel.mauerwerksart = mauerwerksart
                                        viewModel.obereFugeText = obereFugeText
                                        onBerechnenClick(hoeheMm, mauerwerksart, obereFugeMm)
                                    }
                                }
                            }
                        },
                        enabled = istGueltig,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Text(stringResource(R.string.calculate), fontSize = 16.sp)
                    }
                }
            }
        }
    ) { paddingValues ->
        // Zweispaltig ab 680 dp verfuegbarer Inhaltsbreite (Phase 1b-2b):
        // links Eingabe, rechts Live-Ergebnisvorschau. Darunter einspaltig wie bisher.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (!istZweispaltig(maxWidth)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    EingabeInhalt(
            hoeheText = hoeheText,
            onHoeheTextChange = { eingabe ->
                hoeheText = eingabe
                berechnungsFehler = null
                viewModel.zielhoeheText = eingabe
            },
            hoeheGueltig = hoeheGueltig,
            istOeffnung = istOeffnung,
            mauerwerksart = mauerwerksart,
            onMauerwerksartChange = { art ->
                mauerwerksart = art
                viewModel.mauerwerksart = art
            },
            obereFugeText = obereFugeText,
            onObereFugeTextChange = { eingabe ->
                obereFugeText = eingabe
                berechnungsFehler = null
                viewModel.obereFugeText = eingabe
            },
            fugeGueltig = fugeGueltig,
            mindestSchnitt = mindestSchnitt,
            format = format,
            sichtTol = sichtTol,
            hinterTol = hinterTol,
            istEditing = viewModel.isEditing,
            originalMauerwerksart = viewModel.originalMauerwerksart,
            onFehlerZuruecksetzen = { berechnungsFehler = null },
            formatNumber = { wert -> formatNumber(wert) }
                    )
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        EingabeInhalt(
            hoeheText = hoeheText,
            onHoeheTextChange = { eingabe ->
                hoeheText = eingabe
                berechnungsFehler = null
                viewModel.zielhoeheText = eingabe
            },
            hoeheGueltig = hoeheGueltig,
            istOeffnung = istOeffnung,
            mauerwerksart = mauerwerksart,
            onMauerwerksartChange = { art ->
                mauerwerksart = art
                viewModel.mauerwerksart = art
            },
            obereFugeText = obereFugeText,
            onObereFugeTextChange = { eingabe ->
                obereFugeText = eingabe
                berechnungsFehler = null
                viewModel.obereFugeText = eingabe
            },
            fugeGueltig = fugeGueltig,
            mindestSchnitt = mindestSchnitt,
            format = format,
            sichtTol = sichtTol,
            hinterTol = hinterTol,
            istEditing = viewModel.isEditing,
            originalMauerwerksart = viewModel.originalMauerwerksart,
            onFehlerZuruecksetzen = { berechnungsFehler = null },
            formatNumber = { wert -> formatNumber(wert) }
                        )
                    }
                    VerticalDivider()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ErgebnisVorschau(
                            istGueltig = istGueltig,
                            hoeheMm = hoeheMm,
                            obereFugeMm = obereFugeMm,
                            wandstaerkeMm = wandstaerkeMm,
                            format = format,
                            hoehenart = hoehenart,
                            mauerwerksart = mauerwerksart,
                            sichtTol = sichtTol,
                            hinterTol = hinterTol,
                            mindestSchnitt = mindestSchnitt
                        )
                    }
                }
            }
        }
    }
    berechnungsFehler?.let { grund ->
        AlertDialog(
            onDismissRequest = { berechnungsFehler = null },
            title = { Text(stringResource(R.string.attention)) },
            text = { Text(berechnungsFehlerText(grund)) },
            confirmButton = {
                TextButton(onClick = { berechnungsFehler = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

}

@Composable
fun MauerwerksartButton(
    text: String,
    istAusgewaehlt: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 76.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (istAusgewaehlt) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (istAusgewaehlt) 2.dp else 1.dp,
            color = if (istAusgewaehlt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(text = text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun berechnungsFehlerText(fehler: BerechnungsFehler): String = when (fehler) {
    BerechnungsFehler.UNGUELTIGE_WAND_FORMAT_KOMBINATION -> stringResource(R.string.calc_error_format)
    BerechnungsFehler.UNGUELTIGE_ZIELHOEHE -> stringResource(R.string.validation_height)
    BerechnungsFehler.UNGUELTIGE_OBERE_FUGE -> stringResource(R.string.validation_upper_joint)
    BerechnungsFehler.UNGUELTIGE_TOLERANZ -> stringResource(R.string.calc_error_tolerance)
    BerechnungsFehler.UNGUELTIGER_MINDESTSCHNITT -> stringResource(R.string.calc_error_cut_setting)
    BerechnungsFehler.MINDESTSCHNITT_ZU_GROSS -> stringResource(R.string.calc_error_cut_limit)
    BerechnungsFehler.KEINE_LOESUNG -> stringResource(R.string.calc_error_no_solution)
    BerechnungsFehler.UNGUELTIGER_SNAPSHOT -> stringResource(R.string.calc_error_snapshot)
}

@Composable
private fun EingabeInhalt(
    hoeheText: String,
    onHoeheTextChange: (String) -> Unit,
    hoeheGueltig: Boolean,
    istOeffnung: Boolean,
    mauerwerksart: Mauerwerksart,
    onMauerwerksartChange: (Mauerwerksart) -> Unit,
    obereFugeText: String,
    onObereFugeTextChange: (String) -> Unit,
    fugeGueltig: Boolean,
    mindestSchnitt: Int,
    format: SteinFormat,
    sichtTol: Double,
    hinterTol: Double,
    istEditing: Boolean,
    originalMauerwerksart: Mauerwerksart?,
    onFehlerZuruecksetzen: () -> Unit,
    formatNumber: (Double) -> String
) {
Text(
    text = if (istOeffnung) stringResource(R.string.oeffnungshoehe) else stringResource(R.string.bruestungshoehe),
    fontSize = 24.sp,
    fontWeight = FontWeight.Bold
)

OutlinedTextField(
    value = hoeheText,
    onValueChange = onHoeheTextChange,
    label = { Text(stringResource(R.string.height_in_cm)) },
    isError = hoeheText.isNotBlank() && !hoeheGueltig,
    supportingText = { Text(stringResource(R.string.validation_height)) },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    trailingIcon = { Text(stringResource(R.string.cm_unit), modifier = Modifier.padding(end = 12.dp)) }
)

Spacer(modifier = Modifier.height(8.dp))

Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(text = stringResource(R.string.masonry_type), fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Text(text = stringResource(R.string.tolerance_instruction), fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

val sichtDefault = Mauerwerksart.SICHTMAUERWERK.toleranzMm
val hinterDefault = Mauerwerksart.HINTERMAUERWERK.toleranzMm
val sichtCustom = kotlin.math.abs(sichtTol - sichtDefault) > 0.000001
val hinterCustom = kotlin.math.abs(hinterTol - hinterDefault) > 0.000001
val standardLabel = stringResource(R.string.tolerance_standard)
val customLabel = stringResource(R.string.tolerance_custom)
val currentSetting = stringResource(R.string.current_setting_indicator)
fun buttonText(name: String, wert: Double, standard: Double, custom: Boolean, current: Boolean): String = buildString {
    append(name)
    append("\n(± ${formatNumber(wert)} mm)")
    append("\n")
    append(if (custom) customLabel else standardLabel)
    if (custom) append("\n$standardLabel: (± ${formatNumber(standard)} mm)")
    if (current) append("\n$currentSetting")
}

BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    if (maxWidth < 360.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    MauerwerksartButton(
        text = buttonText(stringResource(R.string.sichtmauerwerk_btn), sichtTol, sichtDefault, sichtCustom,
            istEditing && originalMauerwerksart != Mauerwerksart.SICHTMAUERWERK),
        istAusgewaehlt = mauerwerksart == Mauerwerksart.SICHTMAUERWERK,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            onFehlerZuruecksetzen()
            onMauerwerksartChange(Mauerwerksart.SICHTMAUERWERK)
        }
    )
    MauerwerksartButton(
        text = buttonText(stringResource(R.string.hintermauerwerk_btn), hinterTol, hinterDefault, hinterCustom,
            istEditing && originalMauerwerksart != Mauerwerksart.HINTERMAUERWERK),
        istAusgewaehlt = mauerwerksart == Mauerwerksart.HINTERMAUERWERK,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            onFehlerZuruecksetzen()
            onMauerwerksartChange(Mauerwerksart.HINTERMAUERWERK)
        }
    )
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    MauerwerksartButton(
        text = buttonText(stringResource(R.string.sichtmauerwerk_btn), sichtTol, sichtDefault, sichtCustom,
            istEditing && originalMauerwerksart != Mauerwerksart.SICHTMAUERWERK),
        istAusgewaehlt = mauerwerksart == Mauerwerksart.SICHTMAUERWERK,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        onClick = {
            onFehlerZuruecksetzen()
            onMauerwerksartChange(Mauerwerksart.SICHTMAUERWERK)
        }
    )
    MauerwerksartButton(
        text = buttonText(stringResource(R.string.hintermauerwerk_btn), hinterTol, hinterDefault, hinterCustom,
            istEditing && originalMauerwerksart != Mauerwerksart.HINTERMAUERWERK),
        istAusgewaehlt = mauerwerksart == Mauerwerksart.HINTERMAUERWERK,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        onClick = {
            onFehlerZuruecksetzen()
            onMauerwerksartChange(Mauerwerksart.HINTERMAUERWERK)
        }
    )
        }
    }
}

if (istOeffnung) {
    Spacer(modifier = Modifier.height(8.dp))
    Text(text = stringResource(R.string.upper_joint_label), fontSize = 18.sp, fontWeight = FontWeight.Medium)
    OutlinedTextField(
        value = obereFugeText,
        onValueChange = onObereFugeTextChange,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = !fugeGueltig,
        supportingText = { Text(stringResource(R.string.validation_upper_joint)) },
        trailingIcon = { Text(stringResource(R.string.cm_unit), modifier = Modifier.padding(end = 12.dp)) }
    )
}

if (mindestSchnitt >= steinDaten(format).steinhoeheMm) {
    Text(stringResource(R.string.validation_cut_limit), color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall)
}
Spacer(modifier = Modifier.height(32.dp))
}

/**
 * Live-Ergebnisvorschau fuer die zweispaltige Eingabe ab 680 dp.
 * Rechnet mit denselben Werten wie der Berechnen-Button (inkl. Toleranz-
 * und Mindestschnitt-Einstellungen) und zeigt die Kennwerte aus der
 * Ergebnis-Uebersicht verkleinert. Die vollstaendige Ergebnis-Ansicht
 * bleibt der naechste Wizard-Schritt.
 */
@Composable
private fun ErgebnisVorschau(
    istGueltig: Boolean,
    hoeheMm: Int?,
    obereFugeMm: Int?,
    wandstaerkeMm: Int,
    format: SteinFormat,
    hoehenart: Hoehenart,
    mauerwerksart: Mauerwerksart,
    sichtTol: Double,
    hinterTol: Double,
    mindestSchnitt: Int
) {
    val locale = appLocale()
    val ausgang = remember(hoeheMm, obereFugeMm, mauerwerksart, istGueltig) {
        if (istGueltig && hoeheMm != null && obereFugeMm != null) {
            SchichtBerechnung.pruefeUndBerechne(
                BerechnungsEingabe(
                    wandstaerkeMm = wandstaerkeMm,
                    format = format,
                    hoehenart = hoehenart,
                    zielhoeheMm = hoeheMm,
                    mauerwerksart = mauerwerksart,
                    obereFugeMm = obereFugeMm,
                    customToleranzMm = if (mauerwerksart == Mauerwerksart.SICHTMAUERWERK) sichtTol else hinterTol,
                    customMindestSchnittMm = mindestSchnitt
                )
            )
        } else {
            null
        }
    }

    Text(
        text = stringResource(R.string.ergebnis_title),
        style = MaterialTheme.typography.headlineSmall
    )

    when {
        !istGueltig || hoeheMm == null || obereFugeMm == null -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = stringResource(R.string.validation_height),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        ausgang is BerechnungsAusgang.Fehler -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = berechnungsFehlerText(ausgang.grund),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        ausgang is BerechnungsAusgang.Erfolg -> {
            val ergebnis = ausgang.ergebnis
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
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Text(
                            stringResource(R.string.layer_height_label, formatiereCm(ergebnis.schichthoeheMm)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            stringResource(R.string.bed_joint_label, formatiereCm(ergebnis.lagerfugeMm)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (hoehenart == Hoehenart.OEFFNUNG) {
                        Text(
                            stringResource(R.string.upper_joint_separate, formatiereCm(ergebnis.obereFugeMm.toDouble())),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            val diffMm = ergebnis.lagerfugeMm - ergebnis.normfugeMm
            val (titelInfo, subInfo) = if (kotlin.math.abs(diffMm) <= 0.05) {
                Pair(stringResource(R.string.no_deviation), "(${formatiereCm(ergebnis.normfugeMm)})")
            } else {
                val vorzeichen = if (diffMm > 0) "+${String.format(locale, "%.1f", diffMm)}" else String.format(locale, "%.1f", diffMm)
                Pair(
                    stringResource(R.string.deviation_to_norm, "$vorzeichen mm"),
                    stringResource(R.string.value_instead, formatiereCm(ergebnis.lagerfugeMm), formatiereCm(ergebnis.normfugeMm))
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.joint_info_header),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = titelInfo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = subInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (ergebnis.schnittStatus) stringResource(R.string.cut_required) else stringResource(R.string.no_cut_required),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

