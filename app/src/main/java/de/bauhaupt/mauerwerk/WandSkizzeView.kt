package de.bauhaupt.mauerwerk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun WandSkizzeView(
    ergebnis: BerechnungsErgebnis,
    eingabe: BerechnungsEingabe
) {
    val locale = appLocale()
    var ausgewaehlteSchichtNr by remember { mutableStateOf<Int?>(null) }

    var laufendeHoehe = 0.0
    val schichtenMitKumuliert = ergebnis.schichten.map { schicht ->
        val h = schicht.steinhoeheMm + schicht.fugendickeMm
        laufendeHoehe += h
        Triple(schicht, h, laufendeHoehe)
    }.reversed()

    val gesamthoeheMm = laufendeHoehe + if (eingabe.hoehenart == Hoehenart.OEFFNUNG) eingabe.obereFugeMm else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.interactive_wall_cross_section),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.tap_for_details, formatiereCm(gesamthoeheMm)),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ausgewaehlteSchichtNr?.let { nr ->
            val gefunden = ergebnis.schichten.find { it.nummer == nr }
            val kumHoehe = varKumulierteHoehe(ergebnis.schichten, nr)
            val typStr = if (gefunden?.geschnitten == true) stringResource(R.string.layer_type_cut) else stringResource(R.string.layer_type_full)
            val schichtHoeheStr = formatiresMm(gefunden?.let { it.steinhoeheMm + it.fugendickeMm } ?: 0.0)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.layer_selected_title, String.format(locale, "%02d", nr)),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.layer_type_label, typStr, schichtHoeheStr),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (gefunden?.geschnitten == true) {
                            Text(
                                text = stringResource(R.string.cut_height_label, formatiereCm(gefunden.steinhoeheMm)),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.table_cumulative_height),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = formatiresMm(kumHoehe),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(24.dp)
                            .background(Color(0xFF376748))
                            .border(1.dp, Color(0xFF444F58)),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("  " + stringResource(R.string.upper_joint_row), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("${formatiereCm(eingabe.obereFugeMm.toDouble())}  ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                schichtenMitKumuliert.forEach { (schicht, _, kumHoehe) ->
                    val istAusgewaehlt = ausgewaehlteSchichtNr == schicht.nummer
                    val steinFarbe = if (schicht.geschnitten) Color(0xFFFFC66D) else Color(0xFFC6CDD3)
                    val borderColor = if (istAusgewaehlt) MaterialTheme.colorScheme.primary else Color(0xFF444F58)
                    val borderWidth = if (istAusgewaehlt) 3.dp else 1.dp

                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .clickable { ausgewaehlteSchichtNr = schicht.nummer }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .background(steinFarbe)
                                .border(borderWidth, borderColor),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val cutSuffix = if (schicht.geschnitten) " (${stringResource(R.string.stone_cut).replace("✂ ", "")})" else ""
                            Text(
                                text = "  ${stringResource(R.string.sketch_layer, String.format(locale, "%02d", schicht.nummer))}$cutSuffix",
                                fontSize = 12.sp,
                                fontWeight = if (istAusgewaehlt) FontWeight.Bold else FontWeight.Medium,
                                color = Color.Black
                            )
                            Text(
                                text = stringResource(R.string.sketch_measure, formatiresMm(kumHoehe)) + "  ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(Color(0xFF8B5C00))
                                .border(0.5.dp, Color(0xFF444F58))
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .height(28.dp)
                        .background(Color(0xFF17212A)),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(stringResource(R.string.ok_rohfussboden), modifier = Modifier.padding(top = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            LegendenPunkt(farbe = Color(0xFFC6CDD3), text = stringResource(R.string.legend_full_stone))
            LegendenPunkt(farbe = Color(0xFFFFC66D), text = stringResource(R.string.legend_cut_stone))
            LegendenPunkt(farbe = Color(0xFF8B5C00), text = stringResource(R.string.legend_bed_joint))
            if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                LegendenPunkt(farbe = Color(0xFF376748), text = stringResource(R.string.legend_upper_joint))
            }
        }
    }
}

fun varKumulierteHoehe(schichten: List<Schicht>, zielNr: Int): Double {
    var sum = 0.0
    for (s in schichten) {
        sum += s.steinhoeheMm + s.fugendickeMm
        if (s.nummer == zielNr) break
    }
    return sum
}

@Composable
fun formatiresMm(mm: Double): String = String.format(appLocale(), "%.1f cm", mm / 10.0)

@Composable
fun LegendenPunkt(farbe: Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            modifier = Modifier.size(12.dp),
            color = farbe,
            shape = MaterialTheme.shapes.extraSmall
        ) {}
        Text(text = text, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
