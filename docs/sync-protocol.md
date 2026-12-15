# Protocole de synchronisation v0 — jalon G2

Version de travail soumise à une relecture distincte du [dossier de conception](design-v1.md). Le protocole couvre l’écriture locale d’un rapport textuel sur un OT assigné, sa reprise et la lecture du journal. Les pièces jointes, la purge ciblée, l’arbitrage complet, la gestion des appareils, le signalement d’une date de téléphone incohérente (CDC §9.7, [#25](https://github.com/MohamedMBG/Siyana/issues/25)) et la resynchronisation après expiration du journal relèvent de la suite du CDC. [CDC v1.0, §9 et §11](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md#9-mode-hors-ligne) · [Contrat OpenAPI v0](openapi-v0.yml)

## Session et chargement initial (SOC-01)

À la première connexion en ligne, le mobile obtient un jeton d’accès JWT signé valable 10 minutes. À chaque requête, le serveur valide sa signature, ses dates de validité, son émetteur et son destinataire, puis vérifie que la session n’est ni révoquée ni expirée et que le compte est actif. Un compte désactivé ou une session révoquée reçoit donc `401` avec le code `SESSION_REJECTED` dès la requête suivante. Le compte authentifié détermine l’auteur et le périmètre autorisé pour chaque ressource. Le mobile conserve les jetons dans le stockage sécurisé du système et isole la base SQLite par compte.

`GET /api/v1/sync/bootstrap` fournit, dans un même snapshot PostgreSQL, le compte, les OT assignés, les changements de rapport visibles et la révision haute du journal dans `nextCursor`. Le mobile enregistre les données et le curseur du chargement réussi dans une même transaction SQLite. Si l’une des deux collections dépasse 500 éléments, le serveur répond `409` avec le code `SNAPSHOT_TOO_LARGE`, sans résultat partiel, et le mobile affiche l’échec du chargement. La pagination cohérente du snapshot relève de SYN-01 ([#61](https://github.com/MohamedMBG/Siyana/issues/61), R40, G3).

## Enregistrement et envoi d’un rapport (MOB-03, MOB-05, SYN-02)

1. À la confirmation locale, le mobile crée `operationId` une seule fois et écrit le brouillon et la commande dans `pending_operations` au sein d’une même transaction SQLite. Il confirme l’enregistrement après le commit. La commande contient `deviceId`, `operationId`, `workOrderId`, `baseVersion`, `observedAt` et `narrative`.
2. `observedAt` contient la date métier relevée lors de l’enregistrement sur le téléphone, en UTC avec le suffixe `Z` et au plus six décimales de seconde. Le serveur la conserve séparément de la date de réception et renvoie les deux dans chaque changement du journal (`observedAt`, `receivedAt`). L’ordre du journal dépend des révisions serveur. Une commande dépendante peut recevoir la version acquittée de sa précédente commande avant son premier envoi. À partir de cet envoi, l’identifiant d’appareil, l’identifiant d’opération, la version et le contenu, y compris `observedAt`, restent identiques à chaque reprise.
3. Le mobile exécute une seule synchronisation à la fois pour un compte et un appareil. Il vérifie la session, lit les changements, soumet les commandes à `POST /api/v1/sync/operations` dans l’ordre de leurs dépendances, puis lit les changements apparus pendant l’envoi. Les lectures alimentent la copie serveur locale et préservent les brouillons. Le bouton « Synchroniser », l’ouverture ou la reprise de l’application et le retour réseau pendant son utilisation déclenchent le cycle.
4. Après le contrôle des droits sur l’OT, le serveur sérialise le traitement par couple (compte, `operationId`), depuis la recherche du reçu jusqu’à la fin de la transaction. Une reprise concurrente attend la fin de la transaction en cours et cherche le reçu dans un snapshot pris après cette attente, avant tout contrôle de `baseVersion`. Le contenu est identique si `workOrderId`, `baseVersion` et `narrative` sont égaux et si `observedAt` désigne le même instant. Si le contenu et l’appareil sont identiques, elle reçoit l’accusé initial. Si le contenu ou l’appareil diffère, elle reçoit `409` avec le code `OPERATION_ID_REUSED`. Après un rollback, l’absence de reçu permet le traitement normal. Pour une nouvelle opération dont la version de base est périmée, le serveur renvoie `409` avec le code `VERSION_CONFLICT` et la version actuelle de l’OT dans `currentVersion`.
5. Pour une nouvelle opération valide, l’effet métier, l’événement du journal et le reçu idempotent sont enregistrés dans une seule transaction PostgreSQL. Après réception de l’accusé, le mobile marque la commande comme acquittée dans une transaction SQLite. Une réponse perdue ou une interruption avant le commit local laisse la même commande disponible pour une reprise.

Le mobile traite les erreurs selon le champ obligatoire `code` du problème JSON. Le contrat OpenAPI fixe les codes de chaque statut. Un incident réseau ou serveur laisse la commande en attente pour une reprise à délai croissant. Après un `401` (`SESSION_REJECTED`), le mobile renouvelle la session si possible. S’il ne peut pas la rétablir, il suspend les envois, conserve brouillons et commandes en attente et demande une connexion en ligne.

Sur `400` (`INVALID_OPERATION`), le mobile conserve le brouillon et enregistre la commande en état « À résoudre ». Cet état exclut la commande des reprises, y compris si l’utilisateur appuie sur « Synchroniser ». Ses dépendantes sont suspendues et ne sont pas envoyées tant que la commande n’est pas résolue. Un refus d’accès, signalé par `404` avec le code `WORK_ORDER_NOT_FOUND` pour un OT inexistant ou qui n’est plus assigné au compte, ou un `409` conserve aussi le brouillon et suspend la commande et ses dépendantes. Les commandes indépendantes des autres OT peuvent continuer si elles restent autorisées. Le mobile signale séparément un identifiant réutilisé et une version périmée. Pour `VERSION_CONFLICT`, il présente la version reçue dans `currentVersion` en conservant la copie locale.

## Lecture paginée du journal (SYN-03)

Chaque transaction qui publie un changement verrouille la ligne `sync_clock`, alloue la révision sous ce verrou et le garde jusqu’au commit. Les révisions suivent ainsi l’ordre des commits des transactions qui publient.

Pour chaque appel à `GET /api/v1/sync/changes`, le serveur relève la révision haute du journal et lit les changements dans le même snapshot PostgreSQL. Il sélectionne les changements autorisés dans l’intervalle `]cursor, révision haute]` et les ordonne par révision croissante. `limit` borne le nombre de changements transmis après filtrage. La réponse indique `protocolVersion: 0`. Un curseur supérieur à la révision haute, par exemple après une restauration de la base, reçoit `400` avec le code `INVALID_CURSOR_OR_LIMIT` : le mobile conserve son curseur et n’applique aucune page.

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

- **R04.** En mode avion, confirmer un rapport puis forcer l’arrêt de l’application. Au redémarrage sous le même compte, vérifier que le brouillon et la commande, y compris `observedAt`, sont retrouvés.
- **R05.** Perdre l’accusé après validation serveur, puis renvoyer la même commande. Vérifier le même accusé, un seul effet métier, une seule révision et la conservation de la date métier initiale : le changement lu dans le journal porte le `observedAt` de la première soumission.

## Limites connues

- **Réponse de renouvellement perdue.** Seul le dernier jeton de renouvellement émis reste accepté. Si la réponse d’une rotation est perdue, la reprise avec l’ancien jeton reçoit `401` et le technicien doit se reconnecter en ligne. Les brouillons et les commandes en attente sont conservés. Réexaminer si des reconnexions forcées répétées sont relevées pendant le pilote.
