# Fiche Google Play — Lumaris Android

État : brouillon prêt à relire avant la soumission. Dernière vérification des exigences de niveau d’API : 29 décembre 2026.

## Identité de l’application

- **Nom** : Lumaris — cours et révisions
- **Application ID** : `com.lumaris.app`
- **Version de ce dépôt** : `1.1.0` (`versionCode` 2)
- **Catégorie suggérée** : Éducation
- **Public visé** : élèves du secondaire et étudiants. Sélectionner les âges réels visés dans Play Console; si l’app cible des enfants, appliquer aussi le programme Familles et ses règles publicitaires et de contenu.
- **URL de confidentialité** : https://lumaris.fr.eu.org/security#rgpd
- **Contact de support public** : à renseigner dans Play Console avec une adresse de support effectivement surveillée.

## Texte de la fiche

### Description courte

Organise tes tâches, cours, révisions et données ÉcoleDirecte dans un espace.

### Description complète

Lumaris rassemble ton organisation scolaire et tes outils d’apprentissage dans une seule app.

**Organise ton travail**
- Crée et planifie tes tâches, événements et routines.
- Range tes matières et chapitres, ajoute tes cours et révise avec les flashcards.
- Consulte ton emploi du temps et retrouve rapidement les prochaines échéances.

**Révise et comprends**
- Utilise le chat IA, choisis un modèle disponible pour ton compte et retrouve tes conversations.
- Lance Luma, l’assistante vocale de Lumaris. Parle, passe en mode écoute seule, coupe sa voix ou reviens au chat.
- Crée un LumaQuiz depuis une matière ou un chapitre, règle les interventions de Luma et partage un code aux joueurs.
- Les joueurs peuvent rejoindre un LumaQuiz sans créer de compte Lumaris.

**Retrouve tes outils**
- Accède aux données ÉcoleDirecte disponibles dans ton compte Lumaris.
- Parcours tes fichiers MEGA, tes sites enregistrés, la calculatrice, le convertisseur et le traducteur Gemini.
- Ajoute les widgets Lumaris à l’écran d’accueil et ouvre des espaces par raccourci.

Les fonctionnalités disponibles dépendent de la configuration de ton compte et des services connectés. Les réponses d’IA peuvent contenir des erreurs; vérifie les informations importantes.

## Captures et visuels à préparer

Les captures doivent provenir de la version Android réelle. Préparer des images non retouchées qui montrent au moins :

1. l’accueil et les quatre onglets principaux;
2. les tâches et le planning;
3. une matière, un chapitre et les flashcards;
4. le chat IA et le choix d’un modèle;
5. la galaxie de Luma avec les commandes micro, écoute seule et voix;
6. le formulaire de création LumaQuiz et l’écran de participation invité;
7. la vue ÉcoleDirecte et les widgets Android.

Ne pas utiliser de vrais noms, notes, horaires, identifiants, notifications ou données d’élèves dans les captures. Utiliser un compte de démonstration et des valeurs fictives.

## Déclaration « Sécurité des données » — éléments à vérifier et reporter dans Play Console

La déclaration Play Console doit être remplie à partir du déploiement réellement publié, pas seulement de ce document. La table ci-dessous sert d’inventaire de préparation.

| Catégorie | Présence dans l’app | Destination et usage à déclarer |
| --- | --- | --- |
| Identifiants de compte | Identifiant Lumaris et jetons de session | Authentification auprès des workers Lumaris et maintien de session |
| Contenu utilisateur | Tâches, événements, matières, chapitres, messages IA/Luma | Synchronisation au worker du compte et exécution des fonctions demandées |
| Éducation | Notes, devoirs, planning et cours synchronisés | Affichage et organisation dans le compte Lumaris |
| Fichiers et métadonnées | Noms, dossiers et métadonnées demandés depuis MEGA | Affichage du gestionnaire de fichiers et accès aux fichiers |
| Audio | Microphone utilisé par Luma | Reconnaissance vocale système; l’app envoie le texte reconnu à Luma, pas un enregistrement audio conservé par l’app |
| Identifiants d’appareil | Jeton Firebase Cloud Messaging | Enregistrement et envoi de notifications de nouvelles notes |

Points à confirmer avec les workers et les fournisseurs actifs :

- les champs exacts envoyés à chaque fournisseur IA configuré, leurs durées de conservation et leur rôle de sous-traitant;
- les données requises ou facultatives et les finalités affichées à l’utilisateur;
- la suppression et la durée de conservation des données du compte, des conversations et des fichiers;
- le traitement des rapports d’erreur et des journaux d’accès des workers;
- les déclarations de collecte et de partage pour Firebase Cloud Messaging;
- le parcours de suppression de compte, si la création d’un compte est proposée sur le site lié à l’app.

Ne pas cocher « aucune donnée collectée » : le compte, les données scolaires, les contenus IA et le jeton de notification sont transmis aux services nécessaires à Lumaris. La politique de Google Play demande aussi une URL publique de suppression de compte lorsqu’un compte peut être créé dans l’app. Vérifier si le parcours public de création Lumaris déclenche cette obligation et fournir une page de suppression si nécessaire.

## Accès et permissions Android

- `INTERNET` et `ACCESS_NETWORK_STATE` : accès aux workers Lumaris et statut de connexion.
- `POST_NOTIFICATIONS` : affichage des notifications, demandé au premier usage concerné.
- `RECORD_AUDIO` : Luma, demandé au lancement vocal et non à l’installation.
- Widgets d’écran d’accueil : ajout volontaire depuis Android.

## Exigences de publication

La politique Google Play indique depuis le 31 août 2026 qu’une nouvelle app ou mise à jour doit cibler Android 16 (API 36) ou une version ultérieure. Le projet est donc réglé sur `compileSdk = 36` et `targetSdk = 36`. Revalider cette exigence juste avant chaque envoi : [Politique des niveaux d’API cibles de Google Play](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-US).

Consulter [docs/PLAY_RELEASE_CHECKLIST.md](PLAY_RELEASE_CHECKLIST.md) avant l’envoi de l’App Bundle.
