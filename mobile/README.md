# Application Flutter

Le pilote G2 se connecte au backend avec un compte fictif. Il met en cache
les ordres affectés, enregistre un rapport hors ligne et conserve la même
commande si l’acquittement est perdu. Les jetons sont conservés dans le
stockage sécurisé d’Android ; le rapport et la file ne sont pas effacés
à la déconnexion.

En débogage sans `SIYANA_API_ORIGIN`, la démonstration locale conserve le
fichier historique `siyana.db`. Avec une origine, le pilote ouvre un fichier
par compte et importe les données de l’ancien pilote lors de la première
ouverture. Le [dictionnaire](../docs/data-dictionary.md) décrit la migration
SQLite v4 et les états de la file.

## Vérifications

Avec Flutter 3.47.9, Dart fourni par Flutter, JDK 21 et un SDK Android
complet, depuis `mobile/` :

```sh
flutter pub get --enforce-lockfile
dart format --output=none --set-exit-if-changed lib test
flutter analyze
flutter test
flutter build apk --debug
```

Les tests du client de session vérifient qu’une déconnexion après un échec
réseau conserve le texte, la version et l’UUID en attente. Le pilote signale
les rapports non transmis avant la déconnexion. Un accusé incomplet laisse
la commande figée pour une reprise à l’identique.

## Recette physique (preuves encore attendues)

Utiliser un backend isolé, un compte et un ordre affecté fictifs. Avec une
liaison Android USB autorisée, `adb reverse tcp:58080 tcp:58080` permet de
lancer `flutter run --dart-define=SIYANA_API_ORIGIN=http://127.0.0.1:58080`.
Utiliser HTTPS hors du mode débogage.

1. R04 : se connecter en ligne, sauvegarder un rapport hors ligne, forcer la
   fermeture puis relancer sans réseau. Le brouillon doit rester éditable.
2. R05 : lancer avec `--dart-define=SIYANA_G2_DROP_FIRST_ACK=true` pour ignorer
   un seul acquittement en mode débogage, puis synchroniser de nouveau. Vérifier le même identifiant
   de commande, une seule note, une seule entrée du journal et une version
   d’OT inchangée. Comparer les dates selon la [recette G2](../docs/sprints/g2-recette.md).

Les tests automatisés reproduisent la persistance et la reprise de la
commande. Ils ne remplacent pas ces vérifications physiques.
