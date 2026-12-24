# Siyana · recette Android G2

Cette recette utilise un backend et une base PostgreSQL isolés, accessibles
uniquement sur la boucle locale du poste. Utiliser exclusivement des données
fictives et un téléphone de recette. Les preuves attendues sont consignées
dans le [journal du sprint](sprint-02.md#preuves-attendues-à-g2).

## Préparer le backend depuis main

Les commandes ci-dessous utilisent Bash avec Docker, OpenSSL, JDK 21,
Flutter 3.47.9 et un SDK Android complet. Depuis le checkout du guide,
créer un worktree neuf dans un chemin libre et relever le SHA complet.

```sh
git fetch origin
git worktree add --detach ../siyana-g2-main origin/main
cd ../siyana-g2-main
git rev-parse HEAD
```

Depuis `backend/` dans ce worktree, suivre les
[vérifications locales du backend](../../backend/README.md#vérifications-locales)
jusqu’à `clean verify` sur sa base de test dédiée. Pour la recette, démarrer
une seconde base vide. Les ports 54330 et 58080 doivent être libres.

```sh
export POSTGRES_PASSWORD="$(openssl rand -hex 24)"
docker run --detach --rm --name siyana-g2-pilot-db \
  --publish 127.0.0.1:54330:5432 --env POSTGRES_DB=siyana \
  --env POSTGRES_USER=siyana --env POSTGRES_PASSWORD postgres:17.12
docker exec siyana-g2-pilot-db pg_isready -h 127.0.0.1 -U siyana -d siyana
```

Répéter `pg_isready` jusqu’à ce que le serveur accepte les connexions. Dans
le même terminal et depuis `backend/`, démarrer l’API et attendre la fin des
migrations Flyway et le démarrage de Spring Boot.

```sh
export SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:54330/siyana
export SPRING_DATASOURCE_USERNAME=siyana
export SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD"
export SIYANA_AUTH_SIGNING_KEY="$(openssl rand -base64 32)"
java -jar target/siyana-backend-0.0.1-SNAPSHOT.jar \
  --server.address=127.0.0.1 --server.port=58080
```

Dans un second terminal, à la racine du checkout du guide, charger le compte
`technicien.g2@example.invalid` et l’OT « Pompe fictive G2 ». Conserver le mot
de passe jetable le temps de la connexion sur le téléphone.

```sh
read -rs -p 'Mot de passe fictif (16 à 72 caractères ASCII autorisés) : ' G2_PILOT_PASSWORD
printf '\n'
export G2_PILOT_PASSWORD
bash scripts/seed-g2-pilot.sh
unset G2_PILOT_PASSWORD
```

Utiliser des lettres, des chiffres, des tirets et des tirets bas. Une
seconde exécution du seed conserve le mot de passe enregistré et les
données de l’OT.

## Compiler et installer l’APK de recette

Depuis `mobile/` dans le même worktree de `main`, construire l’APK debug,
relever son SHA-256, puis installer ce fichier sur un téléphone de recette
sans installation Siyana existante. Utiliser un seul appareil USB autorisé.
Si une ancienne installation contient le brouillon de mise à jour R04,
réserver un autre téléphone pour ce parcours.

```sh
flutter pub get --enforce-lockfile
flutter build apk --debug \
  --dart-define=SIYANA_API_ORIGIN=http://127.0.0.1:58080 \
  --dart-define=SIYANA_G2_DROP_FIRST_ACK=true
APK=build/app/outputs/flutter-apk/app-debug.apk
openssl dgst -sha256 "$APK"
adb devices -l
adb reverse tcp:58080 tcp:58080
adb install "$APK"
```

Écrans de référence avec des données fictives :
[tournée assignée](../images/pilote-g2-tournee.png) et
[rapport synchronisé](../images/pilote-g2-synchronisation.png). Ils ne
constituent pas une preuve R04 ou R05.

### R05 — perte du premier accusé

1. Ouvrir l’application, se connecter au compte fictif et sélectionner
   « Pompe fictive G2 » dans « Tournée ». Partir d’une base de recette vide et
   d’une file sans brouillon. Saisir une **nouvelle** note fictive avec un repère propre
   à l’essai, par exemple « R05 — contrôle fictif » suivi de la date et
   de l’heure UTC. Toucher « Enregistrer hors ligne » et noter l’heure UTC
   de l’enregistrement sur le téléphone. Vérifier « Terminé localement » puis
   toucher « Voir les envois en attente » et vérifier « À synchroniser ».
   Relever l’état initial en base avec les requêtes ci-dessous.
2. Depuis `mobile/`, lancer `flutter attach` et ouvrir le lien DevTools
   affiché. Ouvrir [Network](https://docs.flutter.dev/tools/devtools/network)
   et vérifier que l’enregistrement est actif avant l’envoi.
3. Noter l’heure UTC côté poste juste avant l’envoi. Dans « Synchro »,
   toucher « Synchroniser » une seule fois. Dans
   DevTools, relever le corps de la requête `POST /api/v1/sync/operations`
   et le corps de sa réponse HTTP 200. Le client debug reçoit puis ignore
   ce premier succès. **Avant toute reprise**, capturer le téléphone avec
   « En attente de confirmation », noter l’heure UTC côté poste,
   puis relever l’état en base. Garder l’application au premier plan et la
   même instance en cours d’exécution, sans rechargement ni redémarrage
   depuis Flutter.
4. Toucher « Réessayer la synchronisation », sans modifier la note. Capturer
   « Synchronisé ». Relever le second POST et son HTTP 200.
   Comparer tous les champs des deux requêtes (`deviceId`, `operationId`,
   `workOrderId`, `baseVersion`, `observedAt`, `narrative`) et des deux
   accusés (`operationId`, `revision`, `version`). Ils doivent être
   identiques. Relancer les lectures SQL et comparer les deux relevés.
5. Dans le `GET /api/v1/sync/bootstrap` qui précède le second POST,
   vérifier que `changes` contient exactement un changement pour cet
   `operationId`. Comparer l’OT, le texte, la révision, la version et les
   deux dates à la ligne SQL. Le snapshot lit le même journal que
   `GET /api/v1/sync/changes`. Le pull qui suit peut être vide lorsque
   le curseur a déjà rattrapé cette révision.

Conserver uniquement les corps fictifs utiles et les codes HTTP. Les
en-têtes, les échanges de session et les URL de débogage contiennent des
identifiants à exclure des preuves.

### Vérifier l’effet en base (lecture seule)

Exécuter ces lectures avant l’envoi, après la perte de l’accusé et après le
rejeu. Attendre respectivement une version d’OT `0 / 0 / 0`, une révision
haute `0 / 1 / 1` et `0 / 1 / 1` lignes de note pour le compte et l’OT.
Dans le schéma G2, la même ligne porte la note, le changement de journal et
le reçu. Après le premier POST, comparer `revision` et
`acknowledged_version` à l’accusé, et `observed_at` à la date enregistrée
sur le téléphone et envoyée dans la commande. Vérifier que `received_at`
se situe entre les heures UTC relevées côté poste avant l’envoi et à la
capture de l’attente de confirmation. Les valeurs et les deux dates
doivent rester identiques au rejeu.

```sh
docker exec -i siyana-g2-pilot-db \
  psql --no-psqlrc --set=ON_ERROR_STOP=1 -U siyana -d siyana <<'SQL'
BEGIN READ ONLY;
SET LOCAL TIME ZONE 'UTC';
SELECT id AS work_order_id, version
FROM siyana.sync_work_order
WHERE account_id = '23000000-0000-4000-8000-000000000001'
  AND id = '23000000-0000-4000-8000-000000000002';

SELECT revision AS journal_watermark FROM siyana.sync_clock WHERE singleton;

SELECT operation_id, work_order_id, device_id, base_version, narrative,
       revision, acknowledged_version, observed_at, received_at
FROM siyana.sync_report
WHERE account_id = '23000000-0000-4000-8000-000000000001'
  AND work_order_id = '23000000-0000-4000-8000-000000000002'
ORDER BY revision;
COMMIT;
SQL
```

### R04 — reprise locale et mise à jour

La reprise après fermeture forcée sur Android physique a réussi le
24 décembre 2026 ([relevé](sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). Pour la rejouer indépendamment de R05,
partir d’un compte déjà ouvert avec un OT en cache et sans note transmise.
Arrêter l’API avec `Ctrl+C`, passer le téléphone en mode avion, enregistrer
une note fictive, puis forcer l’arrêt avec
`adb shell am force-stop ma.siyana.siyana_mobile`. Rouvrir l’application
sans rétablir l’API, retourner à l’OT dans « Tournée » et vérifier le texte,
le statut « Brouillon local » et la possibilité de modifier le brouillon.
Consigner les preuves dans [#138](https://github.com/MohamedMBG/Siyana/issues/138).

Exécuter la [mise à jour en place de l’APK de démonstration](../../mobile/README.md#mise-à-jour-de-lapk-de-démonstration-r04)
séparément sur le téléphone portant l’ancienne installation, avec sa signature
d’origine et sans désinstallation. Le [journal du sprint](sprint-02.md)
consigne le résultat de cet essai.

Arrêter l’API avec `Ctrl+C` et retirer la redirection USB avec
`adb reverse --remove tcp:58080` à la fin de la recette. Après avoir relevé
les preuves, le conteneur PostgreSQL jetable peut être arrêté avec
`docker stop siyana-g2-pilot-db`.
