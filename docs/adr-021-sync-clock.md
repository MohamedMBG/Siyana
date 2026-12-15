# ADR-021 — Révisions du journal de synchronisation G2

- Date : 2026-12-14
- Statut : proposée, implémentée dans le candidat G2 ; validation d’équipe en attente.
- Décideurs : développeurs A et B, lors de la revue G2 ([#8](https://github.com/MohamedMBG/Siyana/issues/8)).
- Exigences concernées : SYN-02, SYN-03, R05.
- Contexte : un client hors ligne doit reprendre à partir d’une révision cohérente et pouvoir renvoyer la même commande après la perte de son acquittement.
- Décision : une transaction verrouille la ligne unique `sync_clock` jusqu’au commit. Elle valide ensemble le rapport, la version de son ordre, la révision et l’acquittement idempotent. Les lectures du snapshot et du journal utilisent une vue cohérente du watermark et des changements accessibles au compte. Une reprise envoie le même identifiant avec un contenu inchangé.
- Alternative écartée : attribuer les révisions avec une simple séquence sans coordonner l’ordre des commits. Un client pourrait avancer son curseur au-delà d’une révision réservée dont la transaction n’est pas encore visible.
- Conséquences : le verrou global réduit le parallélisme des écritures. Le [protocole v0 proposé dans #151](https://github.com/MohamedMBG/Siyana/pull/151) précise l’interface et les limites du snapshot.
- Condition de réexamen : si la contention mesurée au volume du pilote compromet l’objectif de latence retenu par l’équipe, comparer les solutions qui garantissent le même ordre de publication.
