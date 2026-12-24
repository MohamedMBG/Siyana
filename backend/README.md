# API Spring Boot

Ce dossier contient le socle Spring Boot et les migrations PostgreSQL. Les versions sont consignées dans [ADR-018](../docs/decisions.md#adr-018--versions-du-socle-backend-9).

Organiser le code en modules métier sous `src/main/java/ma/siyana/` : `identity`, `assets`, `workorders`, `preventive`, `inventory`, `sync` et `reporting`. Les demandes d’intervention et les ordres de travail restent ensemble dans `workorders`. La synchronisation réutilise les mêmes règles métier que le back-office.

Placer les migrations dans `src/main/resources/db/migration/` et les tests dans `src/test/java/ma/siyana/`.

## Vérifications locales

Depuis `backend/`, avec le JDK 21 et Docker démarré, lancer une nouvelle base réservée au test. Le port local `54329` doit être libre. Les identifiants ci-dessous sont réservés à ce conteneur jetable.

```sh
docker run --detach --rm --name siyana-soc04-postgres --publish 127.0.0.1:54329:5432 --env POSTGRES_DB=siyana --env POSTGRES_USER=siyana --env POSTGRES_PASSWORD=siyana-test postgres:17.12
docker exec siyana-soc04-postgres pg_isready -h 127.0.0.1 -U siyana -d siyana
```

Une fois que PostgreSQL accepte les connexions, construire le backend et exécuter les tests comme en CI.

- Linux et macOS — installer `unzip` et le rendre accessible dans le `PATH`, puis exécuter `./mvnw --batch-mode --no-transfer-progress clean verify`.
- Windows — `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify`

`clean verify` contrôle aussi le format, les avertissements du compilateur et l’analyse SpotBugs ([ADR-019](../docs/decisions.md#adr-019--portes-qualité-du-backend-en-ci-139)). Corriger le format avec `./mvnw spotless:apply`. La CI analyse ensuite les dépendances résolues. Pour reproduire ce contrôle avec [osv-scanner 2.7.1](https://github.com/google/osv-scanner/releases/tag/v2.7.1) :

```sh
./mvnw --batch-mode --no-transfer-progress org.cyclonedx:cyclonedx-maven-plugin:makeBom -DincludeTestScope=true -DoutputFormat=json
osv-scanner scan source --lockfile target/bom.json
```

Arrêter la base de test avec `docker stop siyana-soc04-postgres`. Recréer le conteneur pour chaque exécution afin de vérifier le démarrage sur une base vide.

Pour démarrer le backend hors test, configurer `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD` pour la base cible, ainsi que `SIYANA_AUTH_SIGNING_KEY` (clé Base64 d’au moins 32 octets aléatoires, voir [l’API de session](session-api.md)), puis exécuter `java -jar target/siyana-backend-0.0.1-SNAPSHOT.jar`. Flyway applique les migrations au démarrage. Hibernate est configuré en mode `validate`.

### Premier administrateur

Une installation vide n’a aucun compte. Pour créer le premier administrateur (SOC-07, [ADR-034](../docs/decisions.md#adr-034--comptes-mots-de-passe-temporaires-et-premier-administrateur-45)), renseigner `SIYANA_BOOTSTRAP_ADMIN_EMAIL` et `SIYANA_BOOTSTRAP_ADMIN_PASSWORD` avant le démarrage. Si la table des comptes est vide, le backend crée un compte actif avec le rôle `ADMIN` et ce mot de passe, marqué temporaire : il doit être changé à la première connexion. Dès qu’un compte existe, les deux variables sont ignorées ; les retirer de la configuration une fois le compte créé. Le mot de passe compte de 12 à 72 caractères et au plus 72 octets en UTF-8, et ne contient pas la séquence `${`, que Spring interpréterait comme une référence de propriété. Une adresse ou un mot de passe invalide, ou une seule des deux variables renseignée, empêche le démarrage ; le message nomme la variable sans afficher sa valeur. Le mot de passe est un secret : le fournir par le gestionnaire de secrets ou le fichier `.env` privé, jamais dans le dépôt. Les comptes suivants sont créés par l’administrateur (`POST /api/v1/admin/accounts`).

[Retour au dépôt Siyana](../Readme.md)

## Démarrage de démonstration avec Compose

Depuis la racine du dépôt, avec Docker Compose v2 et Bash, préparer le mot de passe PostgreSQL et la clé de signature de session (SOC-01). La première commande crée un fichier `.env` privé, ignoré par Git, sans écraser un fichier existant. Si le fichier existe déjà, conserver le mot de passe et compléter la clé manquante avec 32 octets aléatoires en Base64. Compose exige les deux variables.

```sh
(umask 077 && set -C && {
  echo "SIYANA_DB_PASSWORD=$(openssl rand -hex 16)"
  echo "SIYANA_AUTH_SIGNING_KEY=$(openssl rand -base64 32)"
} > .env)
docker compose up --build --wait
curl http://127.0.0.1:8080/actuator/health
docker compose exec db psql -U siyana -d siyana -c "SELECT version, success FROM public.flyway_schema_history"
docker compose down
```

Pour créer le premier administrateur de la base de démonstration, ajouter au fichier `.env` privé `SIYANA_BOOTSTRAP_ADMIN_EMAIL` (adresse fictive) et `SIYANA_BOOTSTRAP_ADMIN_PASSWORD` (par exemple `openssl rand -base64 24`) avant `docker compose up` ; Compose les transmet vides par défaut. Voir [Premier administrateur](#premier-administrateur).

Le point de santé doit indiquer `UP` et la migration initiale doit réussir. PostgreSQL reste sur le réseau interne Compose ; l'API est accessible uniquement sur la boucle locale. Si le port 8080 est occupé, définir `SIYANA_HTTP_PORT` avant le démarrage. PostgreSQL enregistre le mot de passe au premier démarrage du volume : conserver le même fichier `.env` tant que le volume existe. Les données survivent à `docker compose down` ; utiliser `docker compose down --volumes` uniquement pour effacer volontairement la base de démonstration du projet.
