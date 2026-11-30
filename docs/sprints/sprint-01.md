# Journal du sprint 1 — cadrer (S1–S2)

**État au 30 novembre 2026 : porte G1 non franchie.** Ce journal consigne seulement ce que le dépôt et GitHub permettent de vérifier.

## Objectif

Cadrer le besoin et préparer un dépôt de travail professionnel ([planning](../Planning_GMAO_PME_14_Semaines.md), section 14).

## Tickets engagés

| Ticket | Livré sur `main` | Reste à faire |
|---|---|---|
| [#4](https://github.com/MohamedMBG/Siyana/issues/4) | Projet de CDC ([#105](https://github.com/MohamedMBG/Siyana/pull/105), [#106](https://github.com/MohamedMBG/Siyana/pull/106)) | Entretien métier |
| [#5](https://github.com/MohamedMBG/Siyana/issues/5) | Étude de l'existant et parcours ([#104](https://github.com/MohamedMBG/Siyana/pull/104)), questionnaire ([#118](https://github.com/MohamedMBG/Siyana/pull/118)), dépôt ([#1](https://github.com/MohamedMBG/Siyana/pull/1), [#2](https://github.com/MohamedMBG/Siyana/pull/2), [#103](https://github.com/MohamedMBG/Siyana/pull/103)) | Diffusion du questionnaire |
| [#6](https://github.com/MohamedMBG/Siyana/issues/6) | Dictionnaire et matrice de traçabilité ([#107](https://github.com/MohamedMBG/Siyana/pull/107)), estimation ([#109](https://github.com/MohamedMBG/Siyana/pull/109)), règles et indicateurs (#106) | Compléter la matrice des droits après [#111](https://github.com/MohamedMBG/Siyana/issues/111) |
| [#7](https://github.com/MohamedMBG/Siyana/issues/7) | Dossier de cadrage ([#108](https://github.com/MohamedMBG/Siyana/pull/108)), BPMN cible et maquettes ([#119](https://github.com/MohamedMBG/Siyana/pull/119)), décisions proposées ([#120](https://github.com/MohamedMBG/Siyana/pull/120)) | Accepter ou refuser les décisions |

Les livrables sont rédigés ; aucun ticket n'est terminé tant que l'approbation du second développeur et les éléments ci-dessus manquent.

## Heures et réserve

Les heures consommées et la réserve utilisée n'ont pas été consignées. La vélocité du sprint 1 ne peut donc pas servir au recalage demandé par la section 14 du planning ; les développeurs A et B complètent ces valeurs s'ils en disposent.

## Défauts et écarts

- Les PR fusionnées au 30 novembre ([#1](https://github.com/MohamedMBG/Siyana/pull/1), [#2](https://github.com/MohamedMBG/Siyana/pull/2), [#103](https://github.com/MohamedMBG/Siyana/pull/103) à #109 et #118 à [#121](https://github.com/MohamedMBG/Siyana/pull/121)) n'ont pas d'approbation enregistrée de l'autre développeur sur GitHub. La protection de `main` date du 15 novembre : #1 a été fusionnée avant, et les suivantes l'ont été par la dérogation de règle du dépôt. La relecture du second développeur reste due.
- `secret-scan` s'exécute sur les PR, mais n'est pas un contrôle obligatoire de `main`, contrairement à ce que propose ADR-001.
- Aucun entretien réel n'est documenté ; le cadrage utilise une entreprise fictive.
- Les contradictions et manques du CDC sont suivis par [#100](https://github.com/MohamedMBG/Siyana/issues/100) à [#102](https://github.com/MohamedMBG/Siyana/issues/102) et [#110](https://github.com/MohamedMBG/Siyana/issues/110) à [#117](https://github.com/MohamedMBG/Siyana/issues/117).

## Décisions

Aucune décision D-01 à D-10 n'est acceptée à cette date. D-01, D-02, D-03, D-05, D-09 et D-10 ont une proposition dans le [registre](../decisions.md) ; D-04, D-06, D-07 et D-08 y sont planifiées avec un responsable et une échéance.

## Porte G1

| Critère | État | Preuve ou manque |
|---|---|---|
| CDC `cdc-v1.0` relu avec l'encadrant | Non atteint | Projet de CDC sur `main` ; relecture non tenue, étiquette absente |
| Backlog estimé, au plus 80 % de la capacité | Non atteint | 604 h proposées pour une limite de 360 h ([estimation](../estimation-backlog.md)) ; réduction à accepter par l'encadrant avant tout code |
| D-01 à D-10 tranchées ou planifiées | Partiel | Propositions à accepter, autres décisions planifiées |
| Protection de `main`, hook et modèles | Partiel | Règles, hook et modèles présents ; approbations manquantes ci-dessus |

## Demandes à l'encadrant

1. Accepter une réduction de périmètre, plus de capacité ou un nouveau calendrier, sur la base de l'estimation.
2. Accepter l'entreprise fictive, ou faciliter un entretien avec une PME.
3. Répondre à D-06 et confirmer D-08.
4. Relire le CDC avant l'étiquette `cdc-v1.0`.

## Cérémonies

Aucun compte rendu de revue ni de rétrospective n'est disponible. Les actions de rétrospective seront ajoutées après sa tenue.
