# Protocole de synchronisation v0 — jalon G2

Version 0, relue avec le [dossier de conception](design-v1.md) puis acceptée le 24 décembre 2026 par Mohamed BAGHDAD (développeur A), selon [ADR-032](decisions.md#adr-032--développement-en-solo-et-revue-des-pull-requests). [Relevé de la relecture](sprints/sprint-02.md#relecture-de-la-conception-du-24-décembre-2026). Le protocole couvre l’écriture locale d’un rapport textuel sur un OT assigné, sa reprise et la lecture du journal. Les pièces jointes, la purge ciblée, l’arbitrage complet, la gestion des appareils, le signalement d’une date de téléphone incohérente (CDC §9.7, [#25](https://github.com/MohamedMBG/Siyana/issues/25)) et la resynchronisation après expiration du journal relèvent de la suite du CDC. [CDC v1.0, §9 et §11](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md#9-mode-hors-ligne) · [Contrat OpenAPI v0](openapi-v0.yml)

## Session et chargement initial (SOC-01)

À la première connexion en ligne, le mobile obtient un jeton d’accès JWT signé valable 10 minutes. À chaque requête, le serveur valide sa signature, ses dates de validité, son émetteur et son destinataire, puis vérifie que la session n’est ni révoquée ni expirée et que le compte est actif. Un compte désactivé ou une session révoquée reçoit donc `401` avec le code `SESSION_REJECTED` dès la requête suivante. Un compte dont le mot de passe est temporaire reçoit `403` avec le code `PASSWORD_CHANGE_REQUIRED` tant qu’il ne l’a pas changé (SOC-07, ADR-034). Le compte authentifié détermine l’auteur et le périmètre autorisé pour chaque ressource. Le mobile conserve les jetons dans le stockage sécurisé du système et isole la base SQLite par compte.

Après une réponse de renouvellement perdue, le client peut rejouer le jeton présenté pendant les deux minutes suivant sa première utilisation. Le rejeu ne prolonge pas cette fenêtre. Une fois qu’un des jetons successeurs sert à renouveler la session, le jeton précédent est refusé. [ADR-025](decisions.md#adr-025--rotation-des-jetons-de-renouvellement-et-fenêtre-de-rejeu-145) · [API de session](openapi/auth.yml)

`GET /api/v1/sync/bootstrap` fournit, dans un même snapshot PostgreSQL, le compte, les OT assignés, les changements de rapport visibles et la révision haute du journal dans `nextCursor`. Le mobile enregistre les données et le curseur du chargement réussi dans une même transaction SQLite. Si l’une des deux collections dépasse 500 éléments, le serveur répond `409` avec le code `SNAPSHOT_TOO_LARGE`, sans résultat partiel, et le mobile affiche l’échec du chargement. La pagination cohérente du snapshot relève de SYN-01 ([#61](https://github.com/MohamedMBG/Siyana/issues/61), R40, G3).

Les lectures et les commandes de synchronisation se limitent aux OT des sites affectés au compte (SOC-02), selon la même règle que le back-office. Les affectations sont relues à chaque requête. Un OT d’un site retiré disparaît du chargement initial, du journal et de la liste des équipements, avec ses notes, et une commande qui le vise, même la reprise d’une commande acquittée, reçoit `404 WORK_ORDER_NOT_FOUND` sans créer de note ni consommer de révision. Le serveur répond donc comme pour un OT absent. Après une réaffectation, un nouveau chargement initial restitue l’OT et ses notes. [ADR-033](decisions.md#adr-033--priorité-modèle-de-lot-et-périmètre-de-site-de-la-synchronisation-52-164)

Le responsable planifie un OT en fixant un technicien et une date (INT-04). La planification et la ligne de projection du technicien sont enregistrées dans la même transaction : l’OT figure dans le chargement initial suivant de ce technicien, que chaque cycle de synchronisation commence par lire. Une réaffectation, permise tant que l’OT est planifié, déplace la projection : l’ancien technicien ne reçoit plus l’OT ni ses notes au chargement suivant, et ses nouvelles notes sur cet OT reçoivent `404 WORK_ORDER_NOT_FOUND`. Le mobile les conserve en brouillon pour examen (CDC §9.7). La version de la projection reste celle des accusés de note. L’événement de purge ciblé d’une réaffectation relève de SYN-04. [ADR-038](decisions.md#adr-038--planification-affectation-et-transitions-dun-ot-53-54)

## Enregistrement et envoi d’un rapport (MOB-03, MOB-05, SYN-02)

1. À la confirmation locale, le mobile crée `operationId` une seule fois et écrit le brouillon et la commande dans `pending_operations` au sein d’une même transaction SQLite. Il confirme l’enregistrement après le commit. La commande contient `deviceId`, `operationId`, `workOrderId`, `baseVersion`, `observedAt` et `narrative`.
2. `observedAt` contient la date métier relevée lors de l’enregistrement sur le téléphone, en UTC avec le suffixe `Z` et au plus six décimales de seconde. Le serveur fixe `receivedAt` lors de l’enregistrement initial et renvoie les deux dates dans chaque changement du journal. L’ordre du journal dépend des révisions serveur. Dès le premier envoi, l’identifiant d’appareil, l’identifiant d’opération, la version et le contenu, y compris `observedAt`, restent identiques à chaque reprise.
3. Le mobile exécute une seule synchronisation à la fois pour un compte et un appareil. Chaque cycle commence par un nouveau chargement initial, qui remplace dans une même transaction SQLite la copie serveur locale des OT et des changements ainsi que le curseur, sans toucher aux brouillons ni à la file. Un chargement refusé, par exemple `409 SNAPSHOT_TOO_LARGE`, interrompt le cycle avant tout envoi. Le mobile vérifie ensuite la session, lit les changements, soumet les notes à `POST /api/v1/sync/operations` dans l’ordre de la file, puis lit les changements apparus pendant l’envoi. Les lectures alimentent la copie serveur locale et préservent les brouillons. Le bouton « Synchroniser », l’ouverture ou la reprise de l’application et le retour réseau pendant son utilisation déclenchent le cycle.
4. Sous le verrou du journal, le serveur contrôle les droits sur l’OT puis recherche le reçu par compte et `operationId`. Une reprise concurrente consulte le reçu après la fin de la première transaction. Le contenu est identique si `workOrderId`, `baseVersion` et `narrative` sont égaux et si `observedAt` désigne le même instant ou est absent dans les deux commandes historiques. Une reprise avec le même contenu et le même appareil reçoit l’accusé initial sans créer de note ni d’entrée de journal. Si le contenu ou l’appareil diffère, le serveur répond `409 OPERATION_ID_REUSED`. Après un rollback, l’absence de reçu permet le traitement normal.
5. Une nouvelle note valide et autorisée est ajoutée même si `baseVersion` est ancienne. La note, son entrée de journal et son reçu partagent une ligne PostgreSQL, enregistrée dans la même transaction que la révision du journal. La version de l’OT reste inchangée. Après réception de l’accusé, le mobile marque la commande comme acquittée dans une transaction SQLite. Une réponse perdue ou une interruption avant le commit local laisse la même commande disponible pour une reprise. Le contrôle de version reste requis pour les futures modifications structurées (CDC §9.7, INT-06). [Option 3 de #155](https://github.com/MohamedMBG/Siyana/issues/155)

Les brouillons anciens sans date restent disponibles à la modification. Une commande déjà figée sans date est rejouée à l’identique. Le serveur renvoie le reçu historique si la commande avait déjà abouti. Une première soumission avec une date absente ou nulle reçoit `400 INVALID_OPERATION`. Les deux dates des entrées historiques restent à `null`.

Le contrat OpenAPI fixe le champ `code` du problème JSON pour chaque statut. Le pilote utilise le statut HTTP pour décider si la note reste en attente ou passe à vérifier. Un incident réseau ou serveur laisse la commande disponible pour une reprise. Le CDC prévoit un délai croissant pour les reprises automatiques. Après un `401` (`SESSION_REJECTED`), le mobile renouvelle la session si possible. S’il ne peut pas la rétablir, il suspend les envois, conserve brouillons et commandes en attente et demande une connexion en ligne.

Sur `400` (`INVALID_REQUEST` ou `INVALID_OPERATION`), `404 WORK_ORDER_NOT_FOUND` ou `409 OPERATION_ID_REUSED`, le mobile conserve le brouillon et exclut la commande des reprises, même si l’utilisateur appuie sur « Synchroniser ». Un `404` indique que l’OT est absent ou hors périmètre. Chaque note reçoit son propre résultat : les autres notes du même OT sont envoyées et reçoivent le même refus tant que l’accès n’est pas rétabli, et les notes des autres OT autorisés continuent. Lorsque des commandes dépendantes seront introduites, elles resteront suspendues jusqu’à la résolution du rejet.

## Lecture paginée du journal (SYN-03)

Chaque transaction qui publie un changement verrouille la ligne `sync_clock`, alloue la révision sous ce verrou et le garde jusqu’au commit. Les révisions suivent ainsi l’ordre des commits des transactions qui publient.

Pour chaque appel à `GET /api/v1/sync/changes`, le serveur relève la révision haute du journal et lit les changements dans le même snapshot PostgreSQL. Il sélectionne les changements autorisés dans l’intervalle `]cursor, révision haute]` et les ordonne par révision croissante. `limit` borne le nombre de changements transmis après filtrage. La réponse indique `protocolVersion: 0`. Un paramètre illisible reçoit `400 INVALID_REQUEST`. Un curseur hors de l’intervalle de zéro à la révision haute ou une limite hors bornes reçoit `400 INVALID_CURSOR_OR_LIMIT`. Dans ces cas, le mobile conserve son curseur et n’applique aucune page.

Aucune purge du journal n’est active en G2 : tout curseur valide reste donc complet. La réponse à un curseur antérieur à l’horizon de rétention de 90 jours (ADR-005) sera définie avec la purge et la resynchronisation contrôlée (SYN-05, R23, [#26](https://github.com/MohamedMBG/Siyana/issues/26), G5).

- S’il reste au moins un changement autorisé dans le snapshot après la page, `hasMore` vaut `true` et `nextCursor` est la révision du dernier changement transmis.
- Si la page termine le rattrapage, `hasMore` vaut `false` et `nextCursor` est la révision haute relevée, y compris lorsque la page est vide ou contient exactement `limit` changements.

Le mobile applique les changements et enregistre `nextCursor` dans la même transaction SQLite. Seuls le chargement initial et l’application d’une page modifient le curseur de lecture. Après une interruption, le mobile repart du dernier curseur validé. Il continue tant que `hasMore` vaut `true`. Un changement validé après le snapshot reste accessible à partir du curseur retourné.

### Cas de pagination à vérifier (R13, R14)

Avec `limit=2` et une révision haute à 20, les seules révisions autorisées sont 12, 16 et 19. Un rattrapage depuis 10 suit les deux premières lignes du tableau. Un appel distinct depuis 19 vérifie la page vide.

| `cursor` envoyé | Révisions transmises | `hasMore` | `nextCursor` |
| --- | --- | --- | --- |
| 10 | 12, 16 | `true` | 16 |
| 16 | 19 | `false` | 20 |
| 19 | Aucune | `false` | 20 |

Pour R13, vérifier aussi qu’avec les seules révisions autorisées 12 et 16, la première page pleine renvoie `hasMore=false` et `nextCursor=20`. Interrompre l’application avant le commit local de la première page, puis après ce commit, et vérifier la reprise depuis 10, puis 16. Vérifier enfin qu’un appel depuis 21 reçoit `400` avec le code `INVALID_CURSOR_OR_LIMIT`.

Pour R14, partir d’un journal rattrapé au curseur `C`, avec deux écritures sur des OT distincts et visibles par le même lecteur.

1. Suspendre la première transaction après allocation de sa révision et insertion du changement, avant son commit.
2. Lancer la seconde sur une autre connexion. Confirmer qu’elle a atteint la publication et attend le verrou `sync_clock` alors que la première reste suspendue.
3. Lire le journal depuis `C` pendant cette attente. Vérifier que la page est vide, que `hasMore` vaut `false` et que `nextCursor` vaut `C`, puis appliquer cette page.
4. Libérer la première transaction et attendre les deux commits. Reprendre depuis le curseur appliqué, avec `limit=1`, et vérifier que les deux changements sont livrés une seule fois, par révision croissante.

## Preuves sur Android réel à G2

- La reprise locale prévue par R04 a réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). En mode avion, confirmer une note, forcer l’arrêt et vérifier après la relance sous le même compte que le brouillon et la commande sont retrouvés. [Suivi de la preuve R04](https://github.com/MohamedMBG/Siyana/issues/138)
- R05 a réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). Perdre l’accusé après validation serveur, puis renvoyer la même commande. Vérifier le même accusé, une seule note, une seule entrée du journal et une version d’OT inchangée. Vérifier que `observedAt` correspond à l’enregistrement local et que `receivedAt` correspond au premier enregistrement serveur. Comparer les deux valeurs avant et après le rejeu.

- Perdre la réponse au renouvellement avec le jeton A. Rejouer A dans la fenêtre de deux minutes et vérifier la réception de B. Renouveler avec B, puis vérifier qu’A reçoit `401 SESSION_REJECTED`. Dans un essai distinct, dépasser la fenêtre sans utiliser de successeur et vérifier le même refus. Les brouillons et les commandes en attente restent intacts.
