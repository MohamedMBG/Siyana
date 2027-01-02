# Dictionnaire de données

**Statut : projet, modèle conceptuel non validé.** Il reprend la section 8 du [planning](Planning_GMAO_PME_14_Semaines.md). Les colonnes, types et contraintes détaillés seront ajoutés avec les migrations métier.

La migration initiale `V1__create_application_schema.sql` crée le schéma PostgreSQL `siyana` pour les futures tables métier. Flyway enregistre son exécution dans `public.flyway_schema_history`.

## 1. Modèle conceptuel

Les entités et leurs relations principales ; les cardinalités sont une proposition à relire.

```mermaid
erDiagram
    SITES ||--o{ PRODUCTION_LINES : contient
    PRODUCTION_LINES ||--o{ EQUIPMENT : contient
    USERS }o--o{ ROLES : "user_roles"
    USERS }o--o{ SITES : "user_sites"
    USERS ||--o{ REGISTERED_DEVICES : utilise
    EQUIPMENT ||--o{ INTERVENTION_REQUESTS : concerne
    USERS ||--o{ INTERVENTION_REQUESTS : soumet
    EQUIPMENT ||--o{ FAILURE_EPISODES : subit
    FAILURE_EPISODES |o--o{ INTERVENTION_REQUESTS : regroupe
    INTERVENTION_REQUESTS |o--o{ WORK_ORDERS : "origine facultative"
    FAILURE_EPISODES |o--o{ WORK_ORDERS : "rattachement facultatif"
    FAILURE_EPISODES ||--o{ DOWNTIME_INTERVALS : comporte
    FAILURE_EPISODES ||--o{ REPAIR_SESSIONS : comporte
    EQUIPMENT ||--o{ WORK_ORDERS : concerne
    WORK_ORDERS ||--o{ WORK_ORDER_STATUS_HISTORY : trace
    WORK_ORDERS ||--o{ WORK_REPORTS : documente
    WORK_ORDERS ||--o{ WORK_TIME_ENTRIES : comporte
    WORK_REPORTS |o--o{ WORK_TIME_ENTRIES : regroupe
    WORK_REPORTS ||--o{ CHECKLIST_RESULTS : renseigne
    WORK_REPORTS ||--o{ PART_CONSUMPTIONS : consomme
    WORK_REPORTS |o--o{ ATTACHMENTS : "photos du rapport"
    EQUIPMENT ||--o{ PREVENTIVE_PLANS : planifie
    PREVENTIVE_PLANS ||--o{ CHECKLIST_ITEMS : definit
    PREVENTIVE_PLANS ||--o{ PREVENTIVE_OCCURRENCES : produit
    WORK_ORDERS ||--o{ PREVENTIVE_OCCURRENCES : couvre
    PREVENTIVE_PLANS |o--o{ WORK_ORDERS : génère
    EQUIPMENT ||--o{ EQUIPMENT_COUNTERS : possede
    EQUIPMENT_COUNTERS ||--o{ COUNTER_READINGS : releve
    PARTS ||--o{ STOCK_BALANCES : solde
    PARTS ||--o{ STOCK_MOVEMENTS : mouvement
    PARTS ||--o{ PART_CONSUMPTIONS : declaree
    PART_CONSUMPTIONS |o--o| STOCK_MOVEMENTS : validation
    PURCHASE_REQUESTS ||--o{ PURCHASE_REQUEST_ITEMS : contient
    PARTS ||--o{ PURCHASE_REQUEST_ITEMS : demandee
    ANOMALY_RUNS ||--o{ ANOMALY_SCORES : produit
    EQUIPMENT ||--o{ ANOMALY_SCORES : concerne
```

Une DI est liée à zéro ou un épisode de panne, et un épisode peut regrouper plusieurs DI d'un même arrêt ; le lien facultatif est porté par `intervention_requests` (PAN-01, ADR-003). Le responsable valide le début de la panne à l'acceptation de la DI, avant la création du premier OT ; l'heure déclarée reste modifiable avec un motif audité.

Chaque rapport regroupe ses temps, ses résultats de checklist, ses consommations et ses photos (INT-06). Une ligne de temps rejoint le rapport par le couple OT et technicien, même si le diagnostic et les actions restent à saisir. La relation dessinée pour `attachments` concerne uniquement les photos du rapport. Les autres rattachements de `attachments` et ceux de `audit_events` restent hors du schéma.

Plusieurs occurrences peuvent être couvertes par un même OT, en rattrapage ou lorsque l'OT du plan est déjà ouvert (ADR-004). Une consommation validée produit au plus un mouvement de stock lié (ADR-008). `operating_windows` se rattache à un site ou à un équipement (PAN-03).

## 2. Tables métier

