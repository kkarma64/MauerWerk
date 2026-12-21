package de.bauhaupt.mauerwerk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SteinformatScreen(
    wandstaerkeMm: Int,
    viewModel: MauerWerkViewModel,
    onZurueckClick: () -> Unit,
    onWeiterClick: (SteinFormat) -> Unit
) {
    val verfuegbareFormate = formateFuerWandstaerke(wandstaerkeMm)
    var ausgewaehltesFormat by remember(wandstaerkeMm) {
        mutableStateOf(viewModel.steinFormat?.takeIf { it in verfuegbareFormate } ?: verfuegbareFormate.firstOrNull())
    }
    var zeigeSvgDialog by rememberSaveable { mutableStateOf(false) }

    val locale = appLocale()
    val wandstaerkeCm = wandstaerkeMm / 10.0
    val wandZahl = if (wandstaerkeMm % 10 == 0) String.format(locale, "%d", wandstaerkeMm / 10)
        else String.format(locale, "%.1f", wandstaerkeCm)
    val wandstaerkeText = stringResource(R.string.wall_with_unit, wandZahl)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.steinformat_title)) },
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
                            ausgewaehltesFormat?.takeIf { it in verfuegbareFormate }?.let {
                                viewModel.steinFormat = it
                                onWeiterClick(it)
                            }
                        },
                        enabled = ausgewaehltesFormat in verfuegbareFormate,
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
                text = wandstaerkeText,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.steinformat_question),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { zeigeSvgDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = stringResource(R.string.svg_info_content_desc),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = stringResource(R.string.steinformat_subtitle),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (zeigeSvgDialog) {
                val context = LocalContext.current
                val svgVerfuegbar by produceState<Boolean?>(null, context.applicationContext) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { context.applicationContext.assets.open("KS-Formate.svg").use { } }.isSuccess
                    }
                }
                Dialog(
                    onDismissRequest = { zeigeSvgDialog = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .wrapContentHeight()
                            .padding(16.dp),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.svg_dialog_title),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(420.dp)
                                    .background(Color.White)
                            ) {
                                if (svgVerfuegbar == null) {
                                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                                } else if (svgVerfuegbar == false) {
                                    Text(stringResource(R.string.asset_missing), modifier = Modifier.align(Alignment.Center).padding(16.dp), color = Color.Black)
                                } else AndroidView(
                                    factory = { context ->
                                        android.webkit.WebView(context).apply {
                                            settings.loadWithOverviewMode = true
                                            settings.useWideViewPort = true
                                            settings.builtInZoomControls = true
                                            settings.displayZoomControls = false
                                            setBackgroundColor(android.graphics.Color.WHITE)
                                            loadUrl("file:///android_asset/KS-Formate.svg")
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { zeigeSvgDialog = false }) {
                                    Text(stringResource(R.string.close))
                                }
                            }
                        }
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(verfuegbareFormate) { format ->
                    SteinformatListenKarte(
                        format = format,
                        istAusgewaehlt = ausgewaehltesFormat == format,
                        onClick = {
                            ausgewaehltesFormat = format
                            viewModel.steinFormat = format
                            onWeiterClick(format)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SteinformatListenKarte(
    format: SteinFormat,
    istAusgewaehlt: Boolean,
    onClick: () -> Unit
) {
    val langName = when (format) {
        SteinFormat.DF -> stringResource(R.string.format_duennformat)
        SteinFormat.NF -> stringResource(R.string.format_normalformat)
        SteinFormat.ZWEI_DF -> stringResource(R.string.format_doppel_duennformat)
        SteinFormat.DREI_DF -> stringResource(R.string.format_dreifach_duennformat)
        SteinFormat.VIER_DF -> stringResource(R.string.format_vierfach_duennformat)
        SteinFormat.FUENF_DF -> stringResource(R.string.format_fuenffach_duennformat)
    }
    val locale = appLocale()
    val steinHoeheCm = steinDaten(format).steinhoeheMm / 10.0
    val normFugeCm = steinDaten(format).normfugeMm / 10.0

    val kurzName = when (format) {
        SteinFormat.DF -> "DF"
        SteinFormat.NF -> "NF"
        SteinFormat.ZWEI_DF -> "2DF"
        SteinFormat.DREI_DF -> "3DF"
        SteinFormat.VIER_DF -> "4DF"
        SteinFormat.FUENF_DF -> "5DF"
    }
    val modulMassCm = steinHoeheCm + normFugeCm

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
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "$kurzName – $langName",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.stone_height), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.norm_joint), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.module_dimension), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(String.format(locale, "%.1f cm", steinHoeheCm), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(String.format(locale, "%.2f cm", normFugeCm), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(String.format(locale, "%.2f cm", modulMassCm), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.width(8.dp))

            RadioButton(
                selected = istAusgewaehlt,
                onClick = onClick
            )
        }
    }
}
