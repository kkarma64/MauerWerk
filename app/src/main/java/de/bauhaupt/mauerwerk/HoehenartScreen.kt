package de.bauhaupt.mauerwerk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoehenartScreen(
    viewModel: MauerWerkViewModel,
    onZurueckClick: () -> Unit,
    onWeiterClick: (Hoehenart) -> Unit
) {
    var ausgewaehlteHoehenart by remember { mutableStateOf(viewModel.hoehenart) }
    var zeigeErklaerung1 by remember { mutableStateOf(false) }
    var zeigeErklaerung2 by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.hoehenart_title)) },
                actions = {
                    ZurueckTextAktion(onClick = onZurueckClick)
                    IconButton(onClick = { zeigeErklaerung1 = true }) {
                        Icon(Icons.Default.Info, contentDescription = stringResource(R.string.understand_wall_dimension))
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
                    Button(
                        onClick = { ausgewaehlteHoehenart?.let { onWeiterClick(it) } },
                        enabled = ausgewaehlteHoehenart != null,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Text(stringResource(R.string.next), fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.hoehenart_question),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedButton(
                onClick = { zeigeErklaerung1 = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.understand_wall_dimension))
            }

            Spacer(modifier = Modifier.height(8.dp))

            HoehenartKarte(
                titel = stringResource(R.string.oeffnung_card_title),
                beschreibung = stringResource(R.string.oeffnung_card_desc),
                istAusgewaehlt = ausgewaehlteHoehenart == Hoehenart.OEFFNUNG,
                onClick = {
                    ausgewaehlteHoehenart = Hoehenart.OEFFNUNG
                    viewModel.hoehenart = Hoehenart.OEFFNUNG
                    onWeiterClick(Hoehenart.OEFFNUNG)
                }
            )

            HoehenartKarte(
                titel = stringResource(R.string.bruestung_card_title),
                beschreibung = stringResource(R.string.bruestung_card_desc),
                istAusgewaehlt = ausgewaehlteHoehenart == Hoehenart.BRUESTUNG,
                onClick = {
                    ausgewaehlteHoehenart = Hoehenart.BRUESTUNG
                    viewModel.hoehenart = Hoehenart.BRUESTUNG
                    onWeiterClick(Hoehenart.BRUESTUNG)
                }
            )
        }
    }

    if (zeigeErklaerung1) {
        Dialog(
            onDismissRequest = { zeigeErklaerung1 = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.dialog_wall_dim_title),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(stringResource(R.string.oeffnungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(167.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F6F8))
                        ) {
                            SkizzenBildMitText(
                                ressource = R.drawable.skizze_oeffnung,
                                viewportBreite = 300f,
                                viewportHoehe = 204f,
                                beschriftungen = oeffnungBeschriftungen,
                                contentDescription = stringResource(R.string.oeffnungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp)
                            )
                        }
                        Text(stringResource(R.string.oeffnungsmass_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
                    }

                    Spacer(Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(stringResource(R.string.bruestungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF16A34A))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(147.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F6F8))
                        ) {
                            SkizzenBildMitText(
                                ressource = R.drawable.skizze_bruestung,
                                viewportBreite = 300f,
                                viewportHoehe = 179f,
                                beschriftungen = bruestungBeschriftungen,
                                contentDescription = stringResource(R.string.bruestungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp)
                            )
                        }
                        Text(stringResource(R.string.bruestungsmass_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Start)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            zeigeErklaerung1 = false
                            zeigeErklaerung2 = true
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(stringResource(R.string.deep_explanation_din), fontSize = 16.sp)
                    }

                    OutlinedButton(
                        onClick = { zeigeErklaerung1 = false },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(stringResource(R.string.close), fontSize = 16.sp)
                    }
                }
            }
        }
    }

    if (zeigeErklaerung2) {
        Dialog(
            onDismissRequest = { zeigeErklaerung2 = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.dialog_din_title),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(stringResource(R.string.oeffnungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFFDC2626))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(161.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F6F8))
                        ) {
                            SkizzenBildMitText(
                                ressource = R.drawable.skizze_oeffnung,
                                viewportBreite = 300f,
                                viewportHoehe = 204f,
                                beschriftungen = oeffnungBeschriftungen,
                                contentDescription = stringResource(R.string.oeffnungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp)
                            )
                        }
                    }

                    Text(
                        stringResource(R.string.din_text_oeffnung),
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(stringResource(R.string.bruestungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF16A34A))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(142.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F6F8))
                        ) {
                            SkizzenBildMitText(
                                ressource = R.drawable.skizze_bruestung,
                                viewportBreite = 300f,
                                viewportHoehe = 179f,
                                beschriftungen = bruestungBeschriftungen,
                                contentDescription = stringResource(R.string.bruestungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp)
                            )
                        }
                    }

                    Text(
                        stringResource(R.string.din_text_bruestung),
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(Modifier.height(8.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.din_examples_header),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.din_example_oeffnung_title),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                        Text(
                            text = stringResource(R.string.din_example_oeffnung_text),
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.din_example_bruestung_title),
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF16A34A)
                        )
                        Text(
                            text = stringResource(R.string.din_example_bruestung_text),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = { zeigeErklaerung2 = false },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text(stringResource(R.string.back), fontSize = 16.sp)
                    }
                }
            }
        }
    }
}


