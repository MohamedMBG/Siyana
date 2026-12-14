# Siyana · Protocole de synchronisation v0

Cette première tranche G2 n’envoie que le texte du rapport d’un ordre déjà
affecté au compte. Les pièces jointes, purges après réaffectation et la
procédure de resynchronisation des vieux clients restent au périmètre G5.

## API

- Le chargement initial renvoie les ordres et rapports autorisés avec un curseur cohérent. Un dépassement de 500 éléments par collection renvoie 409 sans troncature.

Toutes les routes utilisent `Authorization: Bearer <accessToken>`. Le compte
provient de la session active, jamais d’un identifiant transmis dans le JSON.

- `POST /api/v1/sync/operations` : `deviceId`, `operationId`, `workOrderId`
  (UUID), `baseVersion` (entier), `narrative` (texte, 1–4 000 caractères).
  Réponse : `operationId`, `revision` et nouvelle `version`. Le client garde
  exactement le même identifiant et la même commande pendant les reprises,
  même après fermeture forcée.
- `GET /api/v1/sync/changes?cursor=0&limit=50` : `protocolVersion`,
  `changes`, `nextCursor`, `hasMore`. Une page et son curseur doivent être
  appliqués ensemble dans SQLite.
- `GET /api/v1/equipment` : liste des `{id, name}` du périmètre d’affectation.

Un doublon identique est acquitté sans nouvelle écriture, même si la version
de l’ordre a depuis avancé. Un identifiant réutilisé avec un autre contenu
ou une version obsolète renvoie 409. Un ordre absent ou hors périmètre
renvoie 404. Une session absente ou révoquée arrête les envois sans effacer
les brouillons. Les erreurs HTTP utilisent le format Problem Details.

## Décision sur l’horloge

Les publications prennent un verrou PostgreSQL sur la ligne unique
`sync_clock` avant toute écriture. La révision, le rapport et la nouvelle
version de l’ordre sont validés dans la même transaction. Le lecteur prend
une vue répétable du watermark et des événements autorisés. Si une page
est incomplète, le curseur est sa dernière révision visible ; sinon, le
curseur est le watermark.

## Recette G2

R05 : sur Android physique, envoyer deux fois la commande strictement
identique. Observer deux acquittements identiques et un seul rapport avec
une seule progression de version. Un test serveur automatisé ne remplace
pas cette preuve sur appareil.
