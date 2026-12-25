# Plan de tests et traçabilité

**Statut : projet, non validé.** La matrice indique les tests automatisés disponibles et les résultats de recette. Les exigences sont celles du [CDC v1.0](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md). Le [planning](Planning_GMAO_PME_14_Semaines.md), sections 14.4 et 15, décrit les lots et les scénarios de recette.

## 1. Règles

- Chaque critère d'acceptation a un test automatisé dont le nom porte l'identifiant, par exemple `INT05_...` (AGENTS.md, section 9).
- Un scénario R n'est noté « passé » qu'après exécution réelle, avec date, version et preuve.
- Cette matrice est mise à jour dans la PR qui livre l'exigence.

## 2. Niveaux de test

| Niveau | Scénarios essentiels | Outils proposés |
|---|---|---|
| Domaine backend | Transitions OT, occurrences préventives, règles stock, coûts et cas KPI | JUnit et tests unitaires ciblés |
| Intégration API/DB | Droits, contraintes, transactions, concurrence, curseur et idempotence | Spring Boot Test avec PostgreSQL de test ; Testcontainers si disponible |
| Mobile | Transaction locale, outbox, dépendances, mapping et reprise | Tests Dart/Flutter avec SQLite de test |
| Interface web | Formulaires métier critiques et affichage d'erreurs | Tests de composants ciblés et quelques parcours Playwright |
| Bout en bout | DI, OT, exécution hors ligne, sync, validation stock et clôture | API + navigateur + téléphone Android réel |
| Exploitation | Installation vide, migrations, redémarrage et restauration | Docker Compose et procédure documentée |

## 3. Matrice de traçabilité

« Sprint » est le sprint prévu de livraison de l'exigence. Les portes de recette sont entre parenthèses. Les prérequis et les reprises particulières sont précisés en section 4.

