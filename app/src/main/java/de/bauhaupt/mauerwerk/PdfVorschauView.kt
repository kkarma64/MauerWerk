package de.bauhaupt.mauerwerk

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed class PdfDateiZustand {
    data object Laden : PdfDateiZustand()
    data object Fehler : PdfDateiZustand()
    data class Fertig(val datei: File) : PdfDateiZustand()
}
private sealed class PdfSeiteZustand {
    data object Laden : PdfSeiteZustand()
    data object Fehler : PdfSeiteZustand()
    data class Fertig(val bild: Bitmap, val seite: Int, val anzahl: Int) : PdfSeiteZustand()
}

private fun pdfSeiteLaden(datei: File, seite: Int): PdfSeiteZustand {
    var bitmap: Bitmap? = null
    try {
        val descriptor = ParcelFileDescriptor.open(datei, ParcelFileDescriptor.MODE_READ_ONLY)
        // PdfRenderer übernimmt den Descriptor; bei Konstruktorfehler selbst schließen.
        val renderer = try { PdfRenderer(descriptor) } catch (e: Throwable) { runCatching { descriptor.close() }; throw e }
        renderer.use {
            check(seite in 0 until renderer.pageCount)
            val anzahl = renderer.pageCount
            renderer.openPage(seite).use { page ->
                bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
            return PdfSeiteZustand.Fertig(checkNotNull(bitmap), seite, anzahl)
        }
    } catch (_: Exception) {
        bitmap?.recycle()
        return PdfSeiteZustand.Fehler
    } catch (_: OutOfMemoryError) {
        bitmap?.recycle()
        return PdfSeiteZustand.Fehler
    }
}

@Composable
fun PdfVorschauView(eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis, projektName: String? = null) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val dateiZustand by produceState<PdfDateiZustand>(PdfDateiZustand.Laden, eingabe, ergebnis, projektName) {
        value = PdfDateiZustand.Laden
        value = withContext(Dispatchers.IO) {
            try { PdfDateiZustand.Fertig(MauerWerkExporter.generierePdf(appContext, eingabe, ergebnis, projektName = projektName)) }
            catch (_: Exception) { PdfDateiZustand.Fehler }
            catch (_: OutOfMemoryError) { PdfDateiZustand.Fehler }
        }
    }
    var seite by remember(eingabe, ergebnis, projektName) { mutableIntStateOf(0) }
    val datei = (dateiZustand as? PdfDateiZustand.Fertig)?.datei
    val seitenZustand by produceState<PdfSeiteZustand>(PdfSeiteZustand.Laden, datei, seite) {
        value = PdfSeiteZustand.Laden
        if (datei != null) value = withContext(Dispatchers.IO) { pdfSeiteLaden(datei, seite) }
    }
    val toastNoReader = stringResource(R.string.toast_no_pdf_reader)
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pdf_preview_title), fontSize = 18.sp,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Button(enabled = datei != null, onClick = {
                try {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", checkNotNull(datei))
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) { Toast.makeText(context, toastNoReader, Toast.LENGTH_LONG).show() }
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.open_external_reader), fontSize = 13.sp)
            }
        }
        when {
            dateiZustand is PdfDateiZustand.Fehler || seitenZustand is PdfSeiteZustand.Fehler ->
                Text(stringResource(R.string.pdf_preview_error), color = MaterialTheme.colorScheme.error)
            dateiZustand is PdfDateiZustand.Laden || seitenZustand is PdfSeiteZustand.Laden -> CircularProgressIndicator()
            else -> {
                val aktuell = seitenZustand as PdfSeiteZustand.Fertig
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = aktuell.seite > 0, onClick = { seite = aktuell.seite - 1 }) { Text(stringResource(R.string.pdf_previous)) }
                    Text(stringResource(R.string.pdf_page_count, aktuell.seite + 1, aktuell.anzahl))
                    TextButton(enabled = aktuell.seite + 1 < aktuell.anzahl, onClick = { seite = aktuell.seite + 1 }) { Text(stringResource(R.string.pdf_next)) }
                }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Image(bitmap = aktuell.bild.asImageBitmap(), contentDescription = stringResource(R.string.pdf_page_count, aktuell.seite + 1, aktuell.anzahl),
                        modifier = Modifier.fillMaxWidth().padding(8.dp))
                }
            }
        }
    }
}
