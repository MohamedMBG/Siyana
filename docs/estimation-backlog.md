# Estimation du backlog

**Calendrier approuvé à G1.** Le 8 décembre 2026, l’équipe a confirmé que l’encadrant a accepté le calendrier de 24 semaines pour les 609 h estimées. La charge représente 73,8 % des 825 h nettes après G1. Le plafond de 80 % est de 660 h. Les heures par exigence sont des estimations à suivre en sprint.

## 1. Méthode

- Une ligne par exigence du [planning](Planning_GMAO_PME_14_Semaines.md), section 5. A et B suivent la répartition de la section 14.
- Chaque valeur comprend code, tests automatisés et documentation. Elle exclut les cérémonies et la revue des PR, déjà déduites de la production nette.
- Exclus : le sprint 1, le rapport, la soutenance, la documentation finale et les défauts. Le détail indique le sprint où l'exigence se termine. Le bilan par sprint impute chaque tranche au sprint qui la livre.
- ADR-013 et ADR-014 révisent INT-07 et PRE-02 ; les décisions ADR-008 à ADR-010 (#100 à #102) ne demandent pas de révision.

## 2. Capacité du calendrier initial de 14 semaines

| Élément | Calcul | Heures |
|---|---|---|
| Production nette des sprints 2 à 7 | 6 × 75 | 450 |
| Limite de la porte G1 | 80 % de 450 | 360 |
| Production nette des sprints 2 à 6, sans la stabilisation | 5 × 75 | 375 |
| Plafond individuel des sprints 2 à 6 | 5 × 38 | 190 |

Les 75 h d'équipe sont l'hypothèse moyenne du planning (§14.1). Le plafond individuel utilise la borne haute de 38 h par sprint. Le sprint 7 reste consacré à la stabilisation et à la soutenance. La réserve reste hors du calcul.

## 3. Résultat

| Charge (h) | A | B | Équipe |
|---|---:|---:|---:|
| P0 | 246 | 175 | 421 |
| P1 | 103 | 85 | 188 |
| **Total** | **349** | **260** | **609** |
| Écart aux plafonds de 190 h par développeur et de 360 h à G1 | +159 | +70 | +249 |

La ventilation proposée ci-dessous reprend les travaux anticipés du planning (§14.3). Les heures avancées sont déduites du sprint de fin, sans changer le total de l'exigence. Les deux développeurs doivent réviser cette ventilation avant engagement.

| Exigence | Tranche avancée | Sprint de livraison | Sprint de fin | A (h) | B (h) |
|---|---|---:|---:|---:|---:|
| SYN-02 | Première commande idempotente, vérifiée par R05 | 2 | 4 | 7 | 0 |
| SYN-03 | Journal et curseur de la première tranche | 2 | 5 | 6 | 0 |
| EQ-02 | Première liste web des équipements | 2 | 3 | 0 | 2 |
| MOB-05 | Envoi et reprise nécessaires à R05 | 2 | 4 | 0 | 4 |
| NFR-PERF-01 | Première mesure de performance de la synchronisation | 5 | 6 | 2 | 0 |
| NFR-UX-01 | États des écrans mobiles du parcours hors ligne | 5 | 6 | 0 | 3 |
| IA-01 | Début du générateur synthétique et des variables | 5 | 6 | 0 | 4 |

| Sprint | A (h) | Écart A à 38 h | B (h) | Écart B à 38 h | Total (h) | Écart à 75 h |
|---|---:|---:|---:|---:|---:|---:|
| 2 | 45 | +7 | 36 | -2 | 81 | +6 |
| 3 | 118 | +80 | 80 | +42 | 198 | +123 |
| 4 | 61 | +23 | 51 | +13 | 112 | +37 |
| 5 | 65 | +27 | 56 | +18 | 121 | +46 |
| 6 | 60 | +22 | 37 | -1 | 97 | +22 |

La répartition initiale sur 14 semaines dépassait la limite de G1. Selon le planning, une réduction de périmètre acceptée par l'encadrant est alors nécessaire avant tout code. Les exigences P0 seules dépassent déjà 360 h : retirer tous les P1 ne suffirait pas.

**Sensibilité.** Si l'estimation dépasse de 25 % la charge réelle, celle-ci vaut `609 / 1,25`, soit environ 487 h. Si l'estimation est inférieure de 25 % à la charge réelle, celle-ci vaut `609 / 0,75`, soit environ 812 h.

## 4. Options examinées à G1

Les écarts ci-dessous sont la charge moins le plafond du scénario. Un écart positif indique un dépassement. L’encadrant a retenu la prolongation à capacité constante. À capacité inchangée, tout retrait de périmètre exige l'accord de l'encadrant et suit la procédure de changement du CDC. Les critères de qualité s'appliquent dans chaque scénario.

| Piste | Hypothèse chiffrée | Écart équipe à G1 (h) | Écart A au gel (h) | Écart B au gel (h) |
|---|---|---:|---:|---:|
| Renforcer la capacité au calendrier actuel | 70 h nettes par sprint sur le périmètre A et 56 h sur le périmètre B, renfort compris. Seuil G1 de 604,8 h sur six sprints et plafonds de 350 h et 280 h au gel. | +4,2 | -1 | -20 |
| Prolonger le calendrier à capacité constante | 11 sprints après G1, dont 10 avant le gel et un de stabilisation. Seuil G1 de 660 h et plafonds de 380 h chacun au gel. | -51 | -31 | -120 |
| Simplifier six P1 (SOC-06, EQ-04, PRE-03, STK-05, PIL-04, SYN-05) | Gain maximal en cas de retrait intégral de 34 h sur A et de 21 h sur B. | +194 | +125 | +49 |
| Conserver les P0 seuls | 246 h sur A et 175 h sur B. | +61 | +56 | -15 |
| Réduire les écrans web au parcours nécessaire | Gain à chiffrer par ticket. Il faut retirer au moins 249 h au total, dont au moins 159 h sur A et 70 h sur B, à répartition inchangée. | À chiffrer | À chiffrer | À chiffrer |

Les scénarios de capacité et de calendrier demandent une nouvelle ventilation par sprint qui préserve les dépendances et les critères de recette. Les écarts cumulés ne suffisent pas à garantir le passage de chaque porte.

### Ventilation du calendrier approuvé

Les dispenses de terrain concernent le sprint 1, déjà exclu des 609 h. Le scénario ci-dessous répartit les mêmes charges sur dix créneaux de deux semaines avant le gel. Un onzième créneau après G1 est réservé à la stabilisation et à la soutenance. La durée totale, sprint 1 compris, est de 24 semaines.

| Créneau après G1 | Lots du planning d’origine (A/B en h) | A (h) | B (h) | Total (h) |
|---|---|---:|---:|---:|
| 1 | S2 (35/28) | 35 | 28 | 63 |
| 2 | S2 (10/8), S3 (25/17) | 35 | 25 | 60 |
| 3 | S3 (35/24) | 35 | 24 | 59 |
| 4 | S3 (35/23) | 35 | 23 | 58 |
| 5 | S3 (23/16), S4 (12/10) | 35 | 26 | 61 |
| 6 | S4 (35/29) | 35 | 29 | 64 |
| 7 | S4 (14/12), S5 (21/18) | 35 | 30 | 65 |
| 8 | S5 (35/30) | 35 | 30 | 65 |
| 9 | S5 (9/8), S6 (26/16) | 35 | 24 | 59 |
| 10 | S6 (34/21) | 34 | 21 | 55 |
| **Total** | | **349** | **260** | **609** |

Cette ventilation est une proposition de charge. Lorsqu’un créneau couvre deux lots, traiter les prérequis du premier avant de démarrer les tickets dépendants du suivant. Les développeurs doivent ordonnancer les tickets et vérifier les scénarios de recette avant engagement. La date civile de chaque créneau sera fixée lors de la planification.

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
| INT-07 | P0 | 5 | 8 | 5 | 13 |
| INT-08 | P1 | 5 | 3 | 2 | 5 |
| PRE-01 | P1 | 3 | 6 | 5 | 11 |
| PRE-02 | P1 | 4 | 6 | 5 | 11 |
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

### Découpage proposé avant engagement

Le plafond de 12 h porte sur l'ensemble d'un ticket. Les neuf exigences qui le dépassent sont à découper selon les tranches suivantes. Avant engagement, chaque ticket doit préciser ses critères de recette, ses dépendances, son responsable et son relecteur, ainsi que son effet sur la synchronisation, les données hors ligne et les droits.

| Exigence | Tranches (heures par ticket) |
|---|---|
| SOC-01 | Session serveur, renouvellement et révocation (A, 12 h). Connexion et fin de session dans les clients (B, 6 h). |
| SOC-03 | Gestion des sites, lignes, utilisateurs et affectations dans l'API (A, 8 h). Écrans d'administration associés (B, 5 h). |
| INT-06 | Contrat et persistance du rapport, temps et checklist (A, 8 h). Saisie locale et édition du rapport avant envoi (B, 12 h). |
| INT-07 | Contrôles bloquants, clôture et correction après clôture avec version, audit et recalcul dans l'API (A, 8 h). Écrans de vérification, de clôture et de correction (B, 5 h). |
| MOB-03 | Persistance atomique du brouillon et de sa commande (B, 8 h). Relecture de la file et reprise du brouillon par l'écran après redémarrage (B, 6 h). |
| MOB-04 | Intégration du parcours de saisie INT-06 sans appel réseau obligatoire et recette en mode avion (B, 8 h). Capture et conservation locale des photos associées au rapport (B, 6 h). |
| IA-02 | Comparaison des modèles et vérification sur anomalies injectées (B, 10 h). Publication des scores et isolation du traitement (A, 4 h). Affichage des scores, de leur ancienneté et des limites (B, 6 h). |
| SYN-02 | Réception et répétition idempotente d'une commande pour R05 (A, 7 h, sprint 2). Résultat par commande et traitement des dépendances pour R06 (A, 7 h, sprint 4). |
| NFR-QUAL-01 | Vérifications du backend et démarrage reproductible par Docker (A, 8 h). Vérifications et CI du web et du mobile (B, 8 h). |
