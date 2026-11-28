# Plan de tests et traçabilité

**Statut : projet, non validé.** Aucun test n'est écrit et aucun scénario n'a été exécuté : le dépôt ne contient pas de code applicatif validé. La base provisoire est le [planning](Planning_GMAO_PME_14_Semaines.md), sections 5, 14.4 et 15.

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

« Sprint » est celui où l'exigence est terminée. La porte du scénario est entre parenthèses.

| Exigence | Priorité | Sprint | Scénarios (porte) | Test automatisé | Résultat |
|---|---|---|---|---|---|
| SOC-01 | P0 | 2 | R11 (G5), R31 (G5) | À écrire | Non exécuté |
| SOC-02 | P0 | 3 | R03 (G3), R32 (G5) | À écrire | Non exécuté |
| SOC-03 | P0 | 3 | R37 (G3) | À écrire | Non exécuté |
| SOC-04 | P0 | 2 | R39 (G6) | À écrire | Non exécuté |
| SOC-05 | P0 | 3 | R37 (G3) | À écrire | Non exécuté |
| SOC-06 | P1 | 5 | R31 (G5) | À écrire | Non exécuté |
| SOC-07 | P0 | 3 | R31 (G5) | À écrire | Non exécuté |
| EQ-01 | P0 | 3 | R34 (G3) | À écrire | Non exécuté |
| EQ-02 | P0 | 3 | R34 (G3) | À écrire | Non exécuté |
| EQ-03 | P0 | 3 | R34 (G3) | À écrire | Non exécuté |
| EQ-04 | P1 | 4 | R30 (G4) | À écrire | Non exécuté |
| EQ-05 | P0 | 4 | R25 (G4) | À écrire | Non exécuté |
| INT-01 | P0 | 3 | R01 (G3) | À écrire | Non exécuté |
| INT-02 | P0 | 3 | R01 (G3) | À écrire | Non exécuté |
| INT-03 | P0 | 3 | R02 (G3) | À écrire | Non exécuté |
| INT-04 | P0 | 3 | R02 (G3) | À écrire | Non exécuté |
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
| MOB-01 | P0 | 3 | R02 (G3) | À écrire | Non exécuté |
| MOB-02 | P0 | 3 | R26 (G3) | À écrire | Non exécuté |
| MOB-03 | P0 | 2 | R04 (G2 (tranche), G5) | À écrire | Non exécuté |
| MOB-04 | P0 | 5 | R04 (G2 (tranche), G5), R09 (G5), R19 (G5) | À écrire | Non exécuté |
| MOB-05 | P0 | 4 | R05 (G2), R06 (G4), R12 (G5) | À écrire | Non exécuté |
| MOB-06 | P0 | 5 | R07 (G5) | À écrire | Non exécuté |
| MOB-07 | P0 | 5 | R18 (G5) | À écrire | Non exécuté |
| PIL-01 | P1 | 6 | R16 (G6) | À écrire | Non exécuté |
| PIL-02 | P1 | 6 | R17 (G6) | À écrire | Non exécuté |
| PIL-03 | P1 | 6 | R38 (G6) | À écrire | Non exécuté |
| PIL-04 | P1 | 6 | R29 (G6) | À écrire | Non exécuté |
| IA-01 | P1 | 6 | R21 (G6) | À écrire | Non exécuté |
| IA-02 | P1 | 6 | R21 (G6) | À écrire | Non exécuté |
| PAN-01 | P0 | 3 | R33 (G3) | À écrire | Non exécuté |
| PAN-02 | P0 | 3 | R33 (G3) | À écrire | Non exécuté |
| PAN-03 | P1 | 5 | R16 (G6) | À écrire | Non exécuté |
| PAN-04 | P1 | 3 | R16 (G6), R33 (G3) | À écrire | Non exécuté |
| SYN-01 | P0 | 3 | R40 (G3) | À écrire | Non exécuté |
| SYN-02 | P0 | 4 | R05 (G2), R06 (G4), R07 (G5) | À écrire | Non exécuté |
| SYN-03 | P0 | 5 | R13 (G5), R14 (G5) | À écrire | Non exécuté |
| SYN-04 | P0 | 5 | R10 (G5) | À écrire | Non exécuté |
| SYN-05 | P1 | 5 | R23 (G5) | À écrire | Non exécuté |
| SYN-06 | P0 | 5 | R09 (G5) | À écrire | Non exécuté |
| NFR-SEC-01 | P0 | 5 | R32 (G5) | À écrire | Non exécuté |
| NFR-SEC-02 | P0 | 3 | R11 (G5) | À écrire | Non exécuté |
| NFR-SEC-03 | P0 | 2 | R39 (G6) | À écrire | Non exécuté |
| NFR-PERF-01 | P1 | 6 | R41 (G6) | À écrire | Non exécuté |
| NFR-OPS-01 | P0 | 6 | R39 (G6) | À écrire | Non exécuté |
| NFR-OPS-02 | P0 | 6 | R22 (G6) | À écrire | Non exécuté |
| NFR-UX-01 | P1 | 6 | R41 (G6) | À écrire | Non exécuté |
| NFR-DATA-01 | P0 | 6 | R39 (G6) | À écrire | Non exécuté |
| NFR-QUAL-01 | P0 | 2 | R39 (G6) | À écrire | Non exécuté |

## 4. Exigences sans scénario

Chaque exigence est citée par au moins un scénario R.

### Exigences terminées avant la porte de leur premier scénario

Le planning (section 14.4) termine ces exigences dans un sprint antérieur à la première porte où un scénario les vérifie. D'ici là, seul un test automatisé peut prouver le critère ; le scénario ne suffit pas à clore le ticket.

| Exigence | Sprint | Premier scénario |
|---|---|---|
| SOC-01 | 2 | R11, R31 (G5) |
| SOC-04, NFR-SEC-03, NFR-QUAL-01 | 2 | R39 (G6) |
| SOC-07 | 3 | R31 (G5) |
| NFR-SEC-02 | 3 | R11 (G5) |
| PRE-01 | 3 | R35 (G4) |
| PAN-03 | 5 | R16 (G6) |

À décider : ajouter une tranche de scénario à la porte du sprint concerné, ou accepter le seul test automatisé.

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

Cas à ajouter au jeu avant PIL-01 : arrêt chevauchant, épisode ouvert, période sans panne, correction de mouvement.
