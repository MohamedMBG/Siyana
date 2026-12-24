# Journal du sprint 2 — socle technique et première synchronisation

## Planification du 8 décembre 2026

Le lot G2 couvre les semaines 3 à 6 du calendrier approuvé. Il mobilise 63 h au premier créneau (35 h pour A, 28 h pour B), puis 18 h au second (10 h pour A, 8 h pour B). Le reste du second créneau appartient au lot G3. Les 81 h du lot G2 sont une estimation. [CDC v1.0](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md) · [Répartition approuvée](https://github.com/MohamedMBG/Siyana/blob/6a52a60/docs/estimation-backlog.md) · [Suivi G2](https://github.com/MohamedMBG/Siyana/issues/8)

Trois exigences dépassaient la limite de 12 h par ticket. Leurs six sous-tickets reprennent les estimations du backlog et précisent les dépendances et les preuves attendues. Leurs 48 h sont comprises dans les 81 h.

| Exigence | Premier sous-ticket | Second sous-ticket |
|---|---|---|
| SOC-01, session | [API, renouvellement et révocation](https://github.com/MohamedMBG/Siyana/issues/135) · A, 12 h | [Connexion et déconnexion des clients](https://github.com/MohamedMBG/Siyana/issues/136) · B, 6 h |
| MOB-03, écriture locale durable | [Écriture atomique du brouillon et de la commande](https://github.com/MohamedMBG/Siyana/issues/137) · B, 8 h | [Reprise du rapport et de la file après redémarrage](https://github.com/MohamedMBG/Siyana/issues/138) · B, 6 h |
| NFR-QUAL-01, construction et CI | [Vérifications du backend et démarrage sous Docker](https://github.com/MohamedMBG/Siyana/issues/139) · A, 8 h | [Vérifications du web et du mobile](https://github.com/MohamedMBG/Siyana/issues/140) · B, 8 h |

Les décisions de versions et la mise en place des modules conditionnent leurs vérifications en CI. L’écriture locale doit être disponible avant la preuve de reprise. Les développeurs vérifient les prérequis de chaque ticket avant de l’engager.

## Preuves attendues à G2

- **R04 · reprise locale.** Réussie sur Android physique le 24 décembre 2026 avec `main` à `9dc351b`. Le relevé figure ci-dessous et dans [#138](https://github.com/MohamedMBG/Siyana/issues/138).
- **R04 · mise à jour en place.** Réussie sur Android physique le 20 décembre 2026. Le relevé figure ci-dessous.
- **R05 · accusé perdu et rejeu.** Réussi sur Android physique le 20 décembre 2026, puis rejoué avec succès le 24 décembre 2026 avec `main` à `9dc351b`. La [recette G2](g2-recette.md#r05--perte-du-premier-accusé) décrit les preuves à conserver.
  - SHA complet du backend et de la source de l’APK, SHA-256 de l’APK installé, modèle du téléphone, version Android et heures UTC de l’essai.
  - Capture « En attente de confirmation » avant le rejeu, puis capture « Synchronisé ».
  - Deux corps de commande identiques et leurs deux reçus HTTP 200 identiques. Un changement du journal pour le même UUID.
  - Trois relevés SQL montrant une seule note, une seule révision publiée, une version d’OT inchangée et les dates `observedAt` et `receivedAt` préservées au rejeu.
- **Intégration.** SHA retenu : `main` à `9dc351b`. La CI ne s’exécute que sur les pull requests ; la tête `52c2099` de [#156](https://github.com/MohamedMBG/Siyana/pull/156) a exactement la même arborescence que `9dc351b`. Ses exécutions ont réussi le 24 décembre 2026 : [backend et compose](https://github.com/MohamedMBG/Siyana/actions/runs/51576206747), [web](https://github.com/MohamedMBG/Siyana/actions/runs/51576206925), [mobile](https://github.com/MohamedMBG/Siyana/actions/runs/51576206786), [conventions](https://github.com/MohamedMBG/Siyana/actions/runs/51576206773) et [analyse des secrets](https://github.com/MohamedMBG/Siyana/actions/runs/51576206750).
- **Conception.** Dossier v1 et protocole v0 relus et acceptés le 24 décembre 2026 ([relevé](#relecture-de-la-conception-du-24-décembre-2026)). [ADR-021](../adr-021-sync-clock.md) documente le verrou du journal. [ADR-027](../decisions.md#adr-027--notes-textuelles-additives-au-jalon-g2-155) documente l’option 3, acceptée par les développeurs A et B le 15 décembre 2026 hors GitHub ([#155](https://github.com/MohamedMBG/Siyana/issues/155)), puis implémentée par [#151](https://github.com/MohamedMBG/Siyana/pull/151).

Le suivi démarre en planification. Les heures consommées, la réserve et les résultats de recette seront consignés au fil du sprint.

## Relecture de la conception du 24 décembre 2026

Le [dossier de conception v1](../design-v1.md), le [protocole v0](../sync-protocol.md) et le [contrat OpenAPI v0](../openapi-v0.yml) ont été confrontés au code de `main` à `538356f` : service et contrôleur de synchronisation, session et rôles du backend, cycle de synchronisation et stockage SQLite du client Flutter, configuration Compose.

- Contrat conforme : verrou `sync_clock` pris avant le contrôle des droits et la recherche du reçu, comparaison du contenu et de l’appareil au rejeu, ajout des notes sans changement de version, bornes du curseur et de la page, limite de 500 éléments du chargement initial, codes d’erreur, PostgreSQL non publié par Compose.
- Constat 1 : le protocole ne disait pas que chaque cycle du mobile commence par un nouveau chargement initial. Le texte est complété.
- Constat 2 : après un `404`, le protocole annonçait la suspension des envois de l’OT. Le mobile envoie chaque note et chacune reçoit son propre refus. Le texte décrit désormais ce comportement, sans effet sur les données grâce aux notes additives d’ADR-027.
- Constat 3 : les deux documents et le contrat OpenAPI se présentaient encore comme soumis à relecture. Leurs mentions de statut sont mises à jour.

Aucun défaut de contrat n’a été relevé. Décision : Mohamed BAGHDAD (développeur A) accepte les deux documents le 24 décembre 2026, après correction des trois constats, selon le travail en solo d’[ADR-032](../decisions.md#adr-032--développement-en-solo-et-revue-des-pull-requests). Aucune relecture du développeur B n’est enregistrée.

## Clôture de G2

Les cinq critères de la porte G2 sont satisfaits le 24 décembre 2026 ([#8](https://github.com/MohamedMBG/Siyana/issues/8)). Les heures consommées, la réserve utilisée, la revue de sprint et la rétrospective ne sont pas consignées dans ce journal ; seuls les développeurs peuvent les fournir. Les exigences parentes encore ouvertes gardent leurs scénarios de recette pour les portes suivantes.

## Vérifications automatisées de la synchronisation

La première répétition du 14 décembre utilisait le [candidat #153](https://github.com/MohamedMBG/Siyana/pull/153),
avant l’intégration des notes additives. La recette courante part de `main`
avec [#151](https://github.com/MohamedMBG/Siyana/pull/151) et
[#152](https://github.com/MohamedMBG/Siyana/pull/152). Le [plan de tests](../test-plan.md)
répertorie les contrôles automatisés du reçu idempotent, du journal et de
la reprise Flutter.

### Vérification locale du 20 décembre 2026

- SHA backend et sources de l’APK debug `0f76e56cf34c552ce227b19e1eb4a1472566f07d`.
- SHA-256 de l’APK debug compilé avec les paramètres de R05 `b598a4eb3b0723d7d608225221b7fca10563ef06d56f0ea6cb725614d2df0234`.
- Le build backend a passé 7 tests sur PostgreSQL 17.12. Le formatage,
  l’analyse Flutter et les 21 tests Flutter ont passé leurs vérifications.
- Sur la base locale neuve, le seed a conservé le compte et l’OT au
  second passage. Deux POST identiques depuis le poste ont rendu le même
  accusé. Les trois lectures SQL ont confirmé une note et une révision
  publiées une seule fois, une version d’OT restée à 0 et les dates
  préservées après rejeu. Le journal a renvoyé le même changement.

### Recette sur Android physique du 20 décembre 2026

Appareil Samsung Galaxy Z Fold4 (SM-F936B), Android 16 (API 36). Les preuves
ont été conservées localement avec des comptes et des ordres fictifs distincts
pour R04 et R05.

- **R04 · reprise locale et mise à jour en place.** Le brouillon fictif est
  resté en attente et modifiable après fermeture forcée sur l’APK v1.
  Les certificats de signature v1 et v2 correspondaient. L’installation
  en place (`adb install -r`, version 1 vers 2), API déconnectée, a conservé
  le texte. Une modification enregistrée hors ligne est restée visible
  et modifiable après une nouvelle fermeture forcée.
- **R05 · accusé perdu et rejeu.** Backend et sources de l’APK
  `0f76e56cf34c552ce227b19e1eb4a1472566f07d`. SHA-256 vérifié sur l’APK installé
  `b598a4eb3b0723d7d608225221b7fca10563ef06d56f0ea6cb725614d2df0234`.
  L’opération `9221f02f-17d4-4c53-863d-03f68856c4ba` était « En attente de
  confirmation » à 19:15:29 UTC avant tout rejeu, puis « Synchronisé »
  à 19:15:35 UTC. Les deux POST avaient le même corps et ont rendu le même
  accusé HTTP 200. Les lectures SQL et le journal ont confirmé une seule note
  à la révision 1 et une version d’OT restée à 0. Les dates
  `observedAt` (`19:15:18.277297Z`) et `receivedAt`
  (`19:15:27.519572Z`) sont restées identiques au rejeu.

### Recette sur Android physique du 24 décembre 2026

Rejeu de R04 et R05 après l’intégration de l’interface du pilote
([#156](https://github.com/MohamedMBG/Siyana/pull/156)). Appareil Samsung
Galaxy Z Fold4 (SM-F936B), Android 16 (API 36). Backend et sources de l’APK
`9dc351b2ae034e01dd40dc71938b9e46f04209da`. Le `clean verify` du backend a
passé 8 tests sur PostgreSQL 17.12. SHA-256 de l’APK debug compilé avec les
paramètres de R05
`59b2a5a0ef23c0503dfa6fd3e6c478243829e8ffc391c21ba1e264fc6a9c717e`.
Ce fichier a été installé par `adb install` ; l’empreinte n’a pas été relue
sur l’appareil.
L’ancienne installation a été désinstallée avant l’essai et la base de
recette était neuve. Comptes, OT et notes fictifs.

- **R05 · accusé perdu et rejeu.** Note enregistrée hors ligne à
  13:40:03 UTC à l’heure du poste. L’horloge du téléphone avançait d’environ
  une seconde sur celle du poste. Avant l’envoi : OT en version 0, journal à 0, aucune note.
  L’opération `89e3b4d3-506c-42a4-aed2-98f65a337b64` était « En attente de
  confirmation » à 13:40:26 UTC, avec une note à la révision 1, un journal à 1 et
  un OT en version 0 en base. Après « Réessayer la synchronisation », le téléphone
  affichait « Synchronisé ». Les deux POST avaient le même corps et ont rendu
  le même accusé HTTP 200 (révision 1, version 0). Le bootstrap précédant le
  second POST contenait un seul changement pour cette opération. Les lectures
  SQL après le rejeu étaient identiques à celles d’avant le rejeu, avec
  `observedAt` (`13:40:04.357564Z`) et `receivedAt` (`13:40:21.460203Z`)
  inchangés. [En attente de confirmation](../images/recette-g2-r05-attente.png)
  · [Synchronisé](../images/recette-g2-r05-synchronise.png)
- **R04 · reprise locale.** Un second OT fictif sans note transmise a été
  téléchargé, puis l’API a été arrêtée et le téléphone passé en mode avion.
  La note enregistrée hors ligne à 13:42:19 UTC est restée « Brouillon local »,
  avec son texte exact et modifiable, après un arrêt forcé et une relance
  hors ligne. Une modification enregistrée hors ligne a été retrouvée après un
  second arrêt forcé. Le serveur n’a reçu aucune note pour cet OT.
  [Tournée après relance](../images/recette-g2-r04-tournee.png)
  · [Brouillon modifié après relance](../images/recette-g2-r04-brouillon.png)

La mise à jour en place de R04 n’a pas été rejouée ; le relevé du
20 décembre 2026 s’applique.
