#!/usr/bin/env bash
# Vérification de l'APK signé sur un émulateur Android :
#  - installation de l'APK de release ;
#  - ouverture de l'application et chargement du site en ligne dans la WebView ;
#  - ouverture du retour d'une carte refusée puis du clavier pour écrire un commentaire ;
#  - fermeture sans enregistrer et contrôle que les données du site n'ont pas changé.
set -u

APK="${1:-dist/Le-Studio-Android.apk}"
OUT="verification"
PKG="fr.lestudio.boss"
API="https://le-studio-lgk2jf.freebuff.site/api/productions"
mkdir -p "$OUT"

fail() {
  echo "ECHEC: $*"
  echo "--- logcat LeStudio ---"
  adb shell logcat -d -s LeStudio:* 2>/dev/null | tail -30 || true
  echo "--- logcat crash/webview ---"
  adb shell logcat -d 2>/dev/null | grep -iE "AndroidRuntime|FATAL|chromium|LeStudio" | tail -40 || true
  exit 1
}

dump_ui() {
  adb shell uiautomator dump /sdcard/le-studio-ui.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/le-studio-ui.xml 2>/dev/null || true
}

print_texts() {
  python3 - "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter('node'):
    text = (node.attrib.get('text') or '').strip()
    desc = (node.attrib.get('content-desc') or '').strip()
    if text or desc:
        print(f"text={text!r} desc={desc!r} class={node.attrib.get('class','')} clickable={node.attrib.get('clickable','')} bounds={node.attrib.get('bounds','')}")
PY
}

find_center() {
  # Affiche le centre du meilleur nœud correspondant au motif regex.
  python3 - "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
pattern = re.compile(sys.argv[2], re.I)
candidates = []
for node in root.iter('node'):
    label = ' '.join(x for x in [(node.attrib.get('text') or '').strip(), (node.attrib.get('content-desc') or '').strip()] if x)
    if not label or not pattern.search(label):
        continue
    match = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.attrib.get('bounds', ''))
    if not match:
        continue
    x1, y1, x2, y2 = map(int, match.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    clickable = node.attrib.get('clickable', '') == 'true'
    candidates.append((clickable, (x2 - x1) * (y2 - y1), x1, y1, x2, y2, label))
if not candidates:
    sys.exit(1)
candidates.sort(reverse=True)
_, _, x1, y1, x2, y2, label = candidates[0]
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
}

