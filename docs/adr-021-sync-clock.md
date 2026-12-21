# ADR-021 — Révisions du journal de synchronisation G2

- Date : 2026-12-14
- Statut : proposée, implémentée sur `main` depuis [#151](https://github.com/MohamedMBG/Siyana/pull/151). Validation d’équipe en attente.
- Décideurs : développeurs A et B, lors de la revue G2 ([#8](https://github.com/MohamedMBG/Siyana/issues/8)).
- Exigences concernées : SYN-02, SYN-03, R05.
- Contexte : un client hors ligne doit reprendre à partir d’une révision cohérente et pouvoir renvoyer la même commande après la perte de son acquittement.
- Décision : une transaction verrouille la ligne unique `sync_clock` jusqu’au commit. Elle publie la révision et enregistre la note, son changement et son accusé dans la même ligne. L’ajout conserve la version de l’OT. Les lectures du snapshot et du journal utilisent une vue cohérente de la révision haute et des changements accessibles au compte. Une reprise envoie la même commande et reçoit l’accusé initial.
- Alternative écartée : attribuer les révisions avec une simple séquence sans coordonner l’ordre des commits. Un client pourrait avancer son curseur au-delà d’une révision réservée dont la transaction n’est pas encore visible.
- Conséquences : le verrou global réduit le parallélisme des écritures. Le [protocole v0](sync-protocol.md#lecture-paginée-du-journal-syn-03) précise les règles de lecture du journal.
- Condition de réexamen : si la contention mesurée empêche le rattrapage de 100 commandes courtes en moins de 30 secondes sur une connexion stable, hors photos ([CDC §12](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md#12-volumétrie-et-performance)), comparer les solutions qui garantissent le même ordre de publication.