// Beschriftung auf einer Mini-Skizze (Positionen in Viewport-Einheiten
// der Vektor-Grafiken: Oeffnung 300x204, Brustung 300x179).
private data class SkizzenBeschriftung(
    val text: String,
    val x: Float,
    val y: Float,
    val breite: Float = 0f,
    val ausrichtung: TextAlign = TextAlign.Start,
    val farbe: Color,
    val fett: Boolean = false,
    val schriftgroesse: Float = 10f
)

private val oeffnungBeschriftungen = listOf(
    // Decke / UK-Sturz: Beschriftung in der oberen Platte der Grafik.
    SkizzenBeschriftung(
        "Decke / UK Sturz", x = 60f, y = 1f, breite = 180f,
        ausrichtung = TextAlign.Center, farbe = Color(0xFF17212A), fett = true, schriftgroesse = 9f
    ),
    // OK Rohfussboden: weisse Schrift im dunklen Fussbalken wie in der Skizze.
    SkizzenBeschriftung(
        "OK Rohfußboden", x = 50f, y = 174f, breite = 200f,
        ausrichtung = TextAlign.Center, farbe = Color.White, fett = true
    )
)

private val bruestungBeschriftungen = listOf(
    // OK-Brustung an der oberen Abschlusslinie (gruene Linie).
    SkizzenBeschriftung(
        "OK-Brüstung", x = -20f, y = 1f, breite = 82f,
        ausrichtung = TextAlign.End, farbe = Color(0xFF16A34A), fett = true, schriftgroesse = 9f
    ),
    SkizzenBeschriftung(
        "OK Rohfußboden", x = 50f, y = 149f, breite = 200f,
        ausrichtung = TextAlign.Center, farbe = Color.White, fett = true
    )
)

// Zeichnung mit exakt positionierten Beschriftungen: Die Skalierung
// entspricht ContentScale.Fit der Bilder (300x204 bzw. 300x179).
@Composable
private fun SkizzenBildMitText(
    ressource: Int,
    viewportBreite: Float,
    viewportHoehe: Float,
    beschriftungen: List<SkizzenBeschriftung>,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier) {
        val skale = minOf(maxWidth.value / viewportBreite, maxHeight.value / viewportHoehe)
        val startX = (maxWidth.value - viewportBreite * skale) / 2f
        val startY = (maxHeight.value - viewportHoehe * skale) / 2f
        Image(
            painter = painterResource(id = ressource),
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        beschriftungen.forEach { b ->
            val mod = Modifier
                .offset(x = (startX + b.x * skale).dp, y = (startY + b.y * skale).dp)
                .then(if (b.breite > 0f) Modifier.width((b.breite * skale).dp) else Modifier.wrapContentWidth())
            Text(
                text = b.text,
                color = b.farbe,
                fontSize = b.schriftgroesse.sp,
                fontWeight = if (b.fett) FontWeight.Bold else FontWeight.Normal,
                textAlign = b.ausrichtung,
                softWrap = false,
                maxLines = 1,
                modifier = mod
            )
        }
    }
}

@Composable
fun HoehenartKarte(
    titel: String,
    beschreibung: String,
    istAusgewaehlt: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (istAusgewaehlt) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = if (istAusgewaehlt) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = titel,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = beschreibung,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
