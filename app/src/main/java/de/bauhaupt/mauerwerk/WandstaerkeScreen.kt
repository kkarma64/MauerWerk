package de.bauhaupt.mauerwerk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WandstaerkeScreen(
    viewModel: MauerWerkViewModel,
    onZurueckClick: () -> Unit,
    onWeiterClick: (Int) -> Unit
) {
    var ausgewaehlteWandstaerke by remember { mutableStateOf(viewModel.wandstaerkeMm) }

    val wandstaerken = listOf(115, 175, 240, 300)

    val handleBack: () -> Unit = {
        if (viewModel.isEditing) {
            viewModel.reset()
        }
        onZurueckClick()
    }

    BackHandler(onBack = handleBack)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.wandstaerke_title)) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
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
                        onClick = handleBack,
                        modifier = Modifier.weight(1f).height(56.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.back), fontSize = 16.sp)
                    }

                    Button(
                        onClick = { ausgewaehlteWandstaerke?.let { onWeiterClick(it) } },
                        enabled = ausgewaehlteWandstaerke != null,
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.wandstaerke_question),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(wandstaerken) { dicke ->
                    WandstaerkeKarte(
                        dickeMm = dicke,
                        istAusgewaehlt = ausgewaehlteWandstaerke == dicke,
                        onClick = {
                            ausgewaehlteWandstaerke = dicke
                            viewModel.wandstaerkeMm = dicke
                            if (viewModel.steinFormat !in formateFuerWandstaerke(dicke)) viewModel.steinFormat = null
                            onWeiterClick(dicke)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WandstaerkeKarte(
    dickeMm: Int,
    istAusgewaehlt: Boolean,
    onClick: () -> Unit
) {
    val dickeCm = dickeMm / 10.0
    val dickeText = if (dickeCm % 1.0 == 0.0) {
        "${dickeCm.toInt()},0 cm"
    } else {
        "${dickeCm.toString().replace(".", ",")} cm"
    }

    val formateListe = formateFuerWandstaerke(dickeMm)
    val possibleFormatsPrefix = stringResource(R.string.possible_formats)
    val formateText = possibleFormatsPrefix + formateListe.joinToString(", ") { format ->
        when (format) {
            SteinFormat.DF -> " DF"
            SteinFormat.NF -> " NF"
            SteinFormat.ZWEI_DF -> " 2DF"
            SteinFormat.DREI_DF -> " 3DF"
            SteinFormat.VIER_DF -> " 4DF"
            SteinFormat.FUENF_DF -> " 5DF"
        }
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (istAusgewaehlt) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = if (istAusgewaehlt) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = dickeText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = formateText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(8.dp))

            RadioButton(
                selected = istAusgewaehlt,
                onClick = onClick
            )
        }
    }
}
