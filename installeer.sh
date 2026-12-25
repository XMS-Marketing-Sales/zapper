#!/bin/bash
# Installs Zapper and the quick-return app on one or more TVs from a Mac, over their wireless debugging:
#   bash -c "$(curl -fsSL https://raw.githubusercontent.com/XMS-Marketing-Sales/zapper/main/installeer.sh)"
# Works with the bash 3.2 that comes with macOS. Talks to the user in Dutch.
set -u

SOURCE=${ZAPPER_SOURCE:-https://github.com/XMS-Marketing-Sales/zapper/releases/latest/download}
TOOLS="$HOME/.zapper-installatie"
SERVICE=be.zapper.back/be.zapper.back.ReturnService
OLD_SERVICE=be.zapper.tv/be.zapper.tv.ReturnService

say() { printf '\n%s\n' "$1"; }
stop() { printf '\n✗ %s\n' "$1"; exit 1; }
can_ask() { { : > /dev/tty; } 2> /dev/null; }
ask() { printf '%s ' "$1" > /dev/tty; read -r answer < /dev/tty; answer=$(printf '%s' "$answer" | tr -d '[:space:]'); }

find_adb() {
  local path
  for path in "$(command -v adb)" "$HOME/Downloads/platform-tools/adb" "$TOOLS/platform-tools/adb"; do
    if [ -n "$path" ] && "$path" version > /dev/null 2>&1; then ADB=$path; return; fi
  done
  [ "$(uname)" = Darwin ] || stop "Het hulpprogramma adb ontbreekt op deze computer."
  say "Ik haal het installatieprogramma van Google op (één keer nodig)…"
  mkdir -p "$TOOLS"
  curl -fL# -o "$TOOLS/tools.zip" https://dl.google.com/android/repository/platform-tools-latest-darwin.zip &&
    unzip -qo "$TOOLS/tools.zip" -d "$TOOLS" || stop "Ophalen is mislukt. Controleer het internet en probeer opnieuw."
  rm -f "$TOOLS/tools.zip"
  ADB="$TOOLS/platform-tools/adb"
}

# Every connected TV once; the same TV can be connected under two names.
connected() {
  local device serial seen=" "
  "$ADB" devices < /dev/null 2> /dev/null | awk -F'\t' '$2 == "device" { print $1 }' | while IFS= read -r device; do
    serial=$("$ADB" -s "$device" shell getprop ro.serialno < /dev/null | tr -d '\r')
    case "$seen" in *" $serial "*) continue ;; esac
    seen="$seen$serial "
    # Not a phone that happens to be connected as well.
    "$ADB" -s "$device" shell pm has-feature android.software.leanback < /dev/null | grep -q true || continue
    printf '%s\n' "$device"
  done
}

pair() {
  local before
  before=$(connected | grep -c .)
  say "Zet op de tv dit klaar:
  1. Instellingen > Systeem > Info, en druk 7 keer op 'Build van Android TV OS'.
  2. Instellingen > Systeem > Opties voor ontwikkelaars > Draadloze foutopsporing: aanzetten.
  3. Kies daar 'Apparaat koppelen met koppelingscode' en laat dat scherm openstaan.
De Mac en de tv moeten op dezelfde wifi zitten."
  ask "Welk IP-adres met poort staat op dat scherm (bijvoorbeeld 192.168.1.30:41234)?"
  local address=$answer
  ask "Welke koppelingscode van 6 cijfers staat er?"
  "$ADB" pair "$address" "$answer" < /dev/null | grep -q "Successfully paired" ||
    { say "✗ Koppelen is mislukt. De code en de poort veranderen telkens: open het scherm op de tv opnieuw."; return 1; }
  sleep 5
  if [ "$(connected | grep -c .)" -le "$before" ]; then
    ask "Gekoppeld. Ga op de tv één keer terug. Welk adres met poort staat nu bij 'IP-adres en poort'?"
    "$ADB" connect "$answer" < /dev/null
    sleep 2
  fi
}

find_adb
"$ADB" start-server > /dev/null 2>&1
sleep 3
[ -n "$(connected)" ] || pair
while can_ask; do
  say "Verbonden tv's:"
  connected | while IFS= read -r device; do
    printf '  %s\n' "$("$ADB" -s "$device" shell settings get global device_name < /dev/null | tr -d '\r')"
  done
  ask "Nog een tv op deze wifi toevoegen? (j/n)"
  case "$answer" in j* | J*) pair ;; *) break ;; esac
done
TVS=$(connected)
[ -n "$TVS" ] || stop "Ik krijg geen verbinding met de tv. Zet Draadloze foutopsporing op de tv uit en weer aan, en begin opnieuw."
tv() { "$ADB" -s "$TV" "$@" < /dev/null; }

FILES=$(mktemp -d) || stop "Er is geen plaats voor tijdelijke bestanden."
trap 'rm -rf "$FILES"' EXIT
for app in zapper-terug.apk zapper.apk; do
  curl -fsSL -o "$FILES/$app" "$SOURCE/$app" || stop "Ophalen van Zapper is mislukt. Controleer het internet en probeer opnieuw."
done
install() {
  local result
  result=$(tv install -r "$FILES/$1" 2>&1)
  case "$result" in *Success*) echo "✓ $2 is geïnstalleerd." ;; *) echo "✗ $2 installeren is mislukt: $result"; return 1 ;; esac
}

set_up() {
  say "$(tv shell settings get global device_name | tr -d '\r') ($(tv shell getprop ro.product.model | tr -d '\r')):"
  install zapper-terug.apk "Snel terug" || return 1
  install zapper.apk "Zapper" || return 1

  # Lets Zapper install its own new versions, which it does while nobody is using it.
  tv shell appops set be.zapper.tv REQUEST_INSTALL_PACKAGES allow

  # Switch on quick return next to the accessibility services that are already on; the one in Zapper 1.1 is gone.
  say "Snel terug wordt aangezet…"
  local current keep switched
  current=$(tv shell settings get secure enabled_accessibility_services | tr -d '\r')
  [ "$current" = null ] && current=
  keep=$(printf '%s' "$current" | tr ':' '\n' | grep -v -e "^$SERVICE$" -e "^$OLD_SERVICE$" -e '^$' | tr '\n' ':')
  tv shell settings put secure enabled_accessibility_services "'$keep$SERVICE'"
  tv shell settings put secure accessibility_enabled 1
  sleep 3
  switched=no
  case "$(tv shell settings get secure enabled_accessibility_services)" in *"$SERVICE"*) switched=yes ;; esac

  tv shell am start -n be.zapper.tv/.MainActivity > /dev/null
  if [ $switched = yes ]; then
    say "✓ Klaar. Zapper staat open op de tv. Druk in een andere app twee keer snel op Terug, of hou Terug ingedrukt, om terug te keren."
  else
    say "Zapper is klaar, maar Snel terug staat nog uit. Zet het aan op de tv: Instellingen > Systeem > Toegankelijkheid > Zapper: snel terug."
  fi
}

failed=0
while IFS= read -r TV; do set_up || failed=1; done <<< "$TVS"
say "Zet nu op elke tv 'Draadloze foutopsporing' weer uit. Zapper mag voortaan zelf zijn nieuwe versies installeren."

exit $failed