| Exigence | Priorité | Sprint | Scénarios (porte) | Test automatisé | Résultat |
|---|---|---|---|---|---|
| SOC-01 | P0 | 2 | R11 (G5), R31 (G5) | `SessionIntegrationTest` (connexion, renouvellement, identifiant de compte stable dans les réponses de session, révocation de la session remplacée par une connexion web, réponse de renouvellement perdue, renouvellements concurrents, session échue, déconnexion idempotente et compte désactivé côté API) · [Session Android, reprise de la déconnexion et conservation de la file SQLite](../mobile/test/auth_client_test.dart) · [Retour au formulaire après refus de session](../mobile/test/access_ui_test.dart) · [Confirmation de la déconnexion](../mobile/test/session_ui_test.dart) · [Avertissement à la déconnexion lorsque la file n’a pu être lue](../mobile/test/pilot_screen_test.dart) · [Session web par cookie, chargement des équipements, contrôle des réponses et confirmation de la déconnexion](../backoffice/src/shared/api.test.ts), [messages de connexion limitée et de saisie refusée](../backoffice/src/app/App.test.tsx), [nouvel essai après un renouvellement concurrent, refus d’un renouvellement pour un autre compte, déconnexion limitée au compte de l’onglet, requêtes de session des onglets exécutées une à la fois, délai de 15 secondes par requête](../backoffice/src/shared/api.test.ts) | Scénarios G5 non exécutés |
| SOC-02 | P0 | 3 | R03 (G3), R32 (G5) | `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` : six rôles créés par V5, rôles cumulés, refus 401 et 403 hors `ADMIN`, corps lu après le contrôle du rôle, clé en double, rôle ou compte inconnu, dernier administrateur actif, retrait bloqué par un retrait concurrent puis refusé, et prise en compte immédiate d’un changement de rôle ([ADR-031](decisions.md#adr-031--rôles-et-administration-des-comptes-161)). `SOC02_callersOnlySeeTheirAuthorizedSitesAndLines` : `GET /api/v1/sites` ne renvoie que les sites affectés au compte, avec leurs lignes triées par code ; un technicien ne voit pas un autre site, `ADMIN` sans site reçoit une liste vide puis seulement le site qui lui est affecté, un compte sans rôle reçoit 403 même avec un site affecté, refus 401 sans session ou pour un compte désactivé, et prise en compte immédiate d’une réaffectation. `SOC02_workOrdersOfAnotherSiteAreAnsweredAsUnknown` : un responsable d’un autre site reçoit pour l’OT la même réponse 404 `WORK_ORDER_NOT_FOUND` qu’un identifiant inconnu et `404 EQUIPMENT_NOT_FOUND` pour créer un OT sur une machine de ce site, sans insertion ; un technicien reçoit 403 sans donnée de l’OT ; le retrait d’un site s’applique immédiatement, et une création concurrente d’un retrait de site attend sa validation puis est refusée. `SOC02_syncServesOnlyWorkOrdersOfTheTechniciansSites` : après le retrait du site, le chargement initial, le journal et la liste des équipements ne montrent plus l’OT ni ses notes, une nouvelle commande et la reprise d’une commande acquittée reçoivent `404 WORK_ORDER_NOT_FOUND` sans note ni révision consommée, une commande concurrente d’un retrait de site est refusée, et la réaffectation rétablit l’accès. `SYN02_migrationPreservesLegacyReceiptForRetry` vérifie qu’une ligne G2 sans OT reste hors de tout périmètre ([ADR-033](decisions.md#adr-033--priorité-modèle-de-lot-et-périmètre-de-site-de-la-synchronisation-52-164)). `SOC02_requestsOfAnotherSiteAreAnsweredAsUnknown` : un responsable d’un autre site reçoit pour la DI, sa lecture comme sa décision, la même réponse 404 `REQUEST_NOT_FOUND` qu’un identifiant inconnu, ne la voit pas dans sa liste et reçoit `404 EQUIPMENT_NOT_FOUND` pour soumettre sur une machine de ce site ; le retrait d’un site masque aussitôt la DI à son auteur et au responsable, et une soumission ou une décision concurrente d’un retrait de site attend sa validation puis est refusée. `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` vérifie que `docs/openapi/requests.yml` décrit les routes des DI. `NFRSEC01_planningStaysWithinTheManagerRoleAndSites` : un responsable d’un autre site reçoit pour la planification la même réponse 404 qu’un identifiant inconnu ; le retrait du site du responsable ou du technicien s’applique immédiatement, et une planification concurrente d’un retrait attend sa validation puis est refusée ([ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)). | R03 et R32 non exécutés |
| SOC-03 | P0 | 3 | R37 (G3, G4, G5) | `SOC03_machineMustUseALineOfItsOwnSite` : la base refuse une machine rattachée à une ligne d’un autre site. `SOC03_administratorsCreateSitesLinesAndAssignAccounts` : création et liste des sites et de leurs lignes, codes en double, corps invalides, site ou compte inconnu, remplacement des sites d’un compte sans changement en cas de site inconnu, refus 401 et 403 hors `ADMIN` sans modification des données. `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` vérifie aussi que `docs/openapi/admin.yml` et `docs/openapi/structure.yml` décrivent toutes les routes d’administration et la lecture des sites. Les tests SOC-05 vérifient que ces créations et affectations gardent leur auteur et leur date. | R37 (création et affectation) passé le 24 décembre 2026 sur `babea9b` ([relevé](#relevé-de-r37-création-et-affectation-du-24-décembre-2026)) ; correction de stock (G4) et clôture (G5) non exécutées |
| SOC-04 | P0 | 2 | R39 (G6) | `SOC04_appliesInitialMigrationOnEmptyPostgreSqlAndRestarts`, `SOC01_SOC04_NFRSEC02_enforceSessionLifecycleAndLoginLimits` (requête de connexion invalide, type de contenu refusé, méthode refusée et erreur interne : réponses structurées avec code stable, sans identifiants ni trace dans le corps). | Démarrage et redémarrage vérifiés en local le 12 décembre 2026. R39 à exécuter à G6. |
| SOC-05 | P0 | 3 | R37 (G3, G4, G5) | `SOC05_administrationChangesKeepTheirAuthorAndServerDate` : la création d’un site et d’une ligne et l’affectation des rôles et des sites d’un compte écrivent chacune un seul événement, avec le compte de la session comme auteur, la date du serveur, la ressource et l’état obtenu, sans mot de passe, empreinte ni jeton ; la base refuse `UPDATE`, `DELETE` et `TRUNCATE` sur la trace. `SOC05_accountCreationAndPasswordResetKeepTheirAuthorWithoutSecrets` : la création d’un compte et la réinitialisation de son mot de passe écrivent chacune un événement avec l’administrateur de la session et la date du serveur ; les détails contiennent l’adresse normalisée ou rien, jamais le mot de passe temporaire, son empreinte ni le jeton ; une adresse déjà utilisée (409), un compte inconnu (404) et les refus 401 et 403 n’écrivent rien. `SOC05_refusedOrFailedChangesWriteNoEvent` : refus 401 et 403, corps invalide, code en double, site ou compte inconnu, affectation annulée sur un site inconnu et dernier administrateur actif n’écrivent aucun événement ; un changement dont l’événement ne peut être écrit est annulé. `SOC05_onlyAdministratorsReadTheTrailNewestFirstByPage` : lecture du plus récent au plus ancien, 50 événements par défaut, pages enchaînées par `before`, bornes de `limit`, paramètres invalides refusés en 400 pour `ADMIN`, refus 401 et 403 sans donnée ([ADR-035](decisions.md#adr-035--trace-daudit-métier-44)). Les tests INT-01 et INT-02 vérifient les événements de soumission et de décision d’une DI. La planification d’un OT est auditée par les tests INT-04. La correction de stock (G4) et la clôture (G5) seront auditées avec STK-06 et INT-07. | R37 (création et affectation) passé le 24 décembre 2026 sur `babea9b` ([relevé](#relevé-de-r37-création-et-affectation-du-24-décembre-2026)) ; correction de stock (G4) et clôture (G5) non exécutées |
| SOC-06 | P1 | 5 | R31 (G5) | À écrire | Non exécuté |
| SOC-07 | P0 | 3 | R31 (G5) | `SOC07_bootstrapCreatesOneTemporaryAdministratorOnlyOnAnEmptyDatabase` : premier administrateur créé au démarrage sur une base vide, avec un mot de passe temporaire ; valeurs invalides ou incomplètes refusées au démarrage sans afficher le mot de passe ; variables ignorées dès qu’un compte existe ; deux démarrages simultanés créent un seul compte. `SOC07_administratorsCreateAccountsAndResetPasswords` : création d’un compte par `ADMIN` (201, mot de passe temporaire renvoyé une fois, empreinte BCrypt seule en base, `Cache-Control: no-store`), adresse en double (409), corps invalides (400), refus 401 et 403 hors `ADMIN` sans création ; réinitialisation qui révoque toutes les sessions du compte et impose un changement, compte inconnu (404), refus 403 hors `ADMIN`. `SOC07_NFRSEC02_temporaryPasswordMustBeChangedBeforeAnyOtherRequest` : connexion et renouvellement avec `passwordChangeRequired`, routes d’administration, de structure, de synchronisation et d’équipements refusées (403 `PASSWORD_CHANGE_REQUIRED`), corps invalides, politique de mot de passe, mot de passe actuel incorrect puis limité (429), réinitialisation concurrente prioritaire, changement qui lève l’obligation, révoque les autres sessions et conserve celle de l’appelant, changement volontaire. Chaque test vérifie que les mots de passe temporaires et nouveaux n’apparaissent pas dans les journaux de l’application ([ADR-034](decisions.md#adr-034--comptes-mots-de-passe-temporaires-et-premier-administrateur-45)). Back-office web : [`SOC07_session with a temporary password carries the change requirement`, `SOC07_protected call refused for a temporary password is reported without renewal`, `SOC07_other refusals are not taken for a required password change`, `SOC07_password change keeps the session: no new sign-in before the equipment list`, `SOC07_password change refused with %s keeps the problem code`, `SOC07_password change after the access token expired is sent again with a renewed token`, `SOC07_password change in an expired session is refused as unauthorized after one renewal`, `SOC07_throttled password change is reported as such`](../backoffice/src/shared/api.test.ts) ; [`SOC07_valid new password with a matching confirmation is accepted`, `SOC07_new password %s is refused before any request`, `SOC07_new password equal to the current one is refused before any request`, `SOC07_confirmation that differs from the new password is refused before any request`, `SOC07_password change refusal %s is explained in French`](../backoffice/src/app/App.test.tsx). Mobile ([ADR-040](decisions.md#adr-040--changement-obligatoire-du-mot-de-passe-dans-lapplication-mobile-45)) : `SOC07_password_change_keeps_the_session_and_maps_refusals` (jeton de la session envoyé, mêmes jetons après `204`, refus `400` et `429` traduits, aucun mot de passe dans le stockage sécurisé) ; `SOC07_session_expiry_during_the_change_keeps_drafts` (`401` qui efface la session et conserve le brouillon SQLite et son `operationId`) ; `SOC07_password_change_refusal_keeps_the_exact_command` (refus `403` au téléchargement puis à l’envoi, commande en attente inchangée) ; `SOC07_temporary_password_holds_sync_until_changed`, `SOC07_local_validation_mirrors_the_password_policy`, `SOC07_server_refusals_are_shown_and_clear_the_fields`, `SOC07_sync_refusal_switches_to_the_change_and_keeps_drafts`, `SOC07_sign_out_from_the_change_keeps_unsent_reports` et `SOC07_session_expiry_during_the_change_asks_to_sign_in` (écran de changement, synchronisation suspendue puis reprise, champs vidés, déconnexion qui signale et conserve les rapports non synchronisés, retour à la reconnexion). | R31 non exécuté |
| EQ-01 | P0 | 3 | R34 (G3) | `EQ01_managersCreateReadAndUpdateMachineRecordsWithUniqueCodes` : un responsable maintenance crée une fiche (textes sans espaces autour, site repris de la ligne, version 0), avec ou sans modèle et numéro de série, la relit et la modifie avec sa version (version 1) ; un code déjà utilisé, quelle que soit sa casse, reçoit 409 à la création et à la modification ; une version périmée reçoit `409 VERSION_CONFLICT` avec `currentVersion` sans modification ; `EQUIPMENT_CREATED` et `EQUIPMENT_UPDATED` gardent l’auteur de la session et l’état obtenu, et la lecture d’administration de la trace ne les sert pas. `EQ01_incompleteOrInvalidRecordsAreRefusedWithoutChange` : chaque champ obligatoire absent, nul, vide ou d’un autre type, longueurs dépassées (comptées en caractères), caractère de contrôle, criticité ou état inconnu, clé inconnue ou en double, version invalide ou absente refusés en 400 sans insertion, modification ni événement. `EQ01_rolesAndSitesLimitWhoManagesAndReadsMachineRecords` : `ADMIN`, technicien, magasinier et direction lisent sans pouvoir créer ni modifier (403, corps lu après le rôle), l’opérateur seul reçoit la lecture minimale, un compte sans rôle reçoit 403 et sans session 401 ; une machine ou une ligne d’un autre site reçoit la même réponse 404 qu’un identifiant inconnu ; le retrait d’un site s’applique immédiatement, et une création ou une modification concurrente d’un retrait attend sa validation puis est refusée. `EQ01_migrationFillsTheRecordOfExistingMachines` : une machine créée avant V10 reçoit un code tiré de son identifiant, le nom pilote ou à défaut le code, et des valeurs par défaut ([ADR-036](decisions.md#adr-036--fiche-machine-47)). `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` vérifie que `docs/openapi/machines.yml` décrit les routes des fiches. | R34 non exécuté |
| EQ-02 | P0 | 3 | R34 (G3, filtres site et ligne) | Partiel : la lecture de la hiérarchie des sites et des lignes servant au filtre est couverte par `SOC02_callersOnlySeeTheirAuthorizedSitesAndLines`. `EQ02_machineListFiltersBySiteAndLineWithinTheCallersSites` : la liste des fiches est triée par code sans tenir compte de la casse et filtrée par site, par ligne ou par les deux ; une ligne d’un autre site que le site demandé, un site ou une ligne hors périmètre donnent une liste vide, un filtre invalide 400. Le filtre sur le web et le mobile reste à écrire. | Non exécuté |
| EQ-03 | P0 | 3 | R34 (G3) | À écrire | Non exécuté |
| EQ-04 | P1 | 4 | R30 (G4) | À écrire | Non exécuté |
| EQ-05 | P0 | 4 | R25 (G4) | À écrire | Non exécuté |
| INT-01 | P0 | 3 | R01 (G3) | Couverture partielle, sans la photo facultative, qui attend la chaîne des pièces jointes de SYN-06 ([ADR-037](decisions.md#adr-037--saisie-suivi-et-décision-dune-di-50-51)). `INT01_requestersSubmitCompleteRequestsAndIncompleteOnesAreRefused` : un opérateur, un technicien, un responsable et un magasinier qui cumule le rôle d’opérateur soumettent des DI, avec ou sans arrêt et aux quatre gravités ; la réponse porte le site de la machine, l’état `SUBMITTED`, l’auteur tiré de la session, la date du serveur et la version 0, et se relit à l’identique ; toute DI incomplète ou invalide (équipement, symptôme, gravité ou présence d’un arrêt absents ou invalides, symptôme vide, trop long ou multiligne, arrêt sans heure, heure sans arrêt, heure non UTC, clé en trop ou en double) est refusée en 400 sans insertion, un équipement inconnu en 404 ; chaque soumission écrit un événement `REQUEST_SUBMITTED` sans le symptôme, et aucun OT n’est créé. `INT01_databaseKeepsTheStopAndTheDecisionConsistent` : la base refuse un arrêt sans heure, une heure sans arrêt, une décision incomplète ou présente sur une DI soumise, un état inconnu et une machine d’un autre site. | R01 non exécuté |
| INT-02 | P0 | 3 | R01 (G3) | `INT02_managersAcceptOrRejectWithReasonAndOperatorsSeeTheDecision` : le responsable liste les DI soumises de son site, rejette et accepte avec un motif ; la décision garde le responsable tiré de la session, la date du serveur et le motif, et incrémente la version ; l’opérateur retrouve dans ses DI l’état, la décision, son auteur et son motif, et reçoit pour la DI d’un autre opérateur la même réponse 404 qu’un identifiant inconnu ; une décision sans motif, avec un motif vide ou trop long ou avec une clé en trop est refusée en 400 ; une DI décidée reçoit 409 `REQUEST_ALREADY_DECIDED` ; opérateur, technicien et `ADMIN` seul reçoivent 403 ; chaque décision écrit un événement `REQUEST_ACCEPTED` ou `REQUEST_REJECTED` avec son motif, aucun refus n’en écrit, et l’acceptation ne crée aucun OT. `INT02_concurrentDecisionsLetExactlyOneWin` : deux responsables qui décident en même temps la même DI obtiennent l’un 200 et l’autre 409, avec un seul événement de décision ([ADR-037](decisions.md#adr-037--saisie-suivi-et-décision-dune-di-50-51)). | R01 non exécuté |
| INT-03 | P0 | 3 | R02 (G3) | `INT03_managersCreateCorrectiveAndPreventiveWorkOrdersWithoutRequest` : un responsable maintenance crée un OT préventif sans DI et des OT correctifs aux quatre priorités d’ADR-033, puis les relit (site de la machine, échéance, état `NEW`, version 0, auteur tiré de la session) ; corps invalides (clé absente, en trop ou en double, type ou priorité inconnus, date non UTC ou à plus de six décimales, UUID non canonique) refusés en 400 sans insertion, équipement inconnu en 404, refus 401 sans session et 403 pour `ADMIN` seul ou `TECHNICIAN`, corps lu après le contrôle du rôle. `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` vérifie que `docs/openapi/work-orders.yml` décrit les routes des OT. | R02 non exécuté |
| INT-04 | P0 | 3 | R02 (G3) | `INT04_plannedWorkOrderReachesOnlyItsTechnicianAtTheNextSync` : la planification d’un OT `NEW` le passe à `PLANNED` avec technicien, date et version 1, relus par le responsable ; l’OT apparaît, avec le nom de la fiche machine, dans le chargement initial du technicien affecté et pas dans celui d’un autre technicien du site ; la note existante est acceptée ; la réaffectation déplace l’OT vers le nouveau technicien seul avec le nom actuel de la machine, et les nouvelles notes de l’ancien reçoivent 404 ; événements `WORK_ORDER_PLANNED` et `WORK_ORDER_REASSIGNED` avec le responsable de la session, la date du serveur, le technicien et la date prévue. `INT04_onlyActiveTechniciansOfTheSiteCanBeAssigned` : compte inconnu, opérateur, technicien d’un autre site, technicien désactivé ou responsable reçoivent la même réponse `404 TECHNICIAN_NOT_FOUND` ; corps et identifiants invalides refusés en 400 ; version périmée refusée en `409 VERSION_CONFLICT` avec l’état et la version actuels ; aucun changement ni événement dans ces cas. `INT04_concurrentPlanningsOnOneVersionLetExactlyOneWin` : deux planifications concurrentes sur la même version donnent une réussite et un 409, une seule version ajoutée, un seul événement et la projection du gagnant ([ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)). | R02 non exécuté |
| INT-05 | P0 | 3 | R03 (G3) | À écrire | Non exécuté |
| INT-06 | P0 | 3 | R04 (G2 (tranche), G5) | À écrire | Non exécuté |
| INT-07 | P0 | 5 | R27 (G5) | À écrire | Non exécuté |
| INT-08 | P1 | 5 | R28 (G5) | À écrire | Non exécuté |
| PRE-01 | P1 | 3 | R35 (G4) | À écrire | Non exécuté |
| PRE-02 | P1 | 4 | R20 (G4) | À écrire | Non exécuté |
| PRE-03 | P1 | 4 | R15 (G3 (calendrier), G4) | À écrire | Non exécuté |
| PRE-04 | P0 | 3 | R15 (G3 (calendrier), G4) | À écrire | Non exécuté |
| PRE-05 | P1 | 4 | R35 (G4) | À écrire | Non exécuté |
| STK-01 | P1 | 4 | R36 (G4) | À écrire | Non exécuté |
| STK-02 | P0 | 4 | R36 (G4) | À écrire | Non exécuté |
| STK-03 | P0 | 4 | R08 (G4) | À écrire | Non exécuté |
| STK-04 | P0 | 4 | R08 (G4) | À écrire | Non exécuté |
| STK-05 | P1 | 4 | R24 (G4) | À écrire | Non exécuté |
| STK-06 | P0 | 4 | R36 (G4) | À écrire | Non exécuté |
| MOB-01 | P0 | 3 | R02 (G3) | [Tournée enregistrée et relue hors ligne après redémarrage, remplacement sans toucher aux brouillons ni à la file, chargement invalide refusé sans rien appliquer, migration SQLite v4 vers v5](../mobile/test/sync_pilot_test.dart) (`MOB01_round_is_stored_and_readable_after_an_offline_restart`, `MOB01_bootstrap_replaces_the_server_copy_but_never_drafts`, `MOB01_malformed_round_rejects_the_whole_load`, `MOB01_upgrade_from_v4_keeps_drafts_queue_and_cached_orders`) · [Machine, priorité, échéance et état sur la carte](../mobile/test/work_orders_ui_test.dart) (`MOB01_card_shows_machine_priority_due_date_and_status`). Les checklists manquent encore : elles n’existent pas côté serveur (INT-06, PRE-01). | R02 non exécuté |
| MOB-02 | P0 | 3 | R26 (G3) | À écrire | Non exécuté |
| MOB-03 | P0 | 2 | [R04](sync-protocol.md#preuves-sur-android-réel-à-g2) (G2 (tranche), G5) | [Restitution exacte du texte, migration, reprise après retour à l’ancien APK, isolation, limite de saisie et rollback SQLite](../mobile/test/widget_test.dart) · [Confirmation, reprise, changement de compte et refus d’un rapport vide dans le formulaire](../mobile/test/report_screen_test.dart) · [Distinction entre confirmation locale et réception serveur](../mobile/test/report_ui_test.dart) · [Synchronisation lancée après la connexion et tournée non signalée à jour après un échec](../mobile/test/pilot_screen_test.dart) | Reprise locale R04 (tranche G2) réussie sur Android physique le 24 décembre 2026 et [mise à jour sans désinstallation](../mobile/README.md#mise-à-jour-de-lapk-de-démonstration-r04) réussie le 20 décembre 2026 (relevés du [24 décembre](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026) et du [20 décembre](sprints/sprint-02.md#recette-sur-android-physique-du-20-décembre-2026)). G5 non exécuté. |
| MOB-04 | P0 | 5 | R04 (G2 (tranche), G5), R09 (G5), R19 (G5) | À écrire | Non exécuté |
| MOB-05 | P0 | 4 | [R05](sync-protocol.md#preuves-sur-android-réel-à-g2) (G2 et G5), R06 (G4), R12 (G5) | [Reprise après perte de l’accusé, migration du pilote v2 et date de dernière synchronisation conservée hors ligne par compte](../mobile/test/sync_pilot_test.dart) · [Signaux d’attente, de blocage et de réception dans la file](../mobile/test/session_ui_test.dart) · [Date de la tournée en cache après un échec d’actualisation](../mobile/test/work_orders_ui_test.dart) | R05 (tranche G2) réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). G5 non exécuté. |
| MOB-06 | P0 | 5 | R07 (G5) | À écrire | Non exécuté |
| MOB-07 | P0 | 5 | R18 (G5) | [Date de synchronisation isolée par compte](../mobile/test/sync_pilot_test.dart) | R18 complet à exécuter en G5 |
| PIL-01 | P1 | 6 | R16 (G6) | À écrire | Non exécuté |
| PIL-02 | P1 | 6 | R17 (G6) | À écrire | Non exécuté |
| PIL-03 | P1 | 6 | R38 (G6) | À écrire | Non exécuté |
| PIL-04 | P1 | 6 | R29 (G6) | À écrire | Non exécuté |
| IA-01 | P1 | 6 | R21 (G6) | À écrire | Non exécuté |
| IA-02 | P1 | 6 | R21 (G6, anomalie, score ancien et échec du job) | À écrire | Non exécuté |
| PAN-01 | P0 | 3 | R33 (G3) | À écrire | Non exécuté |
| PAN-02 | P0 | 3 | R33 (G3) | À écrire | Non exécuté |
| PAN-03 | P1 | 5 | R16 (G6) | À écrire | Non exécuté |
| PAN-04 | P1 | 3 | R16 (G6), R33 (G3) | À écrire | Non exécuté |
| SYN-01 | P0 | 3 | R40 (G3) | À écrire | Non exécuté |
| SYN-02 | P0 | 4 | [R05](sync-protocol.md#preuves-sur-android-réel-à-g2) (G2 et G5), R06 (G4), R07 (G5) | `SYN02_additiveNotesPreserveVersionTimestampsAndOriginalReceipt` couvre deux notes issues d’une même version ancienne, le rejeu HTTP, les refus d’accès, la réutilisation d’UUID, les dates et le rejet des types JSON invalides. `SYN02_migrationPreservesLegacyReceiptForRetry` vérifie le rejeu d’un reçu historique après V4. [ADR-027](decisions.md#adr-027--notes-textuelles-additives-au-jalon-g2-155). | R05 (tranche G2) réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). G5 non exécuté. |
| SYN-03 | P0 | 5 | [R13, R14](sync-protocol.md#cas-de-pagination-à-vérifier-r13-r14) (G5) | `SYN02_additiveNotesPreserveVersionTimestampsAndOriginalReceipt` vérifie les paramètres invalides, le filtrage par compte et l’avancement à la révision haute quand des changements invisibles suivent une page finale pleine. | R13 et R14 à exécuter. |
| SYN-04 | P0 | 5 | R10 (G5) | À écrire | Non exécuté |
| SYN-05 | P1 | 5 | R23 (G5) | À écrire | Non exécuté |
| SYN-06 | P0 | 5 | R09 (G5) | À écrire | Non exécuté |
| NFR-SEC-01 | P0 | 5 | R32 (G5) | Couverture partielle : `SOC02_onlyAdministratorsManageCumulativeRolesAndOneAdministratorRemains` prouve le refus des opérations d’administration hors du rôle `ADMIN`. `SOC02_workOrdersOfAnotherSiteAreAnsweredAsUnknown` et `SOC02_syncServesOnlyWorkOrdersOfTheTechniciansSites` prouvent le refus des OT hors des sites affectés, par le back-office et par la synchronisation. `NFRSEC01_onlyRequesterRolesSubmitAndFollowRequests` et `SOC02_requestsOfAnotherSiteAreAnsweredAsUnknown` prouvent le refus des DI hors des rôles autorisés et hors des sites affectés. `NFRSEC01_planningStaysWithinTheManagerRoleAndSites` prouve le refus de la planification sans session (401), au technicien et à `ADMIN` seul (403) et hors des sites affectés (404) ; la trace d’administration ne contient pas les événements des OT. Un test par ressource métier reste à écrire avec chaque ressource. | Non exécuté |
| NFR-SEC-02 | P0 | 3 | R11 (G5) | `AccessTokensTest` et `SessionIntegrationTest` (signature, émetteur, destinataire, dates, clé de signature obligatoire et limitation des tentatives par adresse du client) · `SOC07_NFRSEC02_temporaryPasswordMustBeChangedBeforeAnyOtherRequest` (tentatives de changement de mot de passe limitées avec celles de la connexion, mots de passe absents des journaux) | Scénario G5 non exécuté |
| NFR-SEC-03 | P0 | 2 | R39 (G6) | Analyse des secrets et des dépendances backend, mobile et web en CI. Le test [`NFRSEC03_rejects_affected_dependency`](../.github/workflows/backend.yml) vérifie que le scanner signale les avis synthétiques Maven et Pub et renvoie le code 1. [Le job `web`](../.github/workflows/web.yml) exécute `npm audit --audit-level=info`. | R39 à exécuter à G6. |
| NFR-PERF-01 | P1 | 6 | R41 (G6) | [Historique de 1 000 rapports rendu progressivement au défilement](../mobile/test/pilot_screen_test.dart) | Mesures R41 sur appareil à effectuer en G6 |
| NFR-OPS-01 | P0 | 6 | R39 (G6) | [Le job `compose`](../.github/workflows/backend.yml) vérifie l'état de santé `UP` et la migration V1 depuis un volume neuf. Le test `NFROPS01_exposesOnlyHealthStatusOverHttp` limite l'exposition HTTP d'Actuator à l'état de santé (ADR-024). Données de démonstration à livrer. | Le 21 décembre 2026, l'API a répondu `UP` et Flyway a appliqué V1 à V4 sur un volume PostgreSQL 17.12 neuf. R39 à exécuter à G6. |
| NFR-OPS-02 | P0 | 6 | R22 (G6) | À écrire | Non exécuté |
| NFR-UX-01 | P1 | 6 | R41 (G6) | [Commandes accessibles selon la largeur, la taille du texte et le clavier, y compris avec 60 pixels logiques disponibles](../mobile/test/responsive_a11y_test.dart) · [Relance accessible au-dessus de l’historique](../mobile/test/session_ui_test.dart) · [Défilement au clavier, sortie du rapport pendant la synchronisation, erreur de lecture après connexion et échec d’ouverture de la base locale au redémarrage hors ligne](../mobile/test/pilot_screen_test.dart) | R41 complet à exécuter en G6 |
| NFR-DATA-01 | P0 | 6 | R39 (G6) | À écrire | Non exécuté |
| NFR-QUAL-01 | P0 | 2 | R39 (G6) | Format, avertissements et analyse statique du backend contrôlés par `clean verify`. `NFRQUAL01_crossModuleDependenciesUseOnlyExportedTypes` vérifie les frontières entre modules. [Le job `mobile`](../.github/workflows/mobile.yml) exige 80 % de couverture des lignes du stockage de la file d’attente. [Le job `web`](../.github/workflows/web.yml) vérifie l’installation verrouillée, les types, le lint, le test `NFRQUAL01 renders the French back-office shell` et la compilation de production. Le job `compose` vérifie le démarrage sous Docker ([#139](https://github.com/MohamedMBG/Siyana/issues/139)). | Premières portes vérifiées en local le 12 décembre 2026. R39 à exécuter à G6. |

## 4. Compléments, prérequis et reprises de recette

### R04, R31 et R41 — parcours mobile

Pour R04, après une synchronisation complète, relancer sans réseau et
vérifier que « Synchro » affiche encore sa date. Pour R41, vérifier que le
champ actif reste accessible en paysage avec le clavier ouvert, que la
relance est accessible au-dessus de l’historique, que la touche Page
suivante ne défile que dans l’onglet actif et que le retour d’un rapport
conserve le filtre et la position dans la tournée. Rétablir le réseau
pendant l’affichage d’une confirmation de rapport et vérifier que le bouton
de retour, le retour système et l’accès aux envois restent utilisables
pendant la synchronisation. Simuler un échec de lecture du cache local après
une connexion réussie. Vérifier que « Tournée » signale l’erreur et propose
une relance. Avec 1 000 rapports acquittés, vérifier que la relance est visible
à l’ouverture de « Synchro » et que le dernier rapport apparaît au défilement.

Pour R31, rouvrir une session sur un appareil avec un brouillon en attente
et faire échouer le premier téléchargement. Vérifier que « Compte » et la
confirmation de déconnexion indiquent que l’état des envois est inconnu.
Après une nouvelle connexion et un téléchargement réussi, vérifier que le
brouillon est toujours disponible.

### R05 — réponse perdue après validation serveur

Le scénario R05 doit passer sur appareil réel à G2, puis être rejoué sur appareil réel à G5, comme prévu au planning (section 14.3). Après validation serveur et perte de la réponse, la reprise à l’identique doit retrouver le résultat initial. Vérifier une seule note, une seule entrée du journal et une version d’OT inchangée (MOB-05, SYN-02). Les scénarios déjà passés sont rejoués aux portes suivantes selon la section 15 du planning.

En complément, suspendre le premier envoi avant son commit et attendre que la reprise identique atteigne le contrôle d’idempotence avant de libérer le premier envoi. Les deux réponses doivent contenir le même accusé. Vérifier un seul effet métier et un seul événement dans le journal. L’entrée porte le `observedAt` de l’enregistrement local et le `receivedAt` de l’enregistrement serveur initial. Un nouvel envoi avec le même identifiant mais un texte ou une date modifiés et valides doit recevoir `409 OPERATION_ID_REUSED` sans ajouter d’entrée.

### R06 et R07 — rejet d’une commande et poursuite de la file

En complément de R06, provoquer un `400` pour une note et vérifier après redémarrage que son brouillon est disponible, que la commande reste exclue des envois et que l’envoi indépendant d’un autre OT aboutit. Pour les futures commandes structurées, vérifier que les dépendantes d’une commande rejetée sont suspendues. Pour R07 à G5, vérifier qu’une modification structurée sur une version périmée reçoit `409` avec le code `VERSION_CONFLICT` et la version actuelle `currentVersion`, et que le mobile conserve la copie locale. Au jalon G2, vérifier que deux notes valides et autorisées, avec des identifiants distincts et la même version ancienne, sont ajoutées à l’OT sans changer sa version.

### R21 — détection, score ancien et échec du job (IA-02, G6)

Après le contrôle de reproductibilité, compléter la recette par trois vérifications :

- Exécuter la détection sur un jeu synthétique avec une anomalie injectée. Le tableau de bord signale l'équipement concerné et affiche le score et les limites de son interprétation.
- Présenter un résultat devenu ancien. Le tableau de bord indique explicitement que le score est ancien.
- Provoquer un échec du job d'analyse. Vérifier qu'un opérateur peut toujours soumettre une DI et qu'un technicien peut toujours ouvrir et renseigner un OT affecté.

### R34 — filtres par site et ligne (EQ-02, G3)

Après les vérifications de création et de scan, utiliser des équipements fictifs répartis sur deux sites, dont l'un comporte au moins deux lignes. Avec le même périmètre autorisé et le même jeu de données synchronisé, sélectionner le site puis une ligne sur le web et le mobile. Le filtre par site exclut les équipements de l'autre site. Le filtre par ligne ne conserve que les équipements de la ligne sélectionnée. Les deux interfaces affichent les mêmes codes d'équipement à chaque étape.

### R35 — échéances et retards

R35 vérifie la génération d'un OT puis l'arrêt de la génération après désactivation du plan. Pour couvrir également la vue PRE-05 à G4, compléter la recette en vérifiant l'affichage d'une échéance à venir et d'une échéance en retard. Le responsable est le seul acteur autorisé (matrice des droits, ADR-011).

### R37 — passage par étapes

R37 est vérifié par étapes, sans changer l'ordre de livraison (ADR-015) : création et affectation à G3, correction de stock auditée à G4 avec STK-06, clôture auditée à G5 avec INT-07. Le scénario complet est rejoué à G5. À G3, l’auteur et la date de chaque création et affectation se lisent par `GET /api/v1/admin/audit-events` (ADR-035).

#### Relevé de R37, création et affectation, du 24 décembre 2026

Exécution réelle par l’API, sur `main` à `babea9b`, avec le JAR construit depuis cette révision et une base PostgreSQL 17.12 neuve. Comptes, site et ligne fictifs. Aucun mot de passe ni jeton n’a été affiché ou consigné.

1. Démarrage avec `SIYANA_BOOTSTRAP_ADMIN_EMAIL` et `SIYANA_BOOTSTRAP_ADMIN_PASSWORD` : un administrateur est créé. Le journal applicatif ne contient pas le mot de passe.
2. Connexion de l’administrateur : `200` avec `passwordChangeRequired: true`. `GET /api/v1/admin/accounts` rend `403 PASSWORD_CHANGE_REQUIRED`. Le changement de mot de passe rend `204`.
3. Création du compte `technicien.r37@example.invalid` (`201`, mot de passe temporaire rendu une fois), du site `R37-CAS` et de la ligne `R37-L1` (`201`), puis affectation du rôle `TECHNICIAN` et du site (`200`).
4. `GET /api/v1/admin/audit-events` rend cinq événements, `ACCOUNT_CREATED`, `SITE_CREATED`, `LINE_CREATED`, `ROLES_ASSIGNED` et `SITES_ASSIGNED`. Chacun porte l’administrateur comme auteur et une date serveur, entre 23:02:22.113606Z et 23:02:22.203755Z UTC. Aucun ne contient de mot de passe.
5. Dans la même base, une machine du site `R37-RAB` rattachée à la ligne `R37-L1` du site `R37-CAS` est refusée par la clé étrangère `equipment_line_id_site_id_fkey`. La même ligne est acceptée pour une machine du site `R37-CAS`. La saisie des machines par l’API relève d’EQ-01.

La correction de stock (G4) et la clôture (G5) restent à vérifier, puis le scénario complet sera rejoué à G5.

### Exigences livrées avant la porte de leur premier scénario

Le planning (section 14.4) prévoit de livrer ces exigences avant la première porte où un scénario les vérifie. Leur livraison peut être constatée par les tests automatisés, et la clôture du ticket exige aussi une preuve de recette.

| Exigence | Sprint | Premier scénario |
|---|---|---|
| SOC-01 | 2 | R11, R31 (G5) |
| SOC-04, NFR-SEC-03, NFR-QUAL-01 | 2 | R39 (G6) |
| SOC-07 | 3 | R31 (G5) |
| NFR-SEC-02 | 3 | R11 (G5) |
| PRE-01 | 3 | R35 (G4) |
| PAN-03 | 5 | R16 (G6) |

La recette peut être avancée par une tranche du scénario au sprint de livraison. Sans cette preuve anticipée, le ticket reste ouvert jusqu'à l'exécution du scénario prévu.

## 5. Jeu de calcul de référence

Recalcul manuel des résultats attendus de la section 10 du planning :

| Résultat | Calcul | Valeur |
|---|---|---|
| Fonctionnement | 1 000 − 100 | 900 h |
| MTBF | 900 ÷ 10 | 90 h |
| MTTR | 20 ÷ 10 | 2 h |
| Disponibilité modélisée | 90 ÷ (90 + 2) | 97,83 % |
| Disponibilité observée | 900 ÷ 1 000 | 90 % |
| Main-d'œuvre | 30 × 80 | 2 400 MAD |
| Pièces | 2 × 120 + 3 × 40 | 360 MAD |
| Coût total | 2 400 + 360 | 2 760 MAD |

Cas à ajouter au jeu avant PIL-01 : arrêt chevauchant, épisode ouvert, période sans panne, correction de mouvement, montant à arrondir au centime (ADR-016).
