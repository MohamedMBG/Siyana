# Journal du sprint 1 — cadrer (S1–S2)

**Situation au 8 décembre 2026 — porte G1 ouverte.**

## Objectif

Cadrer le besoin et préparer un dépôt de travail professionnel ([planning](../Planning_GMAO_PME_14_Semaines.md), section 14).

## Tickets engagés

| Ticket | Livré sur `main` | Reste à faire |
|---|---|---|
| [#4](https://github.com/MohamedMBG/Siyana/issues/4) | Projet de CDC ([#105](https://github.com/MohamedMBG/Siyana/pull/105), [#106](https://github.com/MohamedMBG/Siyana/pull/106)) | Acceptation de la dispense d’entretien métier par l’encadrant |
| [#5](https://github.com/MohamedMBG/Siyana/issues/5) | Étude de l'existant et parcours ([#104](https://github.com/MohamedMBG/Siyana/pull/104)), questionnaire ([#118](https://github.com/MohamedMBG/Siyana/pull/118)), dépôt ([#1](https://github.com/MohamedMBG/Siyana/pull/1), [#2](https://github.com/MohamedMBG/Siyana/pull/2), [#103](https://github.com/MohamedMBG/Siyana/pull/103)) | Acceptation de la dispense de diffusion du questionnaire par l’encadrant |
| [#6](https://github.com/MohamedMBG/Siyana/issues/6) | Dictionnaire et matrice de traçabilité ([#107](https://github.com/MohamedMBG/Siyana/pull/107)), estimation ([#109](https://github.com/MohamedMBG/Siyana/pull/109)), règles et indicateurs (#106) | Aucun : matrice des droits complétée ([#123](https://github.com/MohamedMBG/Siyana/pull/123), [#127](https://github.com/MohamedMBG/Siyana/pull/127)) |
| [#7](https://github.com/MohamedMBG/Siyana/issues/7) | Dossier de cadrage ([#108](https://github.com/MohamedMBG/Siyana/pull/108)), BPMN cible et maquettes ([#119](https://github.com/MohamedMBG/Siyana/pull/119)), décisions proposées ([#120](https://github.com/MohamedMBG/Siyana/pull/120)) | Aucun : décisions acceptées le 4 décembre 2026 |

Les développeurs A et B ont accepté les livrables le 4 décembre 2026, hors GitHub. #6 et #7 sont terminés ; #4 et #5 attendent les éléments ci-dessus.

## Heures et réserve

Les heures consommées et la réserve utilisée n'ont pas été consignées. La vélocité du sprint 1 ne peut donc pas servir au recalage demandé par la section 14 du planning ; les développeurs A et B complètent ces valeurs s'ils en disposent.

## Défauts et écarts

- Les PR fusionnées au 4 décembre ([#1](https://github.com/MohamedMBG/Siyana/pull/1), [#2](https://github.com/MohamedMBG/Siyana/pull/2), [#103](https://github.com/MohamedMBG/Siyana/pull/103) à #109, #118 à #123, #125 et [#127](https://github.com/MohamedMBG/Siyana/pull/127)) n'ont pas d'approbation enregistrée de l'autre développeur sur GitHub. La protection de `main` date du 15 novembre : #1 a été fusionnée avant, et les suivantes l'ont été par la dérogation de règle du dépôt. Les deux développeurs les ont acceptées hors GitHub le 4 décembre 2026 ; l'historique GitHub reste sans revue.
- `secret-scan` s'exécute sur les PR, mais n'est pas un contrôle obligatoire de `main`, contrairement à ce que propose ADR-001.
- Aucun entretien autorisé ni aucune diffusion du questionnaire n’ont eu lieu. Aucune réponse ni observation de terrain n’a été recueillie. Le processus de la PME fictive repose sur des hypothèses documentées dans le CDC.
- Les contradictions et manques du CDC suivis par [#100](https://github.com/MohamedMBG/Siyana/issues/100) à [#102](https://github.com/MohamedMBG/Siyana/issues/102) et [#110](https://github.com/MohamedMBG/Siyana/issues/110) à [#117](https://github.com/MohamedMBG/Siyana/issues/117) sont tranchés par ADR-002, ADR-003 et ADR-008 à ADR-016.

## Décisions

Le 4 décembre 2026, les développeurs A et B ont accepté hors GitHub ADR-001 à ADR-016 du [registre](../decisions.md). D-01, D-02, D-03, D-05, D-09 et D-10 sont tranchées par ADR-002 à ADR-007 ; D-04, D-06, D-07 et D-08 restent planifiées avec un responsable et une échéance.

Le 8 décembre 2026, l’équipe a approuvé la PME fictive de conditionnement comme référence et les dispenses d’entretien métier (#4) et de diffusion du questionnaire (#5). Les tickets restent ouverts jusqu’à la décision de l’encadrant sur chaque dispense et la réalisation de ses conditions éventuelles. [ADR-017](../decisions.md#adr-017--pme-fictive-et-dispenses-de-terrain-133) · [Changement de périmètre #133](https://github.com/MohamedMBG/Siyana/issues/133)

## Porte G1

| Critère | État | Preuve ou manque |
|---|---|---|
| CDC `cdc-v1.0` relu avec l'encadrant | Non atteint | Projet de CDC sur `main` ; relecture non tenue, étiquette absente |
| Backlog estimé, au plus 80 % de la capacité | Non atteint | 609 h proposées pour une limite de 360 h. La prolongation proposée porte le plafond à 660 h et attend l’arbitrage de l’encadrant. [Estimation et ventilation proposées](../estimation-backlog.md) |
| Dispenses d’entretien et de diffusion | Accord de l’équipe acquis | Deux décisions de l’encadrant attendues (#4 et #5) |
| D-01 à D-10 tranchées ou planifiées | Atteint | Six décisions tranchées par ADR, quatre planifiées dans le registre |
| Protection de `main`, hook et modèles | Partiel | Règles, hook et modèles présents ; `secret-scan` n'est pas encore un contrôle obligatoire de `main` (ADR-001) |

## Demandes à l'encadrant

1. Accepter une réduction de périmètre, plus de capacité ou un nouveau calendrier, sur la base de l'estimation.
2. Se prononcer séparément sur les alternatives proposées pour l’entretien (#4) et la diffusion du questionnaire (#5).
3. Répondre à D-06 et confirmer D-08.
4. Relire le CDC avant l'étiquette `cdc-v1.0`.

## Cérémonies

Aucun compte rendu de revue ni de rétrospective n'est disponible. Les actions de rétrospective seront ajoutées après sa tenue.

À la revue, présenter le processus fictif et les limites du benchmark, examiner les deux demandes terrain puis arbitrer l’écart de 249 h entre le backlog et le plafond de G1. À la rétrospective, examiner le suivi des heures et les revues de PR. Consigner les actions effectivement convenues, leur responsable et leur échéance.
