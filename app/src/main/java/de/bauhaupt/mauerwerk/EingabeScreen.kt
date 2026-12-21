package de.bauhaupt.mauerwerk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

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
                navigationIcon = {
                    IconButton(onClick = onZurueckClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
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
                    OutlinedButton(
                        onClick = onZurueckClick,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.back), fontSize = 16.sp)
                    }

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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (istOeffnung) stringResource(R.string.oeffnungshoehe) else stringResource(R.string.bruestungshoehe),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = hoeheText,
                onValueChange = { eingabe ->
                    hoeheText = eingabe
                    berechnungsFehler = null
                    viewModel.zielhoeheText = eingabe
                },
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
                        viewModel.isEditing && viewModel.originalMauerwerksart != Mauerwerksart.SICHTMAUERWERK),
                    istAusgewaehlt = mauerwerksart == Mauerwerksart.SICHTMAUERWERK,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        berechnungsFehler = null
                        mauerwerksart = Mauerwerksart.SICHTMAUERWERK
                        viewModel.mauerwerksart = mauerwerksart
                    }
                )
                MauerwerksartButton(
                    text = buttonText(stringResource(R.string.hintermauerwerk_btn), hinterTol, hinterDefault, hinterCustom,
                        viewModel.isEditing && viewModel.originalMauerwerksart != Mauerwerksart.HINTERMAUERWERK),
                    istAusgewaehlt = mauerwerksart == Mauerwerksart.HINTERMAUERWERK,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        berechnungsFehler = null
                        mauerwerksart = Mauerwerksart.HINTERMAUERWERK
                        viewModel.mauerwerksart = mauerwerksart
                    }
                )
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MauerwerksartButton(
                    text = buttonText(stringResource(R.string.sichtmauerwerk_btn), sichtTol, sichtDefault, sichtCustom,
                        viewModel.isEditing && viewModel.originalMauerwerksart != Mauerwerksart.SICHTMAUERWERK),
                    istAusgewaehlt = mauerwerksart == Mauerwerksart.SICHTMAUERWERK,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = {
                        berechnungsFehler = null
                        mauerwerksart = Mauerwerksart.SICHTMAUERWERK
                        viewModel.mauerwerksart = mauerwerksart
                    }
                )
                MauerwerksartButton(
                    text = buttonText(stringResource(R.string.hintermauerwerk_btn), hinterTol, hinterDefault, hinterCustom,
                        viewModel.isEditing && viewModel.originalMauerwerksart != Mauerwerksart.HINTERMAUERWERK),
                    istAusgewaehlt = mauerwerksart == Mauerwerksart.HINTERMAUERWERK,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = {
                        berechnungsFehler = null
                        mauerwerksart = Mauerwerksart.HINTERMAUERWERK
                        viewModel.mauerwerksart = mauerwerksart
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
                    onValueChange = { eingabe ->
                        obereFugeText = eingabe
                        berechnungsFehler = null
                        viewModel.obereFugeText = eingabe
                    },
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
        modifier = modifier.heightIn(min = 120.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (istAusgewaehlt) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (istAusgewaehlt) 2.dp else 1.dp,
            color = if (istAusgewaehlt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(text = text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
