# Le Studio pour Android — application mobile

L'application Android du Boss : la même coque sombre façon « Jarvis » que la version Windows autour du poste de pilotage **Le Studio**, sur téléphone Android.

- **Téléchargement direct (HTTPS)** : <https://github.com/JustThOriX/le-studio-android/releases/latest/download/Le-Studio-Android.apk>
- **Dépôt et code source** : <https://github.com/JustThOriX/le-studio-android>
- **Site affiché** : <https://le-studio-lgk2jf.freebuff.site/>
- **Nom sur le téléphone** : Le Studio (`fr.lestudio.boss`), Android 8.0 ou plus récent.

## Le site en ligne est la seule source du contenu

Comme l'application Windows, l'application Android **ne recopie jamais le site dans l'APK**. Au lancement, elle charge **toujours la version en ligne** de <https://le-studio-lgk2jf.freebuff.site/> dans une `WebView`.

Conséquence : **chaque mise à jour du site est immédiatement dans l'application installée**, sans réinstaller l'APK ni publier une nouvelle version Android. Un appui sur **Actualiser**, un redémarrage de l'application ou une reconnexion suffit pour voir la dernière version du site. Les cartes, les filtres, les compteurs, les décisions Valider / Refuser avec leurs raisons et commentaire, le détail et la page `/ajouter` sont ceux du site, sans modification.

L'APK ne doit être reconstruit et réinstallé que si la **coque Android elle-même** change (bandeau, code Kotlin/Java, icône). La clé de signature reste la même pour que le téléphone accepte la nouvelle version par-dessus l'ancienne.

## Ce que fait l'application