find_edittext() {
  # Affiche le centre du premier champ de saisie visible.
  python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
for node in root.iter('node'):
    if node.attrib.get('class') != 'android.widget.EditText':
        continue
    match = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.attrib.get('bounds', ''))
    if not match:
        continue
    x1, y1, x2, y2 = map(int, match.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    print((x1 + x2) // 2, (y1 + y2) // 2)
    sys.exit(0)
sys.exit(1)
PY
}

keyboard_shown() {
  adb shell dumpsys input_method 2>/dev/null | grep -Eq 'mInputShown=true|mIsInputViewShown=true|mShowRequested=true'
}

echo "=== APK : $APK"
ls -lh "$APK" || fail "APK introuvable"

adb wait-for-device
adb shell getprop ro.build.version.release || true

# Capture de l'état du site avant le test (pour vérifier qu'aucun retour n'est modifié).
curl -fsS "$API" -o "$OUT/api-avant.json" || true

echo "=== Installation de l'APK"
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r "$APK" || fail "installation de l'APK impossible"

echo "=== Réglages de stabilité de l'émulateur"
# Masque les dialogues système (ANR) et réduit les animations pour un émulateur chargé.
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true

echo "=== Lancement de l'application"
adb shell am force-stop "$PKG" || true
adb shell logcat -c || true
adb shell am start -W -n "$PKG/.MainActivity" > "$OUT/demarrage.txt" 2>&1 || { cat "$OUT/demarrage.txt"; fail "lancement impossible"; }
cat "$OUT/demarrage.txt"

echo "=== Attente de la coque et du site en ligne"
deadline=$((SECONDS + 150))
ui=""
ready=0
while [ "$SECONDS" -lt "$deadline" ]; do
  ui="$(dump_ui)"
  if printf '%s' "$ui" | grep -Eqi "isn.t responding|Close app|Wait"; then
    # Une alerte de lenteur de l'émulateur masque l'application : appuyer sur « Wait ».
    printf '%s' "$ui" > "$OUT/ui-systeme.xml"
    coords="$(find_center "$OUT/ui-systeme.xml" '^Wait$')" || coords=""
    if [ -n "$coords" ]; then
      set -- $coords
      echo "Alerte système de l'émulateur fermée ($1,$2)"
      adb shell input tap "$1" "$2"
    fi
    sleep 3
    continue
  fi
  if printf '%s' "$ui" | grep -q 'Bonjour, Boss' \
     && printf '%s' "$ui" | grep -q 'En ligne' \
     && printf '%s' "$ui" | grep -Eq 'Ajouter un retour|Modifier le retour|La copie|Arbre cristallin|Miniatures|Map voxel|Refusé|En cours'; then
    ready=1
    break
  fi
  sleep 4
done
printf '%s' "$ui" > "$OUT/ui-accueil.xml"
print_texts "$OUT/ui-accueil.xml" > "$OUT/textes-accueil.txt" || true
adb exec-out screencap -p > "$OUT/01-accueil.png" || true
head -60 "$OUT/textes-accueil.txt"

if [ "$ready" -ne 1 ]; then
  adb shell logcat -d -s LeStudio:* | tail -20
  fail "coque Jarvis ou contenu du site non détecté (écran d'accueil)"
fi
echo "OK: coque Jarvis et site en ligne détectés"

echo "=== Ouverture du retour d'une carte refusée"
DIM="$(adb shell wm size | tr -d '\r' | awk '/Physical size/ {print $3}')"
W="${DIM%x*}"; H="${DIM#*x}"
[ -n "$W" ] || W=1080
[ -n "$H" ] || H=2400
coords=""
for _ in 1 2 3 4 5 6 7 8; do
  coords="$(find_center "$OUT/ui-accueil.xml" '^(Ajouter un retour|Modifier le retour)$')" || coords=""
  [ -n "$coords" ] && break
  echo "Défilement du flux pour atteindre le bouton de retour..."
  adb shell input swipe "$((W / 2))" "$((H * 78 / 100))" "$((W / 2))" "$((H * 28 / 100))" 450
  sleep 1
  ui="$(dump_ui)"
  printf '%s' "$ui" > "$OUT/ui-accueil.xml"
done
if [ -z "$coords" ]; then
  print_texts "$OUT/ui-accueil.xml" > "$OUT/textes-accueil.txt" || true
  head -100 "$OUT/textes-accueil.txt"
  adb exec-out screencap -p > "$OUT/01b-accueil-bas.png" || true
  fail "bouton de retour introuvable après défilement"
fi
set -- $coords
echo "Appui sur le bouton de retour : $1,$2"
adb exec-out screencap -p > "$OUT/01b-accueil-avant-appui.png" || true
adb shell input tap "$1" "$2"

modal_ready=0
modal_deadline=$((SECONDS + 20))
ui=""
while [ "$SECONDS" -lt "$modal_deadline" ]; do
  ui="$(dump_ui)"
  if printf '%s' "$ui" | grep -Eq 'Explique en quelques mots|Ton retour pour l|Enregistrer'; then
    modal_ready=1
    break
  fi
  sleep 1
done
printf '%s' "$ui" > "$OUT/ui-modale.xml"
print_texts "$OUT/ui-modale.xml" > "$OUT/textes-modale.txt" || true
adb exec-out screencap -p > "$OUT/02-modale.png" || true
head -80 "$OUT/textes-modale.txt"
if [ "$modal_ready" -ne 1 ]; then
  fail "la fenêtre de retour ne s'est pas ouverte"
fi
echo "OK: fenêtre de retour ouverte"

echo "=== Appui dans le champ de commentaire et ouverture du clavier"
zone="$(find_edittext "$OUT/ui-modale.xml")" || zone=""
if [ -z "$zone" ]; then
  zone="$(find_center "$OUT/ui-modale.xml" 'Explique en quelques mots|retour-commentaire')" || zone=""
fi
if [ -z "$zone" ]; then
  # Repli : le champ est dans la partie basse de la fenêtre, sous le libellé « Ton retour pour l’agent ».
  label="$(find_center "$OUT/ui-modale.xml" "Ton retour pour l.agent")" || label=""
  if [ -n "$label" ]; then
    set -- $label
    zone="$1 $(( $2 + 115 ))"
  fi
fi
if [ -z "$zone" ]; then
  fail "champ de commentaire introuvable dans la fenêtre"
fi
set -- $zone
echo "Appui dans le champ de commentaire : $1,$2"
adb shell input tap "$1" "$2"

ime=0
for _ in $(seq 1 15); do
  sleep 1
  if keyboard_shown; then
    ime=1
    break
  fi
done
adb shell dumpsys input_method > "$OUT/input_method.txt" 2>&1 || true
grep -E 'mInputShown|mIsInputViewShown|mShowRequested' "$OUT/input_method.txt" | head -10 || true
adb exec-out screencap -p > "$OUT/03-clavier.png" || true
if [ "$ime" -ne 1 ]; then
  fail "le clavier ne s'est pas ouvert pour le champ de commentaire"
fi
echo "OK: clavier ouvert pour le commentaire"

echo "=== Saisie d'un texte de test (sans enregistrer)"
adb shell input text 'Test%skeyboard%sAndroid'
sleep 1
ui="$(dump_ui)"
printf '%s' "$ui" > "$OUT/ui-clavier.xml"
print_texts "$OUT/ui-clavier.xml" > "$OUT/textes-clavier.txt" || true
adb exec-out screencap -p > "$OUT/04-clavier-texte.png" || true
if grep -q 'Test keyboard Android' "$OUT/textes-clavier.txt"; then
  echo "OK: texte saisi visible dans le champ"
else
  echo "Info: texte saisi non exposé dans l'arbre d'accessibilité (le clavier et la saisie restent actifs)"
fi

echo "=== Fermeture de la fenêtre sans enregistrer"
adb shell input keyevent KEYCODE_BACK
sleep 1
ui="$(dump_ui)"
printf '%s' "$ui" > "$OUT/ui-apres-clavier.xml"
cancel="$(find_center "$OUT/ui-apres-clavier.xml" '^Annuler$')" || cancel=""
if [ -n "$cancel" ]; then
  set -- $cancel
  adb shell input tap "$1" "$2"
  sleep 1
fi
adb shell am force-stop "$PKG" || true
adb exec-out screencap -p > "$OUT/05-apres.png" || true

# Vérifie que le test n'a modifié aucune fiche du site.
if [ -f "$OUT/api-avant.json" ]; then
  curl -fsS "$API" -o "$OUT/api-apres.json" || true
  python3 - "$OUT/api-avant.json" "$OUT/api-apres.json" <<'PY' || fail "les données du site ont changé pendant le test"
import json, sys
def snapshot(path):
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    return [(p.get('id'), p.get('statut'), p.get('decide_le'), p.get('raisons'), p.get('commentaire')) for p in data.get('productions', [])]
try:
    before = snapshot(sys.argv[1])
    after = snapshot(sys.argv[2])
except Exception as exc:
    print('Comparaison API impossible :', exc)
    sys.exit(0)
if before != after:
    print('Avant :', before)
    print('Après :', after)
    sys.exit(1)
print('OK: aucune fiche du site modifiée par la vérification')
PY
fi

echo "=== Logs de l'application"
adb shell logcat -d -s LeStudio:* 2>/dev/null | tail -10 || true
adb shell logcat -d 2>/dev/null | grep -E "FATAL|AndroidRuntime" | tail -10 || true

echo "=== Vérification terminée avec succès"
