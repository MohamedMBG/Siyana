# Siyana · recette G2 locale

Cette recette utilise uniquement une pile locale nommée `siyana-g2-pilot`.
Ne pas l’exécuter sur une installation de production. Le mot de passe de
démonstration est jetable et ne doit pas être versionné. Ne pas publier le
pilote sur Internet : déployer une politique de limitation des tentatives et
un frontal HTTPS avant d’exposer le service d’authentification.

Utiliser le [candidat #153](https://github.com/MohamedMBG/Siyana/pull/153) au SHA à vérifier, ou la branche principale une fois les tranches G2 intégrées. Ce guide seul n’installe pas les modules.

Depuis la racine du candidat, suivre la section « Démarrage de démonstration
avec Compose » de `backend/README.md` pour préparer le mot de passe PostgreSQL
et la clé de signature des sessions. Conserver les mêmes valeurs à chaque
reprise du pilote. Ne pas lancer la pile de démonstration par défaut.
Avec Docker, JDK 21, Flutter 3.47.9 et un SDK Android, démarrer sous Bash :

```sh
export SIYANA_HTTP_PORT=58080
docker compose -p siyana-g2-pilot up --build --wait
read -rs -p 'Mot de passe fictif (16 caractères ou plus) : ' G2_PILOT_PASSWORD
printf '\n'
export G2_PILOT_PASSWORD
bash scripts/seed-g2-pilot.sh
unset G2_PILOT_PASSWORD
```

Le compte est `technicien.g2@example.invalid`. Une seconde exécution de la
commande d’initialisation ne réinitialise ni le mot de passe ni la version.

## Android physique

Ouvrir un second terminal à la racine du candidat pour les commandes Android.
Garder le premier terminal à la racine pour les commandes Compose et SQL.

Une fois le téléphone connecté en USB, autoriser le débogage sur l’appareil :

```sh
adb devices -l
adb reverse tcp:58080 tcp:58080
cd mobile
flutter run --dart-define=SIYANA_API_ORIGIN=http://127.0.0.1:58080 --dart-define=SIYANA_G2_DROP_FIRST_ACK=true
```

- **R04 :** ouvrir le pilote et se connecter. Arrêter le backend de la pile
  locale avec `docker compose -p siyana-g2-pilot stop backend`, écrire et enregistrer un rapport fictif. Fermer de force
  `ma.siyana.siyana_mobile` et relancer sans remettre le backend en service.
  Le texte et son état « En attente » doivent rester affichés et modifiables.
- **R05 :** redémarrer le backend avec `docker compose -p siyana-g2-pilot up -d --wait backend`. Synchroniser le brouillon. Dans cette
  compilation de débogage, le premier succès HTTP est ignoré après
  l’écriture serveur. Le rapport reste en attente de confirmation. Sans
  changer ce rapport ni quitter l’application, toucher de nouveau « Synchroniser » : il passe à
  « Synchronisé » sans deuxième écriture.
- Vérifier le résultat dans la base locale dédiée : pour cet ordre et ce
  rapport, une seule opération et un seul changement de version. Noter le
  SHA testé, le modèle Android, la version du système et l’heure UTC.

### Vérifier l’effet en base

Exécuter cette lecture avant le premier envoi, après la perte d’acquittement,
puis après le renvoi. Pour une pile neuve, attendre `0,0,0`, puis `1,1,1`,
puis encore `1,1,1`. Si la pile a déjà servi, comparer les écarts à la mesure
initiale : +1 une seule fois, puis aucun changement. Ne pas réutiliser un
rapport déjà synchronisé pour ce test.

```sh
docker compose -p siyana-g2-pilot exec -T db \
  psql --no-psqlrc --set=ON_ERROR_STOP=1 -U siyana -d siyana <<'SQL'
SELECT w.version, count(r.operation_id) AS rapports,
       count(DISTINCT r.operation_id) AS operations
FROM siyana.sync_work_order w
LEFT JOIN siyana.sync_report r
  ON r.work_order_id = w.id AND r.account_id = w.account_id
WHERE w.id = '23000000-0000-4000-8000-000000000002'
GROUP BY w.id, w.version;
SQL
```

Jeux de preuves : les tests serveur vérifient le vrai PostgreSQL et les
doublons HTTP ; les tests Flutter prouvent la réouverture SQLite et la
reprise à l’identique. Le passage physique de R04/R05 et la revue humaine
du dossier v1/protocole v0 restent des preuves distinctes.
