# Lumaris Android

Application Android native de Lumaris, écrite en Kotlin et Jetpack Compose. Elle partage le compte, les données de workspace et les API de `main-client-worker` avec le site et l’app Apple.

## Fonctionnalités

- Tâches et événements, matières, chapitres, flashcards et planning.
- Chat IA et historique synchronisé, fichiers MEGA, sites enregistrés, calculatrice, convertisseur et traducteur Gemini.
- ÉcoleDirecte : planning, notes et devoirs issus des flux disponibles pour le compte.
- Luma : conversation vocale et écrite, palette de galaxie, écoute seule, voix activable et confirmation des actions.
- LumaQuiz : création depuis une matière ou un chapitre, réglage des commentaires de Luma et participation joueur sans compte.
- Widgets d’écran d’accueil, raccourcis Android et notifications de nouvelles notes.
- Personnalisation de l’apparence, du tri des notes et du regroupement des devoirs.

## Ouvrir et compiler

Prérequis : Android Studio avec JDK 17 et SDK Android 36. La version minimale de l’app est Android 8 (API 26). Le dépôt inclut le Gradle Wrapper.

```bash
./gradlew :app:assembleDebug
```

Pour produire l’App Bundle à signer et envoyer dans Play Console :

```bash
./gradlew :app:bundleRelease
```

Le projet n’intègre pas de clé de signature. Configure la signature Play App Signing dans Play Console et conserve la clé de téléversement en dehors du dépôt.

## Configuration et architecture

- Identifiant Android : `com.lumaris.app`.
- Les URLs de workers de compte sont assemblées dans `app/src/main/java/com/lumaris/app/core/Config.kt`.
- La connexion Lumaris utilise le worker d’authentification; les appels de compte utilisent `ApiClient` et un jeton Lumaris.
- Les identifiants ÉcoleDirecte ne sont pas envoyés par cette app. L’écran ÉcoleDirecte lit les données synchronisées et assainies disponibles dans le compte Lumaris.
- La reconnaissance vocale Android est demandée seulement au premier lancement de Luma. Le texte transcrit est envoyé à la route Luma du compte; l’audio brut n’est pas écrit dans l’app.
- LumaQuiz utilise la page de participation publique `https://lumaris.fr.eu.org/lumaquiz`; le joueur invité n’a pas besoin de compte Lumaris.
- Les données de session ne sont pas incluses dans les sauvegardes Android (`allowBackup=false`).

Voir [ARCHITECTURE.md](ARCHITECTURE.md), [docs/PLAY_STORE.md](docs/PLAY_STORE.md) et [docs/PLAY_RELEASE_CHECKLIST.md](docs/PLAY_RELEASE_CHECKLIST.md).

## Développement

Les principales surfaces Compose sont dans `app/src/main/java/com/lumaris/app/ui`. Les widgets Glance se trouvent dans `app/src/main/java/com/lumaris/app/widget`. Le transport authentifié et les contrats de compte se trouvent dans `app/src/main/java/com/lumaris/app/core/ApiClient.kt`.

Ne place jamais de secret, clé privée de signature, mot de passe ÉcoleDirecte ou jeton de compte dans un fichier versionné. Les réglages de fournisseur IA sont propres au compte et sont lus par le backend.
