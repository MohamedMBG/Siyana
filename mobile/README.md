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
SQLite v7 et les états de la file.

Chaque synchronisation enregistre l’appareil puis télécharge la tournée :
OT affectés planifiés, en cours ou en attente de pièce, et leurs machines.
« Tournée » affiche pour chaque OT le code et le nom de la machine, l’état,
la priorité et l’échéance, également hors ligne. Les checklists ne sont pas
encore téléchargées.

Si le serveur refuse le chargement parce qu’il dépasse sa limite
(`SNAPSHOT_TOO_LARGE`), l’application garde la tournée enregistrée, envoie
quand même les saisies en attente et signale que la tournée n’est pas à jour.
Sans tournée enregistrée, elle affiche l’erreur.

Dans « Tournée », ouvrir un OT en cours ou en attente de pièce pour
renseigner le diagnostic et les actions, puis sélectionner « Enregistrer
hors ligne ». Le brouillon reste modifiable jusqu’à son premier envoi. En
cas de refus, l’écran garde la saisie et en donne le motif ; pour un conflit de
version, il présente aussi la copie serveur disponible. Une note existante reste accessible depuis le rapport.
Le diagnostic et les actions nécessitent un serveur prenant en charge
`WORK_REPORT` ([API du rapport](https://github.com/MohamedMBG/Siyana/pull/188)).
Déployer ce serveur avant cette version de l’application.
[Écran de saisie hors ligne](../docs/images/rapport-int06-edition-hors-ligne.png).

« Temps de travail », depuis le rapport, liste les temps de l’OT et leur état
d’envoi. Chaque temps a une date, une heure de début et une durée en minutes
entières. Il s’enregistre hors ligne, même avant le diagnostic, et reste
modifiable jusqu’à son premier envoi. Un temps qui en chevauche un autre déjà
enregistré sur l’appareil, sur n’importe quel OT du compte, est refusé à la
saisie, avec la date, l’heure, la durée et l’OT du temps en conflit. Un temps refusé par le serveur reste
affiché « À vérifier » avec le motif et n’est pas renvoyé ; la correction se
saisit comme un nouveau temps. La saisie des temps nécessite un serveur
prenant en charge `WORK_TIME`, à déployer avant cette version.

« Synchro » affiche l’état de chaque envoi et permet de réessayer après une
erreur. Un envoi refusé y montre son motif et la saisie conservée, en lecture
seule, même si l’OT a quitté la tournée. « Compte » donne accès à la déconnexion et signale les rapports
non synchronisés qui resteront sur l’appareil.

Un compte au mot de passe temporaire voit d’abord l’écran de changement du
mot de passe. La synchronisation attend le changement ; la session, les
brouillons et la file restent en place. La déconnexion reste possible
depuis cet écran, avec la même confirmation que dans « Compte ».
[ADR-040](../docs/decisions.md#adr-040--changement-obligatoire-du-mot-de-passe-dans-lapplication-mobile-45)

## Vérifications

Avec Flutter 3.47.9, Dart fourni par Flutter, JDK 21 et un SDK Android
complet, depuis `mobile/` :

```sh
flutter pub get --enforce-lockfile
dart format --output=none --set-exit-if-changed lib test
flutter analyze
flutter test --coverage
flutter build apk --debug
```

Les tests du client de session vérifient qu’une déconnexion après un échec
réseau conserve le texte, la version et l’UUID en attente. Le pilote signale
les rapports non transmis avant la déconnexion. Un accusé incomplet laisse
la commande figée pour une reprise à l’identique.

## Recette physique

R04 et R05 ont réussi sur Android physique au jalon G2. Les relevés figurent
dans le [journal du sprint 2](../docs/sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026).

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

3. R26, non exécuté à ce jour : synchroniser la tournée, passer en mode avion,
   puis ouvrir l’onglet Scanner. Scanner le QR d’une machine de la tournée
   (son UUID) : la fiche s’ouvre. Scanner celui d’une machine absente, puis
   saisir un code absent : « Équipement non téléchargé » s’affiche. Saisir le
   code d’une machine présente : la fiche s’ouvre. Refuser ensuite la caméra,
   l’autoriser dans les réglages et revenir : le scan redémarre.

Les tests automatisés reproduisent la persistance et la reprise de la
commande. Ils ne remplacent pas ces vérifications physiques.

Le client de session exige HTTPS. Les compilations de débogage autorisent
aussi HTTP sur `localhost`, `127.0.0.1` et `10.0.2.2`, pour le serveur de
test local ou l’émulateur. Un changement de compte révoque d’abord la
session précédente. Après un échec de déconnexion, le client garde le
jeton nécessaire pour réessayer, même après la fin de l’accès hors ligne.
[ADR-026](../docs/decisions.md#adr-026--stockage-des-jetons-de-session-android-149)

Voir [ADR-020](../docs/decisions.md#adr-020--stockage-local-android-g2).

## Mise à jour de l’APK de démonstration (R04)

L’APK de mise à jour doit garder l’identifiant `ma.siyana.siyana_mobile` et le
certificat de signature de l’APK v1 installé. Le code de version passe de 1 à 2.
Compiler en mode debug sur le poste qui a signé la v1, avec sa clé d’origine.
C’est l’APK `build/app/outputs/flutter-apk/app-debug.apk` qui sert à la mise à jour.
Si l’APK a été compilé ailleurs, le signer avec la clé d’origine sur le poste
qui la détient. Renseigner le chemin et l’alias locaux de cette clé et saisir
le mot de passe à l’invite. [Signature Android](https://developer.android.com/tools/apksigner)

```sh
apksigner sign --ks "$ORIGINAL_KEYSTORE" --ks-key-alias "$ORIGINAL_KEY_ALIAS" \
  --out app-update.apk build/app/outputs/flutter-apk/app-debug.apk
```

Vérifier la signature et comparer l’empreinte SHA-256 du certificat sur l’APK
v1 installé et sur l’APK de mise à jour avec `apksigner verify --print-certs`.
Si l’APK v1 manque, récupérer son chemin avec `adb shell pm path
ma.siyana.siyana_mobile`, puis copier l’APK indiqué avec `adb pull`. Si les
empreintes diffèrent ou si la clé originale manque, conserver l’installation
existante. Une désinstallation efface les brouillons.

Sur le téléphone de recette, enregistrer un texte fictif avec la v1 hors ligne.
Fermer l’application puis exécuter `adb install -r` avec le chemin de l’APK
vérifié. Rouvrir l’application hors ligne et vérifier que le texte est intact.
Modifier le rapport, l’enregistrer, forcer la fermeture et vérifier à la
réouverture que la modification est conservée. Consigner le résultat dans
[#138](https://github.com/MohamedMBG/Siyana/issues/138).
[Installation avec ADB](https://developer.android.com/tools/adb)