- **Habillage Jarvis natif** : fond noir profond (`#04070D`), disque lumineux animé dessiné par `ReactorView` (anneaux bleu cyan `#38BDF8` et cyan `#22D3EE` en rotation lente, cœur qui respire, rouge froid hors ligne), salutation « Bonjour, Boss » en Rajdhani, heure et libellés en Share Tech Mono, pastille d'état **Connexion… / En ligne / Hors ligne** et bouton **Actualiser** bleu cyan.
- **Poste de pilotage au centre** : la `WebView` occupe tout l'espace sous le bandeau et charge le site en ligne. Elle reste pleinement utilisable : cartes, filtres, compteurs, modales de refus, détail, `/ajouter`.
- **Clavier du téléphone** : la fenêtre passe en `adjustResize` et applique l'espace du clavier (insets IME). Quand le Boss touche le champ « Ton retour pour l'agent », le clavier s'ouvre, la fenêtre de refus reste visible au-dessus du clavier et le champ peut défiler normalement.
- **Hors ligne** : si le site ne répond plus, l'écran « Connexion au Studio interrompue » apparaît avec le bouton **Réessayer maintenant**. La reconnexion est retentée automatiquement toutes les 12 secondes ; quand le site répond, il est rechargé automatiquement. Une vérification de fond est aussi faite toutes les 20 secondes quand le site est affiché.
- **Actualiser** : recharge le site dans la WebView (ou relance le chargement si l'on est hors ligne).
- **Liens externes** : les liens du site qui sortent de `le-studio-lgk2jf.freebuff.site` s'ouvrent dans le navigateur par défaut. La WebView reste sur le site.
- **Mode sombre forcé** : thème sombre fixe, sans barre d'action, avec le contenu derrière les barres système. La barre d'état et la barre de navigation restent aux couleurs du téléphone, sur fond sombre.
- **Retour système** : revient en arrière dans l'historique de la WebView s'il y a une page précédente, sinon quitte l'application.
- **Sécurité** : seule la permission Internet est demandée ; HTTPS strict, contenu mixte refusé, accès fichiers désactivé, aucun pont JavaScript exposé au site, débogage WebView désactivé dans l'APK de release.

## Installation côté Boss

1. Sur le téléphone Android, ouvrir le lien de téléchargement : <https://github.com/JustThOriX/le-studio-android/releases/latest/download/Le-Studio-Android.apk>.
2. Ouvrir le fichier téléchargé (barre de notifications ou dossier **Téléchargements**).
3. Si Android demande d'autoriser l'installation depuis cette application (Chrome, Fichiers…), activer **Autoriser depuis cette source**, puis revenir et choisir **Installer**.
4. Si Google Play Protect affiche un avertissement (« application inconnue » ou « non sécurisée »), choisir **Plus de détails** puis **Installer quand même**. L'APK est signé avec une clé simple hors Play Store, ce qui est normal pour cette installation directe.
5. Ouvrir **Le Studio** depuis l'écran d'accueil. La première ouverture a besoin d'une connexion Internet.

Rien d'autre à installer : ni ordinateur, ni clé, ni base de données. L'application s'appelle **Le Studio** sur le téléphone. Elle nécessite Android 8.0 (API 26) ou plus récent et cible Android 15 (API 35).

Pour une nouvelle version de l'APK, télécharger le nouveau `Le-Studio-Android.apk` et l'installer par-dessus l'ancienne : Android accepte la mise à jour tant que la clé de signature est la même. En cas de perte de la clé, il faut désinstaller l'ancienne application avant d'installer la nouvelle.

## Mises à jour

- **Contenu du Studio** : automatique et immédiat, car l'application affiche le site en ligne. Aucune réinstallation n'est nécessaire après une modification des cartes, de l'API ou du design du site.
- **Coque Android** : reconstruire l'APK (voir ci-dessous) et le publier sur une nouvelle release GitHub. Les applications déjà installées n'ont pas besoin d'être mises à jour pour voir le site ; l'APK ne change que la coque, le bandeau et ses comportements natifs.

## Reconstruire l'APK

Prérequis sur la machine de construction :

- JDK 17 ou plus récent (testé avec JDK 21) ;
- **Gradle 8.9** ;
- SDK Android avec les outils en ligne de commande, la plateforme **Android 35** (`platforms;android-35`) et **Build-Tools 35.0.0** (`build-tools;35.0.0`).

Avec le SDK dans `$ANDROID_HOME` (ou un fichier `local.properties` contenant `sdk.dir=...`) :

```bash
cd android
export ANDROID_HOME=/chemin/vers/android-sdk
gradle :app:assembleRelease
```

L'APK signé est produit ici :

```text
app/build/outputs/apk/release/Le-Studio-Android.apk
```

Le projet utilise Gradle 8.9 et Android Gradle Plugin 8.7.3. Pour un build de mise au point (paquet séparé `fr.lestudio.boss.debug`, installable à côté de la version normale) :

```bash
gradle :app:assembleDebug
# app/build/outputs/apk/debug/Le-Studio-Android-debug.apk
```

Vérifier la signature et l'identité de l'APK :

```bash
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs \
  app/build/outputs/apk/release/Le-Studio-Android.apk
"$ANDROID_HOME/build-tools/35.0.0/aapt2" dump badging \
  app/build/outputs/apk/release/Le-Studio-Android.apk | head -20
```

### Clé de signature

La clé de signature simple pour l'installation par le Boss est fournie dans le projet :

- `keystore/le-studio-android.jks` (alias `le-studio`) ;
- `keystore.properties` (chemins et mots de passe).

Ce n'est **pas** une clé de publication Play Store : elle est volontairement simple et présente dans le dépôt pour que chaque reconstruction locale ou GitHub Actions produise un APK accepté en mise à jour par le téléphone. Le certificat est `CN=Le Studio, OU=Bureau du Boss, O=Le Studio, L=Paris, C=FR`. Ne pas la régénérer sans raison : une nouvelle clé empêcherait l'installation par-dessus l'ancienne application.

## Construction et vérification automatiques (GitHub Actions)

Le workflow `.github/workflows/android.yml` se déclenche sur poussée sur `main`, manuellement (`workflow_dispatch`) et sur publication d'une release GitHub (`release: published`).

1. **`build`** : installe Java 21, Gradle 8.9 et le SDK Android, construit l'APK de release signé avec `gradle :app:assembleRelease`, vérifie la signature avec `apksigner` et le nom du paquet avec `aapt2`, puis publie `Le-Studio-Android.apk` comme artefact.
2. **`verify`** : démarre un émulateur Android 15 (profil Pixel 6), installe **l'APK de release signé**, lance l'application et vérifie automatiquement :
   - la coque Jarvis (« Bonjour, Boss », état « En ligne ») et le chargement du site en ligne (cartes visibles dans la WebView) ;
   - l'ouverture du retour d'une carte refusée (« Ajouter un retour » / « Modifier le retour ») ;
   - l'appui dans le champ de commentaire, l'ouverture réelle du clavier (`dumpsys input_method`), la saisie d'un texte de test, puis la fermeture sans enregistrer ;
   - que les données du site n'ont pas été modifiées par le test.
   Les captures d'écran sont publiées dans l'artefact `Le-Studio-Android-verification`.
3. **`release`** (sur release publiée uniquement) : envoie `Le-Studio-Android.apk` sur la release GitHub avec `gh release upload`.

### Publier une nouvelle version de l'APK

1. Dans `android/` (racine du dépôt `le-studio-android`), incrémenter `versionCode` et `versionName` dans `app/build.gradle`.
2. Committer et pousser sur `main` : le workflow construit et vérifie l'APK.
3. Créer une **release publiée** sur un tag `vX.Y.Z` (par exemple `v1.0.1`). Le workflow reconstruit, revérifie et attache `Le-Studio-Android.apk` à la release.
4. Le lien direct reste le même : `https://github.com/JustThOriX/le-studio-android/releases/latest/download/Le-Studio-Android.apk`.

> Le workflow est prévu pour être exécuté à la racine du dépôt `le-studio-android`, qui reprend le contenu du dossier `android/` de ce projet (comme `desktop/` pour `le-studio-desktop`).

## Architecture du code

```text
android/
├─ settings.gradle, build.gradle, gradle.properties   Gradle 8.9
├─ keystore/le-studio-android.jks            clé de signature simple (hors Play Store)
├─ keystore.properties
├─ artwork/                                  sources SVG de l'icône
├─ scripts/verify-emulator.sh                vérification automatique sur émulateur
├─ .github/workflows/android.yml             build, vérification, publication release
└─ app/
   ├─ build.gradle
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/fr/lestudio/boss/
      │  ├─ MainActivity.java                coque, WebView en ligne, état, hors ligne, clavier
      │  └─ ReactorView.java                 disque lumineux animé (canvas)
      └─ res/
         ├─ layout/activity_main.xml         bandeau Jarvis, WebView, voile Connexion/Hors ligne
         ├─ values/ + values-v31/            thème sombre, textes, couleurs, écran de démarrage
         ├─ font/                             Rajdhani SemiBold et Share Tech Mono embarquées
         ├─ drawable/                        fonds, pastille, bouton, icône Actualiser, icône adaptative
         └─ mipmap-anydpi*/                   icônes de lancement (adaptative et vectorielle de repli)
```

La coque embarque les polices Rajdhani SemiBold (« Bonjour, Boss », titres des voiles) et Share Tech Mono (heure, état, bouton), avec Familjen Grotesk remplacée par la police sans-serif système pour le texte courant. Les deux fichiers TTF ajoutent environ 425 Ko à l'APK. Comme pour l'application Windows, le dépôt GitHub ne versionne pas ces fichiers binaires : le workflow les télécharge depuis le site du Studio (`/fonts/rajdhani-semibold.ttf` et `/fonts/share-tech-mono.ttf`) et vérifie leur empreinte SHA-256 avant chaque construction. Dans le projet local, ils sont déjà présents dans `app/src/main/res/font/`.

## Détails techniques utiles

- **Cible** : `compileSdk 35`, `targetSdk 35`, `minSdk 26`, Java 17 (source/target), Kotlin non utilisé ; une seule dépendance, `androidx.core:core:1.15.0` (insets des barres système et du clavier).
- **Plein écran sans barre d'action** : `WindowCompat.setDecorFitsSystemWindows(false)` ; le bandeau passe derrière la barre d'état et le contenu est réduit au-dessus du clavier grâce aux insets `ime()`.
- **Chargement du site** : `WebSettings` avec JavaScript et DOM storage activés, HTTPS strict, `WebViewClient` qui garde `le-studio-lgk2jf.freebuff.site` dans la WebView et ouvre le reste dans le navigateur.
- **Hors ligne** : `onReceivedError` / erreur HTTP ≥ 500 sur la page principale, sondage HTTPS toutes les 20 secondes, nouvelle tentative toutes les 12 secondes avec rechargement automatique du site dès qu'il répond.
- **Rotation** : les changements de configuration (orientation, clavier, mode sombre) sont gérés par l'activité pour ne pas recharger la WebView inutilement.

## Note sur ce poste de développement

Le poste cloud de développement ne contient ni SDK Android installé de façon permanente ni interface graphique pour l'émulateur. L'APK est donc compilé et signé localement avec un SDK Android 35 installé dans `/tmp`, puis la vérification d'ouverture sur le site et du clavier est faite sur un vrai émulateur Android dans GitHub Actions (`.github/workflows/android.yml`), avec les captures conservées dans l'artefact `Le-Studio-Android-verification`.
