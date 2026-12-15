# Dossier de conception v1 — pilote Siyana, jalon G2

Statut : prêt pour relecture, non approuvé. Références : [CDC v1.0](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md), [journal du sprint](sprints/sprint-02.md), [API v0](openapi-v0.yml), [protocole de synchronisation v0](sync-protocol.md) et [jalon G2](https://github.com/MohamedMBG/Siyana/issues/8).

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
3. **Retour réseau :** envoyer la commande avec le même identifiant et le même contenu après un résultat incertain. Le serveur contrôle les droits, renvoie l’accusé existant pour une répétition identique et refuse un identifiant réutilisé avec un autre contenu ou un autre identifiant d’appareil. L’idempotence est isolée par compte et identifiant d’opération ; l’enregistrement et la révocation d’appareil sont hors G2. Le changement métier, le reçu et l’événement deviennent visibles ensemble.
4. **Rattrapage :** lire les pages dans l’ordre serveur et conserver le curseur après application de la page. Le journal n’expose pas les ordres hors périmètre. Une version de base périmée exige une résolution, pas un écrasement automatique.

Le verrou de ligne `sync_clock` doit rester détenu jusqu’au commit pour donner au journal un ordre compatible avec les transactions validées. Le stockage Android privé ne signifie pas que SQLite est chiffré au niveau applicatif. Le choix et ses limites doivent être consignés dans les ADR du sprint.

## Limites et validation

- Inclus : session, première liste d’équipements, rapport textuel, reprise locale et première tranche du journal. Exclus de ce contrat : pièces jointes, purge à distance, résolution complète des conflits, signalement d’une date de téléphone incohérente et resynchronisation après rétention.
- **R04 :** sur Android réel, confirmer un rapport en mode hors ligne, forcer l’arrêt, relancer sous le même compte et vérifier le brouillon et la commande inchangée.
- **R05 :** sur Android réel et données fictives, soumettre deux fois la même commande en simulant un accusé perdu. Vérifier un résultat métier et une seule révision, avec le même accusé. Ne pas comptabiliser un émulateur ou un test serveur comme preuve sur appareil réel.
- Joindre les exécutions CI backend, web, mobile et conventions ; consigner les écarts et la relecture humaine dans le journal G2. Ce document ne constitue ni preuve d’exécution, ni approbation du jalon.