| Groupe | Entités | Champs ou contraintes essentiels |
|---|---|---|
| Identité | `users`, `roles`, `user_roles`, `user_sites`, `refresh_sessions` | Compte actif, mot de passe haché, périmètre, session révocable |
| Structure | `sites`, `production_lines`, `equipment` | Code unique par PME, site, ligne, criticité, état, archivage |
| Documents | `attachments` | UUID, propriétaire métier (rapport pour une photo d'intervention), chemin privé, taille, MIME, empreinte, état d'envoi |
| Signalement | `intervention_requests` | Équipement, symptôme, gravité, arrêt et son heure, auteur, état, décision, motif, dates |
| Pannes | `failure_episodes`, `downtime_intervals`, `operating_windows`, `repair_sessions` | DI regroupées, début de panne validé, remise en service, fenêtre de production, réparation active |
| Intervention | `work_orders`, `work_order_status_history` | DI facultative, épisode facultatif, type, priorité, affectation, dates, version |
| Exécution | `work_reports`, `work_time_entries`, `checklist_results` | Diagnostic, actions, auteur, durée humaine, taux copié à la validation, version, rapport lié aux temps et aux résultats de checklist |
| Préventif | `preventive_plans`, `checklist_items`, `preventive_occurrences` | Équipement, calendrier/compteur, intervalle, occurrence unique, OT lié |
| Compteurs | `equipment_counters`, `counter_readings` | Unité, valeur cumulative, date observée, validation |
| Stock | `parts`, `stock_balances`, `stock_movements`, `part_consumptions` | Magasin, quantité décimale, prix copié, rapport et OT associé, état de validation |
| Achats | `purchase_requests`, `purchase_request_items` | Pièce, quantité, motif, décision, lien de réception |
| Analyse | `anomaly_runs`, `anomaly_scores` | Date des données, modèle, score, seuil, version, contexte |
| Traçabilité | `audit_events` | Auteur, action, ressource, date serveur, résumé du changement |

### Tables d’identité créées par V2 (SOC-01, NFR-SEC-02)

La migration `V2__identity_sessions.sql` crée les tables suivantes dans le schéma `siyana`. Toutes les colonnes sont obligatoires.

| Table | Colonnes et contraintes |
|---|---|
| `users` | `id` UUID, clé primaire. `email` texte de 254 caractères au plus, unique et en minuscules. `password_hash` chaîne BCrypt de 60 caractères au plus. `enabled` booléen, vrai par défaut. Un compte désactivé perd l’accès et le renouvellement. |
| `refresh_sessions` | `id` UUID, clé primaire. `user_id` UUID, clé étrangère vers `users.id` et indexée. `client` vaut `web` ou `mobile`. `renewed_from`, facultatif, est l’empreinte du dernier jeton de renouvellement présenté ; clé étrangère composite `(id, renewed_from)` vers `session_refresh_tokens(session_id, token_hash)`. `renewed_at`, facultatif, est l’instant UTC (`timestamptz`) de la première utilisation de ce jeton ; une contrainte impose qu’il soit renseigné exactement quand `renewed_from` l’est. Ce jeton reste accepté pendant 2 minutes après `renewed_at` pour rejouer une réponse perdue (ADR-025). `refresh_until` est l’échéance UTC de la session (`timestamptz`). `revoked` est un booléen, faux par défaut. L’échéance propre au JWT est portée par sa déclaration `exp`. |
| `session_refresh_tokens` | `token_hash` est l’empreinte SHA-256 hexadécimale de chaque jeton de renouvellement émis, utilisée comme clé primaire. `session_id` UUID est une clé étrangère indexée vers `refresh_sessions.id`, avec suppression en cascade à la purge de la session ; le couple `(session_id, token_hash)` est unique. `access_hash` est l’empreinte SHA-256 hexadécimale unique du JWT émis avec ce jeton. `presented_hash`, facultatif, est l’empreinte du jeton échangé pour l’obtenir (vide pour le jeton de connexion) ; clé étrangère composite `(session_id, presented_hash)` vers cette même table. Un jeton et son JWT sont valides tant que `presented_hash` est égal au `renewed_from` de la session, ou vide si celui-ci l’est : les paires émises par des renouvellements concurrents restent toutes utilisables jusqu’à ce que l’une d’elles serve. Les empreintes précédentes permettent la déconnexion après une rotation. |
| `login_attempts` | `bucket` est la clé primaire, soit l’empreinte SHA-256 hexadécimale de l’adresse du client, soit celle de l’adresse électronique normalisée associée à l’adresse du client (ADR-023). `attempts` est un entier strictement positif et `expires_at` est l’échéance UTC indexée de la fenêtre (`timestamptz`). |

### Rôles créés par V5 (SOC-02)

La migration `V5__account_roles.sql` crée les tables suivantes dans le schéma `siyana` ([ADR-031](decisions.md#adr-031--rôles-et-administration-des-comptes-161)).

| Table | Colonnes et contraintes |
|---|---|
| `roles` | `code` texte de 32 caractères au plus, clé primaire. La migration insère les six rôles du CDC : `ADMIN`, `MAINTENANCE_MANAGER`, `TECHNICIAN`, `OPERATOR`, `STOREKEEPER` et `MANAGEMENT`. |
| `user_roles` | `user_id` UUID, clé étrangère vers `users.id`. `role`, clé étrangère vers `roles.code` et indexée. Le couple `(user_id, role)` est la clé primaire : un compte cumule plusieurs rôles, chacun une seule fois. |

### Sites et lignes créés par V6 (SOC-03)

La migration `V6__sites_and_lines.sql` crée les tables suivantes dans le schéma `siyana`. Toutes les colonnes sont obligatoires. Les codes sont uniques pour toute la PME : deux sites, ou deux lignes, même de sites différents, ne partagent pas un code.

| Table | Colonnes et contraintes |
|---|---|
| `sites` | `id` UUID, clé primaire, généré par le serveur. `code` texte de 32 caractères au plus, unique. `name` texte de 160 caractères au plus. |
| `production_lines` | `id` UUID, clé primaire, généré par le serveur. `site_id` UUID, clé étrangère vers `sites.id` et indexée. `code` texte de 32 caractères au plus, unique. `name` texte de 160 caractères au plus. Le couple `(id, site_id)` est unique pour servir de cible à la clé composite de `equipment`. |
| `user_sites` | `user_id` UUID, clé étrangère vers `users.id`. `site_id` UUID, clé étrangère vers `sites.id` et indexée. Le couple `(user_id, site_id)` est la clé primaire : un compte est affecté à plusieurs sites, chacun une seule fois. Ces affectations filtrent la lecture métier `GET /api/v1/sites` (ADR-031). |
| `equipment` | `id` UUID, clé primaire. `site_id` UUID, clé étrangère vers `sites.id` et indexée. `line_id` UUID. La clé étrangère composite `(line_id, site_id)` vers `production_lines(id, site_id)` refuse une machine rattachée à une ligne d’un autre site. V10 ajoute les champs de la fiche machine (EQ-01), décrits ci-dessous. |

### Ordres de travail créés par V7 (INT-03, SOC-02)

La migration `V7__work_orders.sql` ajoute à `equipment` l’unicité du couple `(id, site_id)`, cible de la clé composite de `work_orders`, et crée la table suivante dans le schéma `siyana`. Toutes les colonnes sont obligatoires ([ADR-033](decisions.md#adr-033--priorité-modèle-de-lot-et-périmètre-de-site-de-la-synchronisation-52-164)).

| Table | Colonnes et contraintes |
|---|---|
| `work_orders` | `id` UUID, clé primaire, généré par le serveur. `site_id` UUID, clé étrangère vers `sites.id` et indexée. `equipment_id` UUID. La clé étrangère composite `(equipment_id, site_id)` vers `equipment(id, site_id)` impose que l’OT porte le site de sa machine. `kind` vaut `CORRECTIVE` ou `PREVENTIVE`. `priority` vaut `LOW`, `NORMAL`, `HIGH` ou `CRITICAL`. `due_at` est l’échéance UTC (`timestamptz`). `status` vaut `NEW` par défaut, seul état admis jusqu’à INT-05. `version` entier positif ou nul, 0 par défaut. `created_by` UUID, clé étrangère vers `users.id`, tiré de la session. `created_at` date UTC d’enregistrement par le serveur (`timestamptz`). V7 ne porte aucune colonne de DI : un OT, préventif ou correctif, existe sans DI. Le lien facultatif vers une DI acceptée est ajouté par V13. |

### Mots de passe temporaires ajoutés par V8 (SOC-07)

La migration `V8__temporary_passwords.sql` ajoute à `siyana.users` la colonne `must_change_password`, booléen obligatoire, faux par défaut : les comptes existants gardent leur mot de passe. Elle vaut vrai après la création d’un compte, une réinitialisation par l’administrateur ou la création du premier administrateur au démarrage. Tant qu’elle est vraie, les routes protégées répondent `403 PASSWORD_CHANGE_REQUIRED` ; un changement de mot de passe la remet à faux ([ADR-034](decisions.md#adr-034--comptes-mots-de-passe-temporaires-et-premier-administrateur-45)). `password_hash` ne contient que l’empreinte BCrypt : le mot de passe temporaire n’est jamais enregistré en clair.

### Trace d’audit créée par V9 (SOC-05)

La migration `V9__audit_events.sql` crée la table suivante dans le schéma `siyana` ([ADR-035](decisions.md#adr-035--trace-daudit-métier-44)). Toutes les colonnes sont obligatoires. Un événement est écrit dans la transaction du changement qu’il décrit : un changement annulé ne laisse aucun événement.

| Table | Colonnes et contraintes |
|---|---|
| `audit_events` | `id` entier 64 bits généré par la base, clé primaire ; il donne l’ordre d’enregistrement et sert de curseur de lecture, du plus récent au plus ancien. `occurred_at` est la date du serveur en UTC (`timestamptz`), tirée de l’horloge de l’application et tronquée à la microseconde, jamais celle du client. `actor_id` UUID, clé étrangère vers `users.id` : le compte de la session, jamais une valeur du corps de la requête. `action` et `resource_type` sont des textes non vides de 64 caractères au plus. `resource_id` est l’UUID de la ressource. L’index `(resource_type, resource_id, id)` sert la lecture par ressource. `details` est un objet JSON (`jsonb`) qui résume l’état après le changement, sans mot de passe, empreinte ni jeton. Des déclencheurs refusent `UPDATE`, `DELETE` et `TRUNCATE` : la trace est en ajout seul. |

Les actions enregistrées sont les suivantes.

| Action | Ressource | `details` |
|---|---|---|
| `ACCOUNT_CREATED` | `ACCOUNT` | `email`, adresse normalisée du compte créé ; jamais le mot de passe temporaire ni son empreinte |
| `PASSWORD_RESET` | `ACCOUNT` | objet vide : ni mot de passe temporaire, ni empreinte |
| `SITE_CREATED` | `SITE` | `code`, `name` |
| `LINE_CREATED` | `LINE` | `code`, `name`, `siteId` |
| `ROLES_ASSIGNED` | `ACCOUNT` | `roles`, rôles détenus après l’affectation |
| `SITES_ASSIGNED` | `ACCOUNT` | `siteIds`, sites affectés après l’affectation, triés par identifiant |
| `WORK_ORDER_PLANNED` | `WORK_ORDER` | `status`, `technicianId`, `plannedAt` : première planification d’un OT `NEW` |
| `WORK_ORDER_REASSIGNED` | `WORK_ORDER` | `status`, `technicianId`, `plannedAt` : technicien ou date modifiés sur un OT `PLANNED` |
| `WORK_ORDER_STARTED`, `WORK_ORDER_WAITING_PART`, `WORK_ORDER_RESUMED` | `WORK_ORDER` | `status`, état obtenu |
| `WORK_ORDER_CANCELLED`, `WORK_ORDER_INTERRUPTED` | `WORK_ORDER` | `status`, `reason` : motif du responsable |

Comme ceux des fiches machines, les événements des OT ne sont pas servis par la lecture d’administration `GET /api/v1/admin/audit-events` ([ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)).

### Planification et états d’un OT ajoutés par V12 (INT-04, INT-05)

La migration `V12__work_order_assignment.sql` modifie `work_orders` ([ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)).

| Colonne ou contrainte | Règle |
|---|---|
| `status` | `NEW`, `PLANNED`, `IN_PROGRESS`, `WAITING_PART` ou `CANCELLED`. La planification produit `PLANNED` ; le démarrage, l’attente de pièce, la reprise, l’annulation et l’interruption (INT-05) produisent les trois autres états. Les états terminé et clôturé seront ajoutés avec INT-06 et INT-07. |
| `assignee_id` | UUID facultatif, clé étrangère vers `users.id` : le technicien affecté, un seul par OT. |
| `planned_at` | Date prévue facultative, en UTC (`timestamptz`). |
| `work_orders_planning_check` | `assignee_id` et `planned_at` sont tous deux renseignés ou tous deux vides : un OT est planifié lorsque l’affectation et la date sont définies (CDC, section 8). |
| `work_orders_assignee_check` | Un OT `NEW` n’a pas de technicien ; un OT `PLANNED`, `IN_PROGRESS` ou `WAITING_PART` en a un. Un OT `CANCELLED` garde celui qu’il avait. |

`version` augmente de 1 à chaque planification et à chaque transition. L’auteur et la date de chaque changement, et le motif d’une annulation ou d’une interruption, sont conservés dans `audit_events`.

### Fiche machine ajoutée par V10 (EQ-01)

La migration `V10__equipment_records.sql` ajoute à `equipment` les colonnes suivantes ([ADR-036](decisions.md#adr-036--fiche-machine-47)). Les textes sont enregistrés sans espaces autour et ne sont jamais vides.

| Colonne | Contraintes |
|---|---|
| `code` | Texte obligatoire de 32 caractères au plus. Code métier unique pour toute la PME sans tenir compte de la casse : l’index unique `equipment_code_key` porte sur `upper(code)`. La casse saisie est conservée. |
| `name` | Texte obligatoire de 160 caractères au plus. |
| `model` | Texte facultatif de 160 caractères au plus, `NULL` s’il n’est pas connu. |
| `serial_number` | Texte facultatif de 64 caractères au plus, `NULL` s’il n’est pas connu. |
| `criticality` | Obligatoire : `HIGH`, `MEDIUM` ou `LOW` (Haute, Moyenne, Faible). |
| `state` | Obligatoire : `IN_SERVICE` ou `OUT_OF_SERVICE` (En service, Hors service). L’archivage relève d’EQ-05. |
| `location` | Emplacement obligatoire en texte libre de 160 caractères au plus. |
| `version` | Entier 64 bits positif ou nul, 0 à la création ; chaque modification l’augmente de 1. |

Le site et la ligne ne changent pas après la création. Les machines présentes avant V10, celles des bases pilotes G2, reçoivent des valeurs déterministes : `code` vaut l’identifiant sans tirets en majuscules (32 chiffres hexadécimaux) ; `name` reprend le plus petit nom de la machine dans `sync_work_order`, sans espaces autour, ou à défaut le code ; `criticality` vaut `MEDIUM`, `state` `IN_SERVICE`, `location` le nom de la ligne et `version` 0. Le responsable maintenance corrige ensuite ces valeurs par la modification de la fiche.

Les événements d’audit des fiches machines sont des données métier : ils ne sont pas servis par la lecture d’administration `GET /api/v1/admin/audit-events`, qui ne renvoie que les ressources `ACCOUNT`, `SITE` et `LINE`.

| Action | Ressource | `details` |
|---|---|---|
| `EQUIPMENT_CREATED` | `EQUIPMENT` | `siteId`, `lineId`, `code`, `name`, `model`, `serialNumber`, `criticality`, `state`, `location`, `version` après la création |
| `EQUIPMENT_UPDATED` | `EQUIPMENT` | mêmes champs après la modification |

### Demandes d’intervention créées par V11 (INT-01, INT-02)

La migration `V11__intervention_requests.sql` crée la table suivante dans le schéma `siyana` ([ADR-037](decisions.md#adr-037--saisie-suivi-et-décision-dune-di-50-51)). La photo facultative d’INT-01 et le lien vers un épisode de panne (PAN-01) ne sont pas encore portés par la table.

| Table | Colonnes et contraintes |
|---|---|
| `intervention_requests` | `id` UUID, clé primaire, généré par le serveur. `site_id` UUID, clé étrangère vers `sites.id`. `equipment_id` UUID. La clé étrangère composite `(equipment_id, site_id)` vers `equipment(id, site_id)` impose que la DI porte le site de sa machine. `symptom` texte de 1 000 caractères au plus, non vide et sans espace de début ni de fin. `severity` vaut `LOW`, `NORMAL`, `HIGH` ou `CRITICAL`. `machine_stopped` booléen obligatoire. `stopped_at` heure UTC de l’arrêt (`timestamptz`), renseignée si et seulement si `machine_stopped` est vrai. `status` vaut `SUBMITTED` par défaut, puis `ACCEPTED` ou `REJECTED`. `requested_by` UUID, clé étrangère vers `users.id`, tiré de la session. `requested_at` date UTC de soumission par le serveur. `decided_by` UUID, clé étrangère vers `users.id`, `decided_at` date UTC de la décision et `decision_reason` motif de 1 000 caractères au plus, non vide et sans espace de début ni de fin : les trois sont nuls tant que la DI est soumise et renseignés dès qu’elle est acceptée ou rejetée. `version` entier positif ou nul, 0 à la soumission, incrémenté par la décision. Les index `(site_id, status)` et `(requested_by)` servent la liste du responsable et celle de l’auteur. |

Les événements d’audit des DI sont des données métier : ils ne sont pas servis par la lecture d’administration `GET /api/v1/admin/audit-events`.

| Action | Ressource | `details` |
|---|---|---|
| `REQUEST_SUBMITTED` | `INTERVENTION_REQUEST` | `status` (`SUBMITTED`), `siteId`, `equipmentId`, `severity`, `machineStopped` ; jamais le symptôme, texte libre |
| `REQUEST_ACCEPTED` | `INTERVENTION_REQUEST` | `status` (`ACCEPTED`), `reason`, motif de la décision |
| `REQUEST_REJECTED` | `INTERVENTION_REQUEST` | `status` (`REJECTED`), `reason`, motif de la décision |

### Lien entre un OT et sa DI ajouté par V13 (INT-03, INT-02)

La migration `V13__work_order_request_link.sql` relie un OT correctif à la DI acceptée à laquelle il répond ([ADR-041](decisions.md#adr-041--ot-créé-depuis-une-di-acceptée-52-51)). Une DI acceptée peut être liée à plusieurs OT (CDC, section 8). Les OT existants gardent un lien vide.

| Colonne ou contrainte | Règle |
|---|---|
| `intervention_requests (id, site_id, equipment_id)` | Unicité ajoutée pour servir de cible à la clé composite de `work_orders`. |
| `work_orders.request_id` | UUID facultatif, indexé : la DI à laquelle répond l’OT, `NULL` pour un OT sans DI, préventif notamment. |
| Clé étrangère `(request_id, site_id, equipment_id)` | Vers `intervention_requests (id, site_id, equipment_id)` : un OT lié porte le site et la machine de sa DI. Elle n’est pas contrôlée quand `request_id` est `NULL`. |
| `work_orders_request_kind_check` | Un OT lié à une DI est `CORRECTIVE`. |

L’état `ACCEPTED` de la DI est contrôlé par le serveur à la création de l’OT, sous un verrou partagé de la ligne de la DI ; une DI acceptée ne change plus d’état. La création d’un OT n’écrit pas d’événement d’audit.

### Rapports d’intervention créés par V15 (INT-06)

La migration `V15__work_reports.sql` crée les tables suivantes dans le schéma `siyana` ([ADR-043](decisions.md#adr-043--rapport-dintervention--diagnostic-actions-et-temps-55)). Le technicien affecté écrit le diagnostic et les actions par la commande de synchronisation `WORK_REPORT`.

| Table | Colonnes et contraintes |
|---|---|
| `work_reports` | Clé primaire `(work_order_id, technician_id)` : un rapport par OT et par technicien. `work_order_id` UUID, clé étrangère vers `work_orders.id`. `technician_id` UUID, clé étrangère vers `users.id`, auteur tiré de la session. `diagnosis` et `actions` textes facultatifs de 4 000 caractères au plus, conservés tels que saisis ; une contrainte exige que l’un des deux soit renseigné. `version` entier, 1 à la création, augmenté de 1 à chaque modification acceptée. `revision` entier unique, révision du journal de la dernière modification. `operation_id` UUID de la dernière commande appliquée. `observed_at` date du téléphone et `received_at` date d’enregistrement serveur de la dernière modification, en `timestamptz`. |
| `work_report_operations` | Reçu idempotent et entrée de journal de chaque commande de rapport appliquée. Clé primaire `(account_id, operation_id)`. `device_id`, `work_order_id`, `base_version` (0 ou plus), `diagnosis`, `actions` et `observed_at` conservent le contenu qu’une reprise doit reproduire. `revision` entier unique et `acknowledged_version`, égale à `base_version + 1`, forment l’accusé initial. `received_at` conserve la date d’enregistrement de cette révision côté serveur. L’index `(account_id, revision)` sert la lecture du journal. La clé étrangère `(work_order_id, account_id)` vers `work_reports (work_order_id, technician_id)` rattache le reçu à son rapport. |

### Lignes de temps créées par V16 (INT-06)

La migration `V16__work_time_entries.sql` ajoute `siyana.work_time_entries`. Chaque ligne enregistre un temps humain et sert de reçu idempotent et d’entrée de journal. Le couple `(work_order_id, account_id)` désigne le même rapport que `work_reports (work_order_id, technician_id)`. Les deux clés étrangères couvrent directement l’OT et le compte afin de permettre la saisie du temps avant le diagnostic.

| Colonnes ou contraintes | Règle |
|---|---|
| `account_id`, `entry_id` | UUID obligatoires. Clé primaire `(account_id, entry_id)`. Le compte vient de la session et référence `users.id`. Le mobile crée `entry_id`. |
| `work_order_id`, `device_id`, `operation_id` | UUID obligatoires. `work_order_id` référence `work_orders.id`. La contrainte d’unicité `(account_id, operation_id)` permet de retrouver le reçu. |
| `started_at`, `ended_at`, `duration_minutes` | Début et fin en `timestamptz`, durée entière de 0 à 2 147 483 647 minutes. La base impose que la durée corresponde à l’écart entre la fin et le début. L’index `(account_id, started_at)` sert à rechercher les chevauchements. Le serveur vérifie cette règle sur tous les OT du technicien sous le verrou du journal. La contrainte d’exclusion `work_time_entries_no_overlap` (extension `btree_gist`) la garantit dans la base pour les durées non nulles, sur l’intervalle semi-ouvert `[started_at, ended_at)` de chaque compte. |
| `observed_at`, `received_at`, `revision` | Date de saisie sur le téléphone, date d’enregistrement côté serveur en `timestamptz`, et révision positive unique du journal. Les trois valeurs sont obligatoires. Le reçu garde la révision initiale et renvoie la version fixe 1. |

### Modèle des plans calendrier et de leurs occurrences (PRE-01, PRE-04)

Le modèle [ADR-046](decisions.md#adr-046--plans-préventifs-calendrier-et-génération-idempotente) prévoit trois tables dans `siyana`. V17 crée la table du plan, celle de sa checklist et leurs index d’accès. V18 a été acceptée le 2027-01-02. Elle ajoute à `work_orders` le lien facultatif vers le plan, crée la table des occurrences et ajoute l’index des candidats du job. Les références utilisent `ON DELETE NO ACTION`. Les UUID sont attribués par le serveur. Les colonnes sont obligatoires sauf mention contraire.

| Table | Colonne | Type et contrainte |
|---|---|---|
| `preventive_plans` | `id` | `uuid`, clé primaire. |
| | `equipment_id`, `site_id` | `uuid`. Clé étrangère composite vers `equipment (id, site_id)`. Site dérivé de l’équipement et couple immuable après la création. |
| | `frequency_days` | `integer`, strictement positif. |
| | `anchor_date` | `date` civile de site, entre `0001-01-01` et `9999-12-31`. Fixe la phase. Une date antérieure à la création ne crée aucune occurrence historique. |
| | `next_due_date` | `date` civile, nullable lorsqu’aucune autre date de la règle n’est représentable. Si renseignée, au moins égale à `anchor_date`, au plus égale à `9999-12-31` et écart en jours divisible par `frequency_days`. Curseur technique. À la création, première date alignée au plus tôt le jour local de `created_at`. Après une modification acceptée du calendrier, première date alignée au plus tôt le lendemain local de la modification. |
| | `active` | `boolean`, vrai par défaut. |
| | `version` | `bigint`, positif ou nul, 0 par défaut. |
| | `created_by` | `uuid`, clé étrangère vers `users.id`, auteur issu de la session. |
| | `created_at`, `updated_at` | `timestamptz`, dates serveur en UTC. À la création, les deux valeurs sont identiques. Seule une modification métier actualise `updated_at`. |
| `checklist_items` | `plan_id` | `uuid`, clé étrangère vers `preventive_plans.id`. |
| | `position` | `integer`, de 1 à 100. Clé primaire `(plan_id, position)`. Le serveur numérote les positions sans trou lors du remplacement de la liste. Une checklist vide ne produit aucune ligne. |
| | `label` | `varchar(160)`, avec `CHECK (label = btrim(label) AND char_length(label) > 0)`. Le serveur valide et normalise le libellé avant écriture. |
| `preventive_occurrences` | `plan_id` | `uuid`, clé étrangère vers `preventive_plans.id`. |
| | `due_date` | `date` civile de site, entre `0001-01-01` et `9999-12-31`. Clé primaire `(plan_id, due_date)`. |
| | `work_order_id` | `uuid`. Clé étrangère composite `(work_order_id, plan_id)` vers `work_orders (id, preventive_plan_id)`. Un OT couvre une ou plusieurs occurrences après le commit de sa génération. |

| Contraintes et index complémentaires | Usage |
|---|---|
| `preventive_plans (id, equipment_id, site_id)` unique (V18) | Cible de la clé étrangère du lien de génération. |
| Index `preventive_plans (site_id, id)` et `(equipment_id, site_id)` | Lecture par sites et index de la clé étrangère vers l’équipement. |
| Index partiel `preventive_plans (next_due_date, id) WHERE active AND next_due_date IS NOT NULL` (V18) | Candidats du job, classés par échéance puis par identifiant. |
| `work_orders.preventive_plan_id` | `uuid` facultatif. Clé étrangère `(preventive_plan_id, equipment_id, site_id)` vers `preventive_plans (id, equipment_id, site_id)`. Si renseignée, `kind = 'PREVENTIVE'` et `request_id IS NULL`. Les OT existants et manuels gardent `NULL`. Le lien est fixé à la création automatique. |
| `work_orders (id, preventive_plan_id)` unique | Cible de la clé étrangère des occurrences. |
| Index `work_orders (preventive_plan_id, equipment_id, site_id) WHERE preventive_plan_id IS NOT NULL` | Accès aux OT d’un plan, ouverts ou historiques, et index de la clé étrangère du lien de génération. |
| Index unique partiel `work_orders (preventive_plan_id) WHERE preventive_plan_id IS NOT NULL AND status NOT IN ('CANCELLED', 'CLOSED')` | Un seul OT ouvert par plan, avec les états terminaux prévus par le CDC. L’état `CLOSED` sera introduit par une autre livraison. |
| Index `preventive_occurrences (work_order_id, due_date)` | Lecture des dates couvertes dans l’ordre civil et index de la clé étrangère, puisque chaque `work_order_id` désigne un seul plan. |

Les occurrences sont des lignes historiques. Le job inscrit les dates manquantes et avance `next_due_date` dans la même transaction que la création ou le rattachement à un OT. Le curseur technique ne modifie ni la version métier du plan ni sa date de modification. Une nouvelle règle ou une désactivation ne modifie ni leurs dates ni leurs liens. Le rattrapage couvre uniquement les dates survenues depuis le jour de création pendant l’activité du plan. Pour un OT automatique, `work_orders.due_at` (`timestamptz`) représente la dernière minute de la plus ancienne journée locale couverte. Le serveur retranche une minute au premier instant valide du jour local suivant dans le fuseau IANA du site et enregistre le résultat en UTC. Un rattachement ultérieur conserve cette échéance. Dans le périmètre calendrier, l’OT n’embarque aucune copie de la checklist.

### Modèle proposé des épisodes de panne (V19)

La migration envisagée dans [ADR-048](decisions.md#adr-048--épisodes-de-panne-et-remise-en-service-56-57) ajoute une table dans `siyana` et deux liens facultatifs. Les heures métier et serveur utilisent `timestamptz`, en UTC. Les identifiants référencent des lignes existantes avec `ON DELETE NO ACTION`. Les options métier en attente figurent dans l’ADR.

| Table | Colonne | Type et règle proposée |
|---|---|---|
| `failure_episodes` | `id` | `uuid`, clé primaire attribuée par le serveur. Une ligne représente une panne. |
| | `equipment_id`, `site_id` | `uuid` obligatoires. FK composite `(equipment_id, site_id)` vers `equipment(id, site_id)`. La machine et le site sont repris de la DI et restent fixes. |
| | `started_at` | `timestamptz` obligatoire. Début effectif validé à l’acceptation et corrigeable par commande motivée. La DI conserve l’heure déclarée d’origine. |
| | `validated_by`, `validated_at` | `uuid` obligatoire référant `users.id` et `timestamptz` obligatoire. Auteur de session et date serveur de la première validation. L’audit trace les corrections suivantes. |
| | `restored_at`, `restored_by` | `timestamptz` et `uuid` référant `users.id`. Tous deux nuls pendant l’arrêt, puis renseignés ensemble. L’heure de remise en service est l’heure métier, au plus tôt égale au début. La trace d’audit contient séparément l’heure d’enregistrement. |
| | `version` | `bigint`, obligatoire, initialisée à 0, `CHECK (version >= 0)`. Incrément par correction ou remise en service. |
| `intervention_requests` | `failure_episode_id` | `uuid` facultatif. FK `(failure_episode_id, site_id, equipment_id)` vers `failure_episodes(id, site_id, equipment_id)`. `CHECK (failure_episode_id IS NULL OR status = 'ACCEPTED')`. |
| `work_orders` | `failure_episode_id` | `uuid` facultatif. FK `(request_id, failure_episode_id)` vers `intervention_requests(id, failure_episode_id)` et `CHECK (failure_episode_id IS NULL OR request_id IS NOT NULL)`. La FK V13 garantit le site et la machine de la DI et la contrainte V13 impose un OT correctif lorsqu’une DI est liée. Le service copie le lien lors de la création depuis la DI. |

La base vérifie `(restored_at IS NULL) = (restored_by IS NULL)` et `restored_at IS NULL OR restored_at >= started_at`. La borne `started_at <= validated_at` reste soumise à A4b, ainsi que le refus d’une remise en service postérieure à sa validation serveur dans le service. Les unicités `failure_episodes(id, site_id, equipment_id)` et `intervention_requests(id, failure_episode_id)` servent de cibles aux FK composites. Aucun lien d’épisode n’est rempli pour l’historique existant. Une FK nullable ne force pas l’héritage de l’épisode dans un OT dont le lien est vide. Cette copie et l’immuabilité des liens après leur établissement relèvent des commandes.

Proposer les index `failure_episodes(site_id, equipment_id, id)` pour la liste paginée, `intervention_requests(failure_episode_id)` et `work_orders(failure_episode_id)` pour retrouver les liens renseignés. La recherche des candidats se limite à la machine. L’unicité éventuelle d’un épisode ouvert par machine reste soumise à A2a.

| Action dans `audit_events` | Ressource | `details` |
|---|---|---|
| `FAILURE_EPISODE_STARTED` | `FAILURE_EPISODE` | `requestId`, `declaredStoppedAt`, `startedAt`, `startReason` si l’heure diffère. |
| `FAILURE_EPISODE_START_CORRECTED` | `FAILURE_EPISODE` | `previousStartedAt`, `startedAt`, `reason` et `version`. |
| `FAILURE_EPISODE_RESTORED` | `FAILURE_EPISODE` | `restoredAt` et `version`. |
| `REQUEST_ACCEPTED` | `INTERVENTION_REQUEST` | Champs existants et `failureEpisodeId` en cas de rattachement. |

Les lignes `downtime_intervals` et `repair_sessions` restent conceptuelles jusqu’à PAN-04.

## 3. Tables de synchronisation

| Serveur | Fonction |
|---|---|
| `sync_devices` | Relier un appareil à un compte (V14) ; la révocation relève de SOC-06 |
| `processed_operations` | Mémoriser l'identifiant, l'empreinte du contenu et le résultat d'une opération reçue |
| `sync_changes` | Journal durable des mises à jour, suppressions logiques et retraits d'accès |
| `sync_clock` | Produire un ordre de changement compatible avec les commits |

Au jalon G2, une ligne de `sync_report` représente une note, son entrée du
journal et son reçu idempotent. `base_version` conserve la valeur envoyée,
et `acknowledged_version` la version de l’OT lors de l’accusé initial.
`observed_at` et `received_at` sont des `timestamptz` qui conservent
respectivement la date du téléphone et la date d’enregistrement serveur.
La migration V4 conserve la version des reçus historiques et laisse leurs
dates à `NULL`.

Depuis V7, une clé étrangère `NOT VALID` relie `sync_work_order.id` à
`work_orders.id` : toute nouvelle ligne de la projection pilote désigne un
OT réel. Les lignes G2 créées avant V7 sans OT restent en place, car leurs
notes et leurs reçus les référencent, mais elles n’apparaissent dans aucune
lecture ni commande de synchronisation. Celles-ci exigent que le site de
l’OT soit affecté au compte (SOC-02, ADR-033). La colonne `version` de
`sync_work_order` reste celle des accusés de synchronisation.

Depuis INT-04, la planification d’un OT écrit sa ligne `sync_work_order` dans
la même transaction : `account_id` désigne le technicien affecté et
`equipment_id` la machine de l’OT ; `equipment_name` reprend le nom de la
fiche machine à chaque planification. `version` reste celle des accusés de
note ([ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)).

La migration `V14__sync_devices.sql` crée `sync_devices` (SYN-01,
[ADR-039](decisions.md#adr-039--enregistrement-de-lappareil-et-contenu-du-chargement-initial-61-62)).
Toutes les colonnes sont obligatoires.

| Colonne ou contrainte | Règle |
|---|---|
| `account_id` | UUID, clé étrangère vers `users.id` : le compte de la session qui enregistre l’appareil. |
| `device_id` | UUID créé une fois par l’application et envoyé dans chaque commande. |
| `registered_at` | Date UTC du premier enregistrement par le serveur (`timestamptz`). |
| `last_registered_at` | Date UTC du dernier enregistrement par le serveur (`timestamptz`), seule valeur modifiée par une répétition. |
| Clé primaire `(account_id, device_id)` | Le même appareil enregistré par deux comptes donne deux lignes. |

Depuis V15, le journal incrémental réunit les notes de `sync_report` et les
modifications acceptées de `work_report_operations`, ordonnées par révision.
Le chargement initial avec `includeWorkReports=true` utilise `work_reports.revision` pour servir le dernier
état de chaque rapport dans son instantané. Depuis V16, le chargement
initial et le journal incrémental ajoutent les lignes autorisées de
`work_time_entries` quand `includeWorkTimes=true`. Le chargement initial ne
retient les rapports et les temps que pour les OT `PLANNED`, `IN_PROGRESS` ou
`WAITING_PART`. Un même
`operation_id` ne sert qu’une fois par compte, pour une note, une modification du rapport ou une ligne de temps
([ADR-043](decisions.md#adr-043--rapport-dintervention--diagnostic-actions-et-temps-55)).

| SQLite | Fonction |
|---|---|
| Tables métier locales | Copie autorisée des OT, équipements, checklists, pièces et documents sélectionnés |
| `local_drafts` | Saisie de l'utilisateur distincte de la copie serveur |
| `pending_operations` | File durable : UUID, dépendances, commande, version attendue, statut et tentatives |
| `pending_attachments` | Chemin privé de photo, empreinte, parent et état d'envoi |
| `sync_state` | Curseur appliqué, compte/appareil et version du schéma |
| `sync_conflicts` | Copie locale, version serveur et résolution choisie |

La tranche Android G2 (MOB-03) utilise un fichier SQLite par compte.
`report_draft` stocke le brouillon de rapport, son OT et la version de
base. Depuis SQLite v4, il stocke aussi `observed_at` en UTC lors de
l’enregistrement local. `pending_operations` stocke l’UUID stable et la référence au
brouillon. Le champ `state` distingue les états `draft` (modifiable),
`frozen` (envoyé ou prêt à renvoyer), `sent` (acquitté) et `blocked`
(à résoudre). Seuls les deux premiers états entrent dans les envois.

Tant qu’une opération n’a jamais été envoyée, elle lit le brouillon courant :
une modification hors ligne conserve le même `operationId`. Au premier envoi,
la transaction qui lit le rapport fige son état avant toute requête réseau.
Le pilote interdit ensuite de modifier le brouillon lié. Chaque reprise
relit donc le même texte, le même OT, la même version de base et la même date
métier. SQLite v4 laisse les anciens brouillons sans date. Un brouillon
modifiable attend un nouvel enregistrement explicite. Une commande déjà
figée conserve son contenu initial.

SQLite v3 reconnaît les deux formats v2. La file du socle reçoit un état
`draft` par défaut. La file du pilote conserve ses états lors du renommage
de `pending_operation` en `pending_operations`. L’index privé de chaque
serveur associe le courriel au compte. À la première ouverture du fichier
de ce compte, une transaction importe uniquement ses brouillons, commandes,
OT, changements et curseur, ainsi que l’UUID de l’appareil. Le marqueur
`imported` empêche de réimporter une commande déjà acquittée. Le fichier
d’origine reste conservé dans le stockage privé pour les comptes non migrés.
Dans le fichier du compte, la clé `last_sync:<compte>` de `pilot_meta`
conserve en UTC la date de la dernière synchronisation terminée. Elle est
écrite avec la dernière page appliquée. Une tentative interrompue conserve
la date précédente. Un cache antérieur sans cette clé reste lisible.

SQLite v5 (MOB-01) ajoute à `pilot_work_order` l’équipement, le type, la
priorité, l’état, l’échéance et le début planifié de l’OT, en UTC pour les
dates, et crée `pilot_equipment` pour les machines des OT téléchargés : code,
nom, modèle, numéro de série, criticité, état, emplacement, site et ligne.
Le chargement initial remplace ces deux tables, les changements et le curseur
dans une même transaction ; brouillons et file restent intacts. La migration
garde les brouillons, la file, les `operationId` et l’UUID de l’appareil. Les
OT déjà en cache gardent leurs nouvelles colonnes vides et restent ouvrables
hors ligne jusqu’au prochain chargement initial.

SQLite v6 (INT-06) ajoute `type`, `diagnosis` et `actions` à
`report_draft`. Un brouillon `WORK_REPORT` et une note peuvent coexister
sur le même OT. Les lignes historiques gardent leurs textes, dates, états
et identifiants d’opération. `pilot_work_report` conserve par compte et OT
le diagnostic, les actions et leur version côté serveur. Un téléchargement
ne remplace pas un brouillon. Un acquittement met à jour la file et cette
copie dans la même transaction, sans faire reculer la version du rapport.
Une modification conserve sa version de départ et son UUID jusqu’au premier
envoi, puis le contenu est figé pour les reprises.

La migration vers SQLite v7 efface aussi le curseur enregistré : il couvre des
rapports et des temps que les versions précédentes ne demandaient pas. Sans
nouveau chargement initial, le journal est donc relu depuis le début.

SQLite v7 (INT-06) ajoute `entry_id`, `started_at` et `duration_minutes` à
`report_draft`, et `failure_code` à `pending_operations` pour garder le motif
du refus d’une ligne de temps, d’un rapport ou d’une note ; il reste vide
pour les envois refusés avant cette version. Chaque ligne `WORK_TIME` a son brouillon et son
opération : plusieurs temps coexistent sur un OT avec la note et le rapport.
`pilot_work_time` conserve par compte les lignes confirmées par le serveur,
avec leur OT, leur début en UTC et leur durée en minutes entières. La clé
`(account_id, entry_id)` évite qu’un acquittement et le journal ajoutent deux
fois la même ligne. La migration ne modifie ni les brouillons ni les commandes
déjà figées.

## 4. Contraintes communes

- Utiliser des UUID pour les ressources créables depuis le mobile, notamment rapports, temps, relevés et pièces déclarées.
- Utiliser `version` pour les entités éditables et `created_at`, `updated_at` côté serveur. Conserver séparément `observed_at` pour la date métier issue du téléphone.
- Stocker les dates serveur en UTC et afficher le fuseau du site, initialement `Africa/Casablanca`. Ne pas coder un décalage fixe.
- Utiliser `NUMERIC` et `BigDecimal` pour quantités et coûts, avec la règle d'arrondi d'ADR-016. Conserver MAD comme devise du pilote.
- Définir les clés étrangères et unicités en base, notamment celles des occurrences préventives et des opérations idempotentes.
- Archiver les référentiels utilisés. Conserver les tombstones nécessaires à la suppression des copies mobiles.
- Indexer les accès réellement utilisés : OT par technicien/état, équipement par site/code, épisodes par équipement/date et journal de sync par révision.

## 5. Points à confirmer avant les migrations

| Point | Référence |
|---|---|
| Entité portant le taux horaire de référence défini par ADR-012 | PIL-02 |
| Entité « magasin » : un magasin par site, sans table dédiée | Planning, sections 1 et 8 |
| Rattachement de `operating_windows` à un site ou à un équipement | PAN-03 |
