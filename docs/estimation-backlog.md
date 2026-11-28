# Estimation du backlog

**Statut : proposition, à réviser par les deux développeurs.** Aucune de ces heures n'est mesurée. Elles sont des jugements par exigence, sans historique de vélocité, et servent à préparer la porte G1.

## 1. Méthode

- Une ligne par exigence du [planning](Planning_GMAO_PME_14_Semaines.md), section 5. A et B suivent la répartition de la section 14.
- Chaque valeur comprend code, tests automatisés et documentation. Elle exclut les cérémonies et la revue des PR, déjà déduites de la production nette.
- Exclus : le sprint 1, le rapport, la soutenance, la documentation finale et les défauts. Les heures sont rattachées au sprint où l'exigence se termine, même si une tranche commence plus tôt.
- Les questions #100, #101 et #102 peuvent modifier ces valeurs.

## 2. Capacité

| Élément | Calcul | Heures |
|---|---|---|
| Production nette des sprints 2 à 7 | 6 × 75 | 450 |
| Limite de la porte G1 | 80 % de 450 | 360 |
| Production nette des sprints 2 à 6, sans la stabilisation | 5 × 75 | 375 |

## 3. Résultat

| Mesure | Heures |
|---|---|
| Développeur A | 346 |
| Développeur B | 258 |
| **Total** | **604** |
| dont P0 | 418 |
| dont P1 | 186 |
| Écart à la limite de 360 h | +244 (134 % de 450 h) |

| Sprint | A | B | Total | Écart à 75 h |
|---|---|---|---|---|
| 2 | 32 | 30 | 62 | -13 |
| 3 | 118 | 82 | 200 | +125 |
| 4 | 67 | 54 | 121 | +46 |
| 5 | 67 | 48 | 115 | +40 |
| 6 | 62 | 44 | 106 | +31 |

La proposition dépasse la limite de G1. Selon le planning, une réduction de périmètre acceptée par l'encadrant est alors nécessaire avant tout code. Les exigences P0 seules dépassent déjà 360 h : retirer tous les P1 ne suffirait pas.

**Sensibilité.** Si chaque valeur est surestimée de 25 %, le total est de 483 h ; si elle est sous-estimée de 25 %, il est de 755 h.

## 4. Pistes à soumettre à l'encadrant

Aucune n'est appliquée. Chacune est un changement du CDC, et la qualité n'est pas une variable d'ajustement.

| Piste | Effet |
|---|---|
| Revoir la capacité (30 h par semaine et par personne) ou le calendrier | Aucun retrait de fonction |
| Simplifier des P1 : SOC-06, EQ-04, PRE-03, STK-05, PIL-04, SYN-05 | Jusqu'à 55 h si tout était retiré |
| Réduire les écrans web au parcours nécessaire | À chiffrer par ticket |

Les exigences P1 restent attendues pour la version complète ; les retirer réduit les modules annoncés et demande un accord explicite.

## 5. Détail

