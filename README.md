# MauerWerk

*Android-App zur Berechnung von Mauerwerksschichten – Maßordnung nach DIN 4172, mit einstellbaren Fugen- und Toleranzwerten.*
*Android app for calculating masonry courses (wall layer layout) based on DIN 4172 measure order, with adjustable joint and tolerance values.*

MauerWerk führt in wenigen Schritten vom Wandaufbau zur fertigen Schichtliste:
Wandstärke → Steinformat → Höhenart (Öffnungs- oder Brüstungsmaß) →
Eingabe (Zielhöhe, Mauerwerksart, obere Fuge) → Ergebnis.

## Screenshots

| Start | Wandstärke |
|---|---|
| <img src="docs/screenshots/01-start.png" alt="Startbildschirm" width="320"> | <img src="docs/screenshots/02-wandstaerke.png" alt="Wandstärke wählen" width="320"> |

| Steinformat | Höhenart |
|---|---|
| <img src="docs/screenshots/03-steinformat.png" alt="Steinformat wählen" width="320"> | <img src="docs/screenshots/05-hoehenart.png" alt="Höhenart wählen" width="320"> |

| Maßeingabe | Ergebnis – Übersicht |
|---|---|
| <img src="docs/screenshots/07-masseingabe.png" alt="Maßeingabe" width="320"> | <img src="docs/screenshots/08-ergebnis-uebersicht.png" alt="Ergebnis Übersicht" width="320"> |

| Ergebnis – Skizze | Einstellungen |
|---|---|
| <img src="docs/screenshots/09-ergebnis-skizze.png" alt="Ergebnis Skizze" width="320"> | <img src="docs/screenshots/10-einstellungen.png" alt="Einstellungen" width="320"> |

Weitere Bilder (Steinformat-Übersicht, Schichtliste, Höhenmaße nach DIN 4172, Hilfe &
Dokumentation) liegen im Ordner [`docs/screenshots`](docs/screenshots).

## Funktionen

- **Geführter Rechner** mit Auswahlkarten, Live-Vorschau der Kennwerte
  zweispaltig ab 680 dp (Tablet/Querformat), einspaltig auf dem Handy
- **Ergebnis mit vier Bereichen:** Übersicht (Kennwerte, Abweichung zur
  Normfuge), Schichtliste, Wandskizze und PDF-Vorschau
- **Projekte speichern und verwalten** – lokal auf dem Gerät, ohne Konto
- **Einstellungen:** Helles/dunkles Design, Toleranzen für Sicht- und
  Hintermauerwerk, Mindestschnitthöhe und App-Sprache
- **12 Sprachen** in der Oberfläche (u. a. Deutsch, Englisch, Bosnisch,
  Kroatisch, Makedonisch, Polnisch, Rumänisch, Russisch, Serbisch,
  Slowenisch, Türkisch, Ukrainisch)
- **Export flexibel kombinierbar** – Bericht, Zeichnung und Daten lassen
  sich beliebig zusammenstellen und in einem Durchgang speichern oder teilen:
  - Bericht: **PDF** (Schichtliste und Daten)
  - Zeichnung: **SVG** (Vektor) oder **PNG** (Bild)
  - Daten: **XLSX** (Excel) oder **CSV** (Schichtliste)
- **Anpassungsfähiges Layout:** Navigationsleiste unten auf schmalen
  Geräten, Navigation Rail ab 600 dp Breite

## Download

Die aktuelle Version liegt unter
[Releases](../../releases/latest) als signierte APK bereit
(`MauerWerk-x.y.z.apk`).

- Vorausgesetzt wird **Android 10 oder neuer (API 29)**.
- Für ein Update die neue APK einfach über die bestehende App installieren –
  Projekte und Einstellungen bleiben erhalten (gleiche Signatur).

## Aus dem Quellcode bauen

Voraussetzungen: Android Studio (aktuelle Version) oder JDK 17+,
Android SDK 37.

```powershell
# Debug-APK bauen
.\gradlew :app:assembleDebug

# Unit-Tests
.\gradlew :app:testDebugUnitTest

# Instrumentierte Tests (Emulator/Gerät nötig)
.\gradlew :app:connectedDebugAndroidTest

# Lint
.\gradlew :app:lint

# Release-APK (signiert, wenn key.properties im Projekt-Root liegt)
.\gradlew :app:assembleRelease
```

Die Version wird zentral in `gradle.properties` gepflegt
(`mauerwerkVersionCode` / `mauerwerkVersionName`). Für eine signierte
Release-APK liegt im Projekt-Root eine `key.properties` mit
`storeFile`, `storePassword`, `keyAlias` und `keyPassword`
(diese Datei ist nicht eingecheckt); ohne sie entsteht eine unsignierte
`app-release-unsigned.apk`. In der CI wird die Signatur aus GitHub
Secrets übernommen.

## Technik

- Kotlin + Jetpack Compose (Material 3), Navigation Compose
- Einmodul-Projekt (`:app`), Gradle (Wrapper liegt bei)
- minSdk 29, targetSdk/compileSdk 37
- Keine Cloud, kein Login: Projektdaten bleiben auf dem Gerät.
  Die Internetberechtigung wird nur für die Update-Prüfung genutzt.
- CI (GitHub Actions): Build, Lint, Unit-Tests und instrumentierte
  Tests auf API 29 und 35, plus Prüfung der String-Ressourcen in allen
  Locales (`tools/check_resources.py`)

## Hinweise zur Berechnung

- Maßordnung nach **DIN 4172**; Lager- und Stoßfugen nach Steinformat.
- Toleranzen sind **eigene Vorgaben der App** und in den Einstellungen
  änderbar (Standard: Sichtmauerwerk ±1,5 mm, Hintermauerwerk ±4,0 mm;
  Mindestschnitthöhe 30 mm).
- Die Exporte (PDF/SVG/PNG/XLSX/CSV) werden auf Deutsch ausgegeben.
