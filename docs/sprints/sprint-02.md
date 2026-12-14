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

- **R04 sur Android réel.** Retrouver le rapport local après fermeture forcée de l’application.
- **R05 sur Android réel.** Envoyer deux fois la même commande et constater un seul effet côté serveur.
- **Intégration.** Joindre les exécutions réussies de la CI du backend, du web, du mobile et des conventions.
- **Conception.** Faire relire le dossier de conception v1 et le protocole v0. Consigner les décisions de versions, de chiffrement local et de gestion de `sync_clock`.

Le suivi démarre en planification. Les heures consommées, la réserve et les résultats de recette seront consignés au fil du sprint.

## Point de vérification du 14 décembre 2026

- Sur les SHA examinés le 14 décembre à 08:15 UTC, les PR de socle [#144](https://github.com/MohamedMBG/Siyana/pull/144),
  [#145](https://github.com/MohamedMBG/Siyana/pull/145),
  [#146](https://github.com/MohamedMBG/Siyana/pull/146),
  [#147](https://github.com/MohamedMBG/Siyana/pull/147) et
  [#150](https://github.com/MohamedMBG/Siyana/pull/150) ont passé leurs
  vérifications GitHub ; la branche principale impose une approbation
  indépendante avant fusion.
- La recette locale du [candidat intégré #153](https://github.com/MohamedMBG/Siyana/pull/153)
  a démarré sur une base Compose neuve avec données fictives. La connexion,
  le snapshot et deux envois identiques ont donné deux acquittements
  identiques, un seul rapport et une seule progression de version.
- Les tests Flutter vérifient la restauration SQLite et le renvoi de la
  commande inchangée après perte de l’acquittement. Ce n’est pas une preuve
  sur un téléphone physique.
- Les six contrôles du candidat intégré à `e7e11af` sont passés. Vérifier de
  nouveau la CI du SHA retenu après intégration.
- Le jalon reste ouvert. Restent à joindre les
  preuves R04/R05 sur Android physique et la relecture d’équipe du dossier
  v1 et du protocole v0. Voir le [guide de recette](g2-recette.md).
