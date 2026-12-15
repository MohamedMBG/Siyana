# Application Flutter

Le prototype G2 Android enregistre un rapport fictif hors ligne. Le brouillon
et sa commande sont enregistrés ensemble dans SQLite. Fermez puis rouvrez
l’application hors ligne : le texte est restauré et reste modifiable.

## Vérifications

Utiliser Flutter 3.47.9, Dart fourni par Flutter, le JDK 21 et le SDK Android
indiqué par `flutter doctor`. Depuis `mobile/` :

```sh
flutter pub get --enforce-lockfile
dart format --output=none --set-exit-if-changed lib test
flutter analyze
flutter test
flutter build apk --debug
```

Les tests SQLite vérifient la création sur base vide, la réouverture, la
modification, l’isolation par compte et le rollback de la transaction.
La démonstration utilise un compte fictif, sans API ni envoi de commande.
Elle ne constitue pas une preuve R04 sur un appareil physique.

Les tests du client de session utilisent un serveur HTTP local fictif.
Après un échec de déconnexion, le client garde le jeton nécessaire pour
réessayer. Une fois la révocation confirmée, il efface les jetons. Le test
rouvre la base SQLite et vérifie le texte, la version et l’UUID en attente.

Voir [ADR-020](../docs/decisions.md#adr-020--stockage-local-android-g2).
