package de.bauhaupt.mauerwerk.ui.theme

import androidx.compose.ui.graphics.Color

// Farbrollen nach MauerMenge-Designvorlage, Abschnitt 2.
// Die ersten Bloecke sind die vorgegebenen Werte (Hell/Dunkel).
// Abgeleitete Rollen sind als Annahme markiert und nah an den Vorgaben gehalten.

/** Hintergrund: Hell #F4F6F8 / Dunkel #14191E */
val BackgroundLight = Color(0xFFF4F6F8)
val BackgroundDark = Color(0xFF14191E)

/** Kartenflaeche: Hell #FFFFFF / Dunkel #1F262D */
val CardLight = Color(0xFFFFFFFF)
val CardDark = Color(0xFF1F262D)

/** Haupttext: Hell #17212A / Dunkel #EDF1F4 */
val TextPrimaryLight = Color(0xFF17212A)
val TextPrimaryDark = Color(0xFFEDF1F4)

/** Sekundaertext: Hell #444F58 / Dunkel #C6D0D8 */
val TextSecondaryLight = Color(0xFF444F58)
val TextSecondaryDark = Color(0xFFC6D0D8)

/** Dezente Kontur: Hell #C6CDD3 / Dunkel #51606B */
val OutlineLight = Color(0xFFC6CDD3)
val OutlineDark = Color(0xFF51606B)

/** Primaeraktion / aktive Navigation: Hell #8B5C00 (Ocker) / Dunkel #FFC66D */
val PrimaryLight = Color(0xFF8B5C00)
val PrimaryDark = Color(0xFFFFC66D)

/** Text/Icon auf Primaerfarbe: Hell #FFFFFF / Dunkel #382400 */
val OnPrimaryLight = Color(0xFFFFFFFF)
val OnPrimaryDark = Color(0xFF382400)

/** Sandflaeche fuer Piktogrammkacheln: Hell #F0E4CF / Dunkel #4D3F2A */
val SandTileLight = Color(0xFFF0E4CF)
val SandTileDark = Color(0xFF4D3F2A)

/** Akzentflaeche: Hell #FFE1A1 / Dunkel #543800 */
val AccentLight = Color(0xFFFFE1A1)
val AccentDark = Color(0xFF543800)

/** Gruener Ergebnis-/Statusakzent: Hell #376748 / Dunkel #A9D4B4 */
val GreenAccentLight = Color(0xFF376748)
val GreenAccentDark = Color(0xFFA9D4B4)

// ---- Abgeleitet (Annahme), keine Vorlage-Werte ----

/** Neutral-warmer Sekundaerton, aus Sand/Ocker abgegraut. */
val SecondaryLight = Color(0xFF776A58)
val SecondaryDark = Color(0xFFC9B995)
val OnSecondaryDark = Color(0xFF3A2E18)
val SecondaryContainerLight = Color(0xFFEDE6DA)
val OnSecondaryContainerLight = Color(0xFF2E2A20)

/** surfaceVariant zwischen Hintergrund und Kontur. */
val SurfaceVariantLight = Color(0xFFE7EBEE)
val SurfaceVariantDark = Color(0xFF2A343F)

/** Leichte Kontur (heller als Outline), aus den Hintergrundtoenen abgeleitet. */
val OutlineVariantLight = Color(0xFFD8DFE6)
val OutlineVariantDark = Color(0xFF3B4853)

/** Container-Abstufungen aus Hintergrund-/Kartenfarbe abgeleitet. */
val SurfaceContainerLight = Color(0xFFEEF2F5)
val SurfaceContainerHighLight = Color(0xFFE6EBEF)
val SurfaceContainerHighestLight = Color(0xFFDEE5EB)
val SurfaceContainerDark = Color(0xFF232D36)
val SurfaceContainerHighDark = Color(0xFF29333E)
val SurfaceContainerHighestDark = Color(0xFF313C47)

/** Gruen-Container: helle Aufhellung bzw. vorgegebener dunkler Akzentton. */
val TertiaryContainerLight = Color(0xFFD9E8DD)
val OnTertiaryContainerLight = Color(0xFF17301F)
val OnTertiaryContainerDark = Color(0xFFDDF0E3)
val OnTertiaryDark = Color(0xFF0F2B1A)

/** Standard Material-Fehlerfarben (nicht in der Vorlage enthalten). */
val ErrorLight = Color(0xFFBA1C1C)
val ErrorContainerLight = Color(0xFFF9DEDC)
val OnErrorContainerLight = Color(0xFF410E0B)
val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)
