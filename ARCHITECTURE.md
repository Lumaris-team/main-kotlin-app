# Architecture Android

## Modules

Le dépôt contient un seul module Android (`:app`). Il est construit avec Kotlin, Jetpack Compose, Navigation Compose et Material 3.

```text
MainActivity
  └── LumarisApp / AppShell (session, navigation, thème)
      ├── Workspace Store (cache local + chargement réseau)
      ├── Compose screens (tâches, matières, planning, IA, Luma, etc.)
      └── Glance widgets / raccourcis Android

ApiClient ── bearer Lumaris ──> main-client-worker du compte
AuthManager ── login/exchange ──> authentication-client-worker du compte
```

## Données et appels réseau

- `AuthManager` persiste la session Lumaris dans DataStore et renouvelle le jeton via `/api/auth/exchange`.
- `ApiClient.call` construit les requêtes vers le worker du compte, renouvelle une fois la session sur 401 et retire l’enveloppe `resp`.
- `Store` charge les tables du workspace, les matières, les chapitres, les métadonnées et le thème. `LocalMirror` garde un cache utilisable hors ligne.
- Les services ÉcoleDirecte lisent des flux accessibles par `api/ed/*`. Aucun identifiant ED n’est collecté dans cette app.
- Les routes Luma (`api/luma/turn`, `history`, `confirm`, `reset`) restent celles utilisées par l’app Swift et le site.
- LumaQuiz est créé par `/api/quiz/create`; les joueurs passent par la page publique Lumaris, qui ouvre le quiz sans session de compte.
- Les appels IA et la sélection de modèles restent côté worker; l’app ne contient pas de clé fournisseur.
- Le traducteur enregistre le modèle Gemini choisi dans `translation.config`, puis utilise la route `/api/ai/translate` pour conserver les formules et la structure.

## Voix Luma

`LumaScreen` utilise `SpeechRecognizer` pour l’entrée vocale et Android `TextToSpeech` pour la sortie. La voix française hors ligne installée de meilleure qualité est privilégiée; le texte de lecture n’est pas envoyé à un service de synthèse ni conservé en cache. Les équations, fractions, racines, puissances, unités et dates sont normalisées en français avant lecture. L’autorisation du micro est demandée à l’usage, l’écoute est suspendue pendant la lecture et le résultat final du reconnaisseur déclenche l’envoi. Un coupe-circuit met le micro en pause après 20 secondes sans parole, y compris en écoute seule. Le mode cadenas garde la transcription en mémoire d’écran jusqu’au déverrouillage. La destruction de l’écran arrête reconnaissance et lecture.

Dans l’espace parent, Luma est limitée à la lecture. Elle ne charge pas d’historique ni de préférences, n’envoie pas d’identifiant de conversation, et le fil reste uniquement en mémoire d’écran jusqu’à la fermeture. Les routes parentales ne permettent ni proposition ni confirmation d’écriture.

## LumaQuiz invité

`LumaQuizScreen` affiche le participant web dans un WebView limité au site Lumaris et au worker LumaQuiz du compte. Il est accessible depuis l’écran de connexion. Un lien `https://lumaris.fr.eu.org/lumaquiz?code=…` peut également ouvrir l’app si Android l’associe au filtre d’intention.

## Widgets et raccourcis

Les widgets Glance lisent le snapshot hors ligne de `WidgetSnapshot`. `WidgetSync` alimente ce snapshot après le chargement du workspace. Les raccourcis statiques passent une destination à `MainActivity` via l’extra `dest`.

## Sécurité et confidentialité

- Réseau HTTPS uniquement (`usesCleartextTraffic=false`).
- Sauvegarde Android désactivée pour éviter l’export des jetons locaux.
- Micro et notifications utilisent des permissions système à l’exécution.
- Les données de notes, devoirs, planning et conversations suivent les règles de rétention de l’instance Lumaris et des fournisseurs IA choisis.
- Le Play Store doit décrire les catégories de données et les fournisseurs réellement activés. La fiche de préparation est dans `docs/PLAY_STORE.md`.

## Build

Le projet utilise le Gradle Wrapper, JDK 17, AGP 8.13.2, Gradle 8.13 et SDK 36. Commande locale : `./gradlew :app:assembleDebug`.