| Exigence | Priorité | Sprint | A | B | Total |
|---|---|---|---|---|---|
| SOC-01 | P0 | 2 | 12 | 6 | 18 |
| SOC-02 | P0 | 3 | 8 | 2 | 10 |
| SOC-03 | P0 | 3 | 8 | 5 | 13 |
| SOC-04 | P0 | 2 | 8 | 0 | 8 |
| SOC-05 | P0 | 3 | 6 | 0 | 6 |
| SOC-06 | P1 | 5 | 4 | 3 | 7 |
| SOC-07 | P0 | 3 | 5 | 3 | 8 |
| EQ-01 | P0 | 3 | 5 | 5 | 10 |
| EQ-02 | P0 | 3 | 3 | 5 | 8 |
| EQ-03 | P0 | 3 | 1 | 5 | 6 |
| EQ-04 | P1 | 4 | 5 | 7 | 12 |
| EQ-05 | P0 | 4 | 3 | 1 | 4 |
| INT-01 | P0 | 3 | 5 | 5 | 10 |
| INT-02 | P0 | 3 | 4 | 3 | 7 |
| INT-03 | P0 | 3 | 5 | 4 | 9 |
| INT-04 | P0 | 3 | 5 | 5 | 10 |
| INT-05 | P0 | 3 | 8 | 2 | 10 |
| INT-06 | P0 | 3 | 8 | 12 | 20 |
| INT-07 | P0 | 5 | 6 | 4 | 10 |
| INT-08 | P1 | 5 | 3 | 2 | 5 |
| PRE-01 | P1 | 3 | 6 | 5 | 11 |
| PRE-02 | P1 | 4 | 5 | 4 | 9 |
| PRE-03 | P1 | 4 | 6 | 2 | 8 |
| PRE-04 | P0 | 3 | 8 | 0 | 8 |
| PRE-05 | P1 | 4 | 2 | 4 | 6 |
| STK-01 | P1 | 4 | 4 | 4 | 8 |
| STK-02 | P0 | 4 | 6 | 4 | 10 |
| STK-03 | P0 | 4 | 6 | 4 | 10 |
| STK-04 | P0 | 4 | 6 | 5 | 11 |
| STK-05 | P1 | 4 | 6 | 5 | 11 |
| STK-06 | P0 | 4 | 4 | 2 | 6 |
| MOB-01 | P0 | 3 | 0 | 8 | 8 |
| MOB-02 | P0 | 3 | 0 | 5 | 5 |
| MOB-03 | P0 | 2 | 0 | 14 | 14 |
| MOB-04 | P0 | 5 | 0 | 14 | 14 |
| MOB-05 | P0 | 4 | 0 | 12 | 12 |
| MOB-06 | P0 | 5 | 0 | 9 | 9 |
| MOB-07 | P0 | 5 | 0 | 6 | 6 |
| PIL-01 | P1 | 6 | 12 | 0 | 12 |
| PIL-02 | P1 | 6 | 7 | 0 | 7 |
| PIL-03 | P1 | 6 | 7 | 0 | 7 |
| PIL-04 | P1 | 6 | 7 | 0 | 7 |
| IA-01 | P1 | 6 | 0 | 10 | 10 |
| IA-02 | P1 | 6 | 4 | 16 | 20 |
| PAN-01 | P0 | 3 | 6 | 3 | 9 |
| PAN-02 | P0 | 3 | 4 | 2 | 6 |
| PAN-03 | P1 | 5 | 6 | 4 | 10 |
| PAN-04 | P1 | 3 | 7 | 2 | 9 |
| SYN-01 | P0 | 3 | 9 | 0 | 9 |
| SYN-02 | P0 | 4 | 14 | 0 | 14 |
| SYN-03 | P0 | 5 | 12 | 0 | 12 |
| SYN-04 | P0 | 5 | 10 | 2 | 12 |
| SYN-05 | P1 | 5 | 6 | 4 | 10 |
| SYN-06 | P0 | 5 | 10 | 0 | 10 |
| NFR-SEC-01 | P0 | 5 | 10 | 0 | 10 |
| NFR-SEC-02 | P0 | 3 | 7 | 1 | 8 |
| NFR-SEC-03 | P0 | 2 | 4 | 2 | 6 |
| NFR-PERF-01 | P1 | 6 | 5 | 3 | 8 |
| NFR-OPS-01 | P0 | 6 | 8 | 2 | 10 |
| NFR-OPS-02 | P0 | 6 | 8 | 0 | 8 |
| NFR-UX-01 | P1 | 6 | 0 | 9 | 9 |
| NFR-DATA-01 | P0 | 6 | 4 | 4 | 8 |
| NFR-QUAL-01 | P0 | 2 | 8 | 8 | 16 |

À découper avant engagement, car une part dépasse 12 h : MOB-03, MOB-04, IA-02, SYN-02.
