#!/usr/bin/env bash
# Release-Smoke-Test (Phase 6):
# Installiert die optimierte Release-APK (R8) aus dem Build-Artefakt auf
# dem Emulator, startet die App und prueft, dass sie laeuft und im
# Vordergrund ist. Ein Startabsturz der Release-Variante (wie der
# IllegalAccessError in androidx.startup bei 1.2.0) wird so rot, obwohl
# Debug-Build und Unit-Tests gruen bleiben.
#
# Diese Datei liegt bewusst als eigene Skriptdatei im Repo: Der
# Emulator-Runner fuehrt sein "script:" zeilenweise einzeln aus,
# mehrzeilige if/for-Bloecke wuerden dabei zerreissen.
set -x

cd "${GITHUB_WORKSPACE:-.}"

SDK_ROOT="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
if [ -z "$SDK_ROOT" ]; then SDK_ROOT=/usr/local/lib/android/sdk; fi
export PATH="$SDK_ROOT/platform-tools:$SDK_ROOT/emulator:$PATH"

APK="$(find smoke-input -name 'app-release.apk' -type f | head -n 1)"
if [ -z "$APK" ]; then
  echo "::error::Keine Release-APK im Build-Artefakt gefunden."
  exit 1
fi
echo "Release-APK: $APK"

APKSIGNER=""
for CANDIDATE in "$SDK_ROOT/build-tools/36.0.0/apksigner" "$SDK_ROOT"/build-tools/*/apksigner; do
  if [ -x "$CANDIDATE" ]; then APKSIGNER="$CANDIDATE"; break; fi
done
if [ -z "$APKSIGNER" ] || ! "$APKSIGNER" verify "$APK" > /dev/null 2>&1; then
  echo "::warning::Release-APK ist nicht signiert (kein Secret verfuegbar) - Smoke-Test wird uebersprungen."
  exit 0
fi

adb wait-for-device
for ATTEMPT in $(seq 1 60); do
  BOOTED="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
  if [ "$BOOTED" = "1" ]; then break; fi
  sleep 2
done

if ! adb install -r "$APK"; then
  echo "::error::Release-APK liess sich nicht installieren."
  exit 1
fi

adb logcat -c
adb shell am start -W -n de.bauhaupt.mauerwerk/.MainActivity || true
sleep 5

adb shell screencap -p /sdcard/mauerwerk-smoke.png || true
adb pull /sdcard/mauerwerk-smoke.png ./mauerwerk-smoke.png || true
adb logcat -d > mauerwerk-smoke-logcat.txt || true

PID="$(adb shell pidof de.bauhaupt.mauerwerk 2>/dev/null | tr -d '\r' | tr -d ' ')"
if [ -z "$PID" ]; then
  echo "::error::App-Prozess laeuft nach dem Start nicht (Startabsturz?)."
  exit 1
fi

if grep -A 8 "FATAL EXCEPTION" mauerwerk-smoke-logcat.txt | grep -q "de.bauhaupt.mauerwerk"; then
  echo "::error::FATAL EXCEPTION von MauerWerk im Logcat gefunden."
  exit 1
fi

VORDERGRUND="$(adb shell dumpsys activity activities 2>/dev/null | grep -m 1 "topResumedActivity" || true)"
echo "Vordergrund: $VORDERGRUND"
case "$VORDERGRUND" in
  *de.bauhaupt.mauerwerk*) ;;
  *) echo "::error::MauerWerk ist nicht die Vordergrund-Aktivitaet."; exit 1 ;;
esac

echo "Release-Smoke-Test erfolgreich (PID $PID)."
