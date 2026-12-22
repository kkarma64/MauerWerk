package de.bauhaupt.mauerwerk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
                navigationIcon = {
                    IconButton(onClick = onZurueckClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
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
                    OutlinedButton(
                        onClick = onZurueckClick,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.back), fontSize = 16.sp)
                    }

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
                        textAlign = TextAlign.Center
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.oeffnungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
                        Card(
                            modifier = Modifier.fillMaxWidth().height(167.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.skizze_oeffnung),
                                contentDescription = stringResource(R.string.oeffnungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Text(stringResource(R.string.oeffnungsmass_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }

                    Spacer(Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.bruestungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF16A34A))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(147.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.skizze_bruestung),
                                contentDescription = stringResource(R.string.bruestungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Text(stringResource(R.string.bruestungsmass_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.oeffnungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
                        Card(
                            modifier = Modifier.fillMaxWidth().height(161.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.skizze_oeffnung),
                                contentDescription = stringResource(R.string.oeffnungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp),
                                contentScale = ContentScale.Fit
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
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.bruestungsmass_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF16A34A))
                        Card(
                            modifier = Modifier.fillMaxWidth().height(142.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.skizze_bruestung),
                                contentDescription = stringResource(R.string.bruestungsmass_title),
                                modifier = Modifier.fillMaxSize().padding(2.dp),
                                contentScale = ContentScale.Fit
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
                            color = MaterialTheme.colorScheme.error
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
