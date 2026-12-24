# Dossier de conception v1 — pilote Siyana, jalon G2

Version 1, relue puis acceptée le 24 décembre 2026 par Mohamed BAGHDAD (développeur A), selon le travail en solo d’[ADR-032](decisions.md#adr-032--développement-en-solo-et-revue-des-pull-requests). [Relevé de la relecture](sprints/sprint-02.md#relecture-de-la-conception-du-24-décembre-2026) · [CDC v1.0](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md) · [journal du sprint](sprints/sprint-02.md) · [API v0](openapi-v0.yml) · [protocole de synchronisation v0](sync-protocol.md) · [jalon G2](https://github.com/MohamedMBG/Siyana/issues/8)

La décision de l’équipe sur les notes G2 est publiée dans [ADR-027](decisions.md#adr-027--notes-textuelles-additives-au-jalon-g2-155). [Question #155](https://github.com/MohamedMBG/Siyana/issues/155)

## Architecture et frontières

| Module | Responsabilité G2 |
| --- | --- |
| Flutter Android | Se connecter, télécharger les ordres assignés, enregistrer le rapport et sa commande ensemble dans SQLite, puis envoyer ou reprendre. Les données de travail et les brouillons sont isolés par compte ; les jetons sont séparés dans le stockage sécurisé du système. |
| React / TypeScript | Établir la session et consulter une première liste d’équipements autorisés. Le jeton d’accès reste en mémoire, le renouvellement utilise un cookie sécurisé. Web et API partagent une origine HTTPS pour le pilote. |
| Spring Boot | Valider les entrées, la session et les autorisations par ressource ; appliquer la commande et exposer le journal. Le compte auteur provient du jeton, jamais d’un champ libre du corps. |
| PostgreSQL / Flyway | Appliquer les migrations sur une base vide et conserver sessions, données métier, reçus idempotents et journal. PostgreSQL n’est pas publié par la configuration Compose locale. |

## Flux de référence

1. **En ligne :** ouvrir une session puis lire le compte, les ordres assignés, les changements de rapport visibles et le curseur dans un snapshot PostgreSQL cohérent. Si l’une des collections dépasse 500 éléments, le serveur renvoie `SNAPSHOT_TOO_LARGE` plutôt qu’un résultat tronqué ; la pagination du snapshot relève de SYN-01 (G3). Utiliser le curseur reçu pour le rattrapage. Cela ne remplace pas la resynchronisation complète de G5.
2. **Hors ligne :** à la confirmation locale, enregistrer dans une transaction SQLite le rapport du compte actif et la commande en attente. Une fermeture forcée après validation ne doit effacer ni l’un ni l’autre. Un échec de transaction ne doit laisser aucun des deux.
3. **Retour réseau.** Envoyer la commande avec le même identifiant et le même contenu après un résultat incertain. Le serveur contrôle les droits, renvoie l’accusé existant pour une répétition identique et refuse un identifiant réutilisé avec un autre contenu ou un autre identifiant d’appareil. L’idempotence est isolée par compte et identifiant d’opération. Une note textuelle valide et autorisée est ajoutée même sur une version de base ancienne, sans modifier la version de l’OT. Les futures modifications structurées d’INT-06 conservent le contrôle de version. Le changement métier, le reçu et l’événement deviennent visibles ensemble. [Décision d’équipe #155](https://github.com/MohamedMBG/Siyana/issues/155)
4. **Rattrapage.** Lire les pages dans l’ordre serveur et conserver le curseur après application de la page. Le journal n’expose que les ordres autorisés.

Le verrou de ligne `sync_clock` doit rester détenu jusqu’au commit pour donner au journal un ordre compatible avec les transactions validées. Le stockage Android privé ne signifie pas que SQLite est chiffré au niveau applicatif. Le choix et ses limites doivent être consignés dans les ADR du sprint.

## Limites et validation

- Inclus : session, première liste d’équipements, rapport textuel, reprise locale et première tranche du journal. Exclus de ce contrat : pièces jointes, purge à distance, résolution complète des conflits, signalement d’une date de téléphone incohérente et resynchronisation après rétention.
- La reprise locale de la tranche G2 (R04) a réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). [Suivi de la preuve R04](https://github.com/MohamedMBG/Siyana/issues/138)
- R05 a réussi sur Android physique le 24 décembre 2026 ([relevé](sprints/sprint-02.md#recette-sur-android-physique-du-24-décembre-2026)). Simuler un accusé perdu puis rejouer la commande à l’identique. Vérifier le même accusé, une note, une entrée de journal, les dates initiales et une version d’OT inchangée. [Recette sur Android](sync-protocol.md#preuves-sur-android-réel-à-g2)
- Les exécutions CI retenues pour G2 et la relecture de ce dossier figurent dans le [journal du sprint 2](sprints/sprint-02.md). Ce document ne constitue pas une preuve d’exécution.
