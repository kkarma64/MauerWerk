package de.bauhaupt.mauerwerk

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Interaktive Wand-Skizze als Zeichnung: halbsteiniger Verband, Masslinie
 * mit Masshilfslinien links (OK Rohfussboden bis OK jeder Schicht) und
 * Schichtnummern rechts. Kopfbereich (Titel + Info-Rahmen) bleibt beim
 * Scrollen fixiert; nur die Zeichnung scrollt.
 */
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
    val formatName = when (eingabe.format) {
        SteinFormat.DF -> "DF"
        SteinFormat.NF -> "NF"
        SteinFormat.ZWEI_DF -> "2DF"
        SteinFormat.DREI_DF -> "3DF"
        SteinFormat.VIER_DF -> "4DF"
        SteinFormat.FUENF_DF -> "5DF"
    }

    val steinHoehe = 42.dp
    val lagerHoehe = 6.dp
    val zeilenHoehe = steinHoehe + lagerHoehe
    val massSpalte = 80.dp
    val massLinieX = 58.dp
    val beschriftungBreite = 62.dp
    val steinFarbeVoll = Color(0xFFC6CDD3)
    val steinFarbeSchnitt = Color(0xFFFFC66D)
    val fugenFarbe = Color(0xFF8B5C00)
    val konturFarbe = Color(0xFF444F58)
    val obereFugenFarbe = Color(0xFF376748)
    val bodenFarbe = Color(0xFF17212A)
    val auswahlFarbe = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Fixierter Kopfbereich (scrollt nicht mit)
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
                            text = stringResource(R.string.layer_type_label, formatName, typStr.replaceFirstChar { it.lowercase(locale) }, schichtHoeheStr),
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

        // Nur die Zeichnung scrollt
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                        val massFarbe = MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        ) {
                            Box(Modifier.width(massSpalte).fillMaxHeight()) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val x = massLinieX.toPx()
                                    val tick = 6.dp.toPx()
                                    drawLine(massFarbe, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                                    drawLine(massFarbe, Offset(x - tick, 1.dp.toPx()), Offset(x + tick, 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                                    drawLine(
                                        massFarbe.copy(alpha = 0.55f),
                                        Offset(x + tick + 2.dp.toPx(), 1.dp.toPx()),
                                        Offset(size.width - 2.dp.toPx(), 1.dp.toPx()),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                                    )
                                }
                                Text(
                                    text = formatiresMm(gesamthoeheMm),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = massSpalte - massLinieX + 8.dp),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = massFarbe,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(obereFugenFarbe)
                                    .border(1.dp, konturFarbe),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("  " + stringResource(R.string.upper_joint_row), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text("${formatiereCm(eingabe.obereFugeMm.toDouble())}  ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Box(Modifier.width(beschriftungBreite).fillMaxHeight())
                        }
                    }

                    schichtenMitKumuliert.forEach { (schicht, _, kumHoehe) ->
                        val istAusgewaehlt = ausgewaehlteSchichtNr == schicht.nummer
                        val massFarbe = if (istAusgewaehlt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(zeilenHoehe)
                                .background(
                                    if (istAusgewaehlt) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                                .clickable { ausgewaehlteSchichtNr = schicht.nummer }
                        ) {
                            // Massspalte links: Masslinie, Querstrich an OK der Schicht,
                            // gestrichelte Masshilfslinie zur Wand und Masszahl (nur Wert + cm)
                            Box(Modifier.width(massSpalte).fillMaxHeight()) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val x = massLinieX.toPx()
                                    val tick = 6.dp.toPx()
                                    drawLine(massFarbe, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                                    drawLine(massFarbe, Offset(x - tick, 1.dp.toPx()), Offset(x + tick, 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                                    drawLine(
                                        massFarbe.copy(alpha = 0.55f),
                                        Offset(x + tick + 2.dp.toPx(), 1.dp.toPx()),
                                        Offset(size.width - 2.dp.toPx(), 1.dp.toPx()),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                                    )
                                }
                                Text(
                                    text = formatiresMm(kumHoehe),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = massSpalte - massLinieX + 8.dp),
                                    fontSize = 10.sp,
                                    fontWeight = if (istAusgewaehlt) FontWeight.Bold else FontWeight.Medium,
                                    color = massFarbe,
                                    maxLines = 1
                                )
                            }

                            // Wand: halbsteiniger Verband, abwechselnd versetzt
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val brickH = steinHoehe.toPx()
                                    drawRect(fugenFarbe, Offset(0f, brickH), Size(size.width, lagerHoehe.toPx()))
                                    val fuellung = if (schicht.geschnitten) steinFarbeSchnitt else steinFarbeVoll
                                    val brickW = size.width / 3f
                                    val gap = 2.dp.toPx()
                                    val versatz = if (schicht.nummer % 2 == 0) brickW / 2f else 0f
                                    var bx = -versatz
                                    while (brickW > 0f && bx < size.width) {
                                        val left = maxOf(bx, 0f) + if (bx > 0f) gap / 2f else 0f
                                        val right = minOf(bx + brickW, size.width) - if (bx + brickW < size.width) gap / 2f else 0f
                                        if (right > left) {
                                            drawRect(fuellung, Offset(left, 0f), Size(right - left, brickH))
                                            drawRect(konturFarbe, Offset(left, 0f), Size(right - left, brickH), style = Stroke(1.dp.toPx()))
                                        }
                                        bx += brickW
                                    }
                                    if (istAusgewaehlt) {
                                        val s = 3.dp.toPx()
                                        drawRect(
                                            color = auswahlFarbe,
                                            topLeft = Offset(s / 2, s / 2),
                                            size = Size(size.width - s, size.height - s),
                                            style = Stroke(s)
                                        )
                                    }
                                }
                            }

                            // Schichtnummer rechts
                            Box(
                                modifier = Modifier.width(beschriftungBreite).fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = stringResource(R.string.sketch_layer_ordinal, schicht.nummer),
                                    modifier = Modifier.padding(start = 6.dp),
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    fontWeight = if (istAusgewaehlt) FontWeight.Bold else FontWeight.Medium,
                                    color = if (istAusgewaehlt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    ) {
                        val massFarbe = MaterialTheme.colorScheme.onSurfaceVariant
                        Box(Modifier.width(massSpalte).fillMaxHeight()) {
                            Canvas(Modifier.fillMaxSize()) {
                                val x = massLinieX.toPx()
                                val tick = 6.dp.toPx()
                                drawLine(massFarbe, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                                drawLine(massFarbe, Offset(x - tick, 1.dp.toPx()), Offset(x + tick, 1.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                                drawLine(
                                    massFarbe.copy(alpha = 0.55f),
                                    Offset(x + tick + 2.dp.toPx(), 1.dp.toPx()),
                                    Offset(size.width - 2.dp.toPx(), 1.dp.toPx()),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
                                )
                            }
                            Text(
                                text = formatiresMm(0.0),
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = massSpalte - massLinieX + 8.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = massFarbe,
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(bodenFarbe),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stringResource(R.string.ok_rohfussboden), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Box(Modifier.width(beschriftungBreite).fillMaxHeight())
                    }
                }
            }

            // Legende als 2x2-Raster: links geschnitten/voll, rechts obere Fuge/Lagerfuge
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.weight(1f)) {
                        LegendenPunkt(farbe = steinFarbeSchnitt, text = stringResource(R.string.legend_cut_stone))
                    }
                    Box(Modifier.weight(1f)) {
                        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                            LegendenPunkt(farbe = obereFugenFarbe, text = stringResource(R.string.legend_upper_joint))
                        } else {
                            LegendenPunkt(farbe = fugenFarbe, text = stringResource(R.string.legend_bed_joint))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.weight(1f)) {
                        LegendenPunkt(farbe = steinFarbeVoll, text = stringResource(R.string.legend_full_stone))
                    }
                    if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                        Box(Modifier.weight(1f)) {
                            LegendenPunkt(farbe = fugenFarbe, text = stringResource(R.string.legend_bed_joint))
                        }
                    }
                }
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
