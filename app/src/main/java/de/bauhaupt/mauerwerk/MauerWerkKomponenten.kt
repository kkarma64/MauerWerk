package de.bauhaupt.mauerwerk

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.bauhaupt.mauerwerk.ui.theme.SandTileDark
import de.bauhaupt.mauerwerk.ui.theme.SandTileLight

/**
 * Wiederverwendbare MauerWerk-Komponenten nach der MauerMenge-Designvorlage
 * (Phase 1b-1). Farben kommen aus den Theme-Rollen (Phase 1a), Radien aus
 * MaterialTheme.shapes.
 */

/** 44x44-dp-Sandkachel (Radius 12 dp) mit 22-dp-Icon in Primaerfarbe. */
@Composable
fun Sandkachel(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val kachelfarbe = if (isSystemInDarkTheme()) SandTileDark else SandTileLight
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(kachelfarbe),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** Abschnittstitel mit Sandkachel links, Titel rechts, optionaler Unterzeile darunter. */
@Composable
fun AbschnittTitel(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    untertitel: String? = null
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Sandkachel(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text = text, style = MaterialTheme.typography.titleMedium)
            if (untertitel != null) {
                Spacer(Modifier.padding(top = 4.dp))
                Text(
                    text = untertitel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Sichtbare "Zuruick"-Textaktion fuer die TopAppBar (oben rechts), min. 48 dp hoch. */
@Composable
fun ZurueckTextAktion(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.back))
    }
}

/** Kartenflaeche nach Vorlage (Hell weiss / Dunkel Kartenflaeche), Radius 16 dp aus dem Theme. */
@Composable
fun MauerWerkKarte(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val farben = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            colors = farben
        ) { content() }
    } else {
        Card(
            modifier = modifier,
            shape = MaterialTheme.shapes.medium,
            colors = farben
        ) { content() }
    }
}

/** Primaeraktion mit mindestens 48 dp Touchhoehe. */
@Composable
fun MauerWerkPrimaerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled
    ) {
        Text(text)
    }
}
