# Checklist de publication Google Play

## Avant création du bundle

- [ ] Installer JDK 17 et SDK Android 36 dans Android Studio.
- [ ] Synchroniser Gradle 8.13 et AGP 8.13.2, puis compiler `:app:bundleRelease`.
- [ ] Tester une installation propre et une mise à jour par-dessus la version précédente.
- [ ] Vérifier connexion, renouvellement de session, expiration et déconnexion.
- [ ] Vérifier widgets et raccourcis après redémarrage du téléphone et après actualisation du workspace.
- [ ] Vérifier micro refusé/accordé, reconnaissance française, fin de phrase native, mise en pause après 20 secondes sans parole, arrêt au changement d’écran, cadenas, mute et fin de synthèse.
- [ ] Vérifier une action Luma à confirmer et son annulation avant de publier.
- [ ] Vérifier participation LumaQuiz sans session, code invalide, lien de partage et l’écran de contrôle du créateur.
- [ ] Vérifier création LumaQuiz depuis une matière et un chapitre, chaque type de question activé, le modèle de correction, les options de commentaires, le partage et le contrôle hôte.
- [ ] Vérifier la traduction Gemini : changement de modèle/langue, copie, formules et erreur sans clé ou modèle indisponible.
- [ ] Vérifier les réponses partielles d’ÉcoleDirecte et les erreurs réseau sans afficher de données obsolètes comme si elles étaient fraîches.
- [ ] Vérifier l’affichage du contenu des devoirs et la chronologie des cours annulés/modifiés jusqu’à trois mois.
- [ ] Vérifier Android 8 (API 26), une version intermédiaire, Android 16 (API 36), petits écrans et grandes tailles de police.
- [ ] Vérifier que les fichiers et clés de signature ne sont pas suivis dans Git.

## Play Console

- [ ] Créer la fiche avec le texte de [PLAY_STORE.md](PLAY_STORE.md).
- [ ] Ajouter icône 512×512, bannière, captures Android et une adresse de support publique surveillée.
- [ ] Ajouter l’URL de confidentialité et une URL de demande de suppression de compte si l’application est considérée comme permettant l’ouverture de compte.
- [ ] Déclarer correctement les données de compte, de scolarité, de conversation IA, le micro et Firebase Cloud Messaging dans « Sécurité des données ».
- [ ] Déclarer si les données sont facultatives, chiffrées en transit, partagées avec le fournisseur IA sélectionné et supprimables; confirmer chaque valeur avec la configuration de production.
- [ ] Répondre aux sections public cible, contenu, annonces et autorisations. L’app ne contient pas de publicité dans ce dépôt.
- [ ] Configurer la note de contenu, les pays et les coordonnées développeur.
- [ ] Fournir un compte de démonstration et des instructions de revue qui ne contiennent aucun compte personnel.
- [ ] Vérifier si le compte développeur Play impose un test fermé avant l’accès à la production.
- [ ] Activer Play App Signing et téléverser le bundle signé avec la clé dédiée conservée hors dépôt.
- [ ] Vérifier le `versionCode` et le `versionName` de chaque nouvelle soumission.

Au 29 décembre 2026, Google Play demande Android 16 (API 36) ou supérieur pour les nouvelles apps et les mises à jour. Recontrôler l’article officiel au moment de publier : [exigences de niveau d’API cible](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-US).

## Notes de version 1.1.0

```text
Luma arrive sur Android : parle, utilise l’écoute seule ou passe au chat.
Crée et rejoins des LumaQuiz; la participation est accessible aux invités.
Retrouve les devoirs, notes et changements de planning ÉcoleDirecte.
Le traducteur Gemini, le raccourci Luma et la compatibilité Android 16 ont été ajoutés.
```
