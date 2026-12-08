# Dossier de cadrage

**Statut : projet, non validé.** Ce dossier prépare la porte G1 (ticket #7). Il ne modifie ni les exigences ni les règles du [planning](Planning_GMAO_PME_14_Semaines.md). Les acteurs et situations sont fictifs. Les [maquettes](maquettes.md) et le [BPMN cible](bpmn-cible.md) sont dans des documents séparés.

## 1. Cas d'utilisation par acteur

```mermaid
flowchart LR
    OP(["Opérateur"]) --> U1["Soumettre et suivre une DI"]
    RM(["Responsable maintenance"]) --> U1
    RM --> U2["Accepter ou rejeter une DI"]
    RM --> U3["Planifier et affecter un OT"]
    RM --> U4["Vérifier, clôturer ou rouvrir"]
    RM --> U5["Arbitrer conflits et écarts"]
    RM --> U6["Gérer les fiches équipements"]
    TE(["Technicien"]) --> U1
    TE --> U7["Télécharger sa tournée"]
    TE --> U8["Exécuter un OT, avec ou sans réseau"]
    TE --> U9["Synchroniser"]
    TE --> U10["Déclarer une pièce"]
    MA(["Magasinier"]) --> U11["Valider mouvements et consommations"]
    MA --> U12["Préparer une demande d'achat"]
    DI(["Direction"]) --> U13["Consulter indicateurs et coûts"]
    RM --> U13
    AD(["Administrateur"]) --> U14["Gérer comptes, rôles, sites et appareils"]
    RM --> U15["Gérer les plans calendrier et compteur"]
    RM --> U16["Saisir un relevé de compteur"]
    TE --> U16
    RM --> U17["Consulter les échéances et retards"]
    SI(["Siyana"]) --> U18["Générer les occurrences et les OT"]
```

| Cas | Exigences | Scénarios |
|---|---|---|
| U1 Soumettre et suivre une DI | INT-01 | R01 |
| U2 Accepter ou rejeter | INT-02, PAN-01 | R01, R33 |
| U3 Planifier et affecter | INT-03, INT-04 | R02 |
| U4 Vérifier, clôturer, rouvrir | INT-05, INT-07, INT-08 | R03, R27, R28 |
| U5 Arbitrer | SYN-04, MOB-06, STK-04 | R07, R08, R10 |
| U6 Fiches équipements | EQ-01 à EQ-05 | R25, R30, R34 |
| U7 Télécharger | SYN-01, MOB-01 | R02, R40 |
| U8 Exécuter | INT-06, MOB-02, MOB-03, MOB-04 | R04, R19, R26 |
| U9 Synchroniser | SYN-02, SYN-03, SYN-05, SYN-06, MOB-05 | R05, R06, R09, R12 à R14, R23 |
| U10 Déclarer une pièce | STK-03, STK-04 | R08 |
| U11 Valider | STK-01 à STK-04, STK-06 | R08, R36 |
| U12 Demande d'achat | STK-05 | R24 |
| U13 Pilotage | PIL-01 à PIL-04, IA-02 | R16, R17, R21, R29, R38 |
| U14 Administration | SOC-01 à SOC-03, SOC-06, SOC-07 | R31, R32, R37 |
| U15 Gérer les plans calendrier et compteur, y compris désactiver une règle | PRE-01, PRE-03, PRE-05 | R15, R35 |
| U16 Saisir un relevé de compteur et signaler une valeur rétrograde | PRE-02 | R20 |
| U17 Consulter les échéances et les retards | PRE-05 | R35 (vérification de la vue à ajouter) |
| U18 Générer les occurrences et les OT sans doublon, y compris après une interruption | PRE-03, PRE-04 | R15, R35 |

Le responsable peut renvoyer un OT terminé en cours avec un motif audité (U4, INT-08). Les droits d'arbitrage (U5), d'approbation des demandes d'achat (U12), de remise en service et d'accès aux actions préventives (U15 à U17) sont fixés par la matrice des droits (ADR-011) ; le technicien ne saisit un relevé que pour un équipement lié à un OT qui lui est affecté. U18 est automatique.

## 2. Processus cible (logigramme de travail)

Ce logigramme décrit le déroulement proposé par rôle et sert de base au [BPMN cible](bpmn-cible.md).

```mermaid
flowchart TB
    subgraph Operateur["Opérateur"]
        S(("Début")) --> DI["Soumettre la DI"]
        REJ["Consulter le motif de rejet"]
    end
    subgraph Responsable["Responsable maintenance"]
        D{"Décision"}
        OT["Créer, dater, affecter l'OT"]
        V{"Rapport approuvé ?"}
        ARB["Arbitrer le conflit de synchronisation"]
        ARBS["Arbitrer l'écart de stock"]
        G{"Rapport approuvé ET validations de stock réglées ET pièces jointes obligatoires reçues ou dispensées ?"}
        AT["Attendre la résolution des blocages"]
        CL["Clôturer"]
    end
    subgraph Technicien["Technicien"]
        T["Télécharger la tournée"]
        EX["Exécuter et confirmer localement"]
        SY["Synchroniser"]
    end
    subgraph Magasinier["Magasinier"]
        P{"Une consommation reste à valider ou à arbitrer ?"}
        C{"Stock suffisant ?"}
        MV["Valider le mouvement"]
    end
    DI --> D
    D -->|"rejet"| REJ --> F1(("Fin"))
    D -->|"acceptation"| OT --> T --> EX --> SY
    SY -->|"conflit ou refus"| ARB
    ARB -->|"après résolution"| SY
    SY -->|"rapport accepté"| V
    SY --> P
    P -->|"oui"| C
    P -->|"non, aucun blocage de stock"| G
    C -->|"oui"| MV --> P
    C -->|"non"| ARBS
    ARBS -->|"après régularisation"| P
    V -->|"non, retour motivé"| EX
    V -->|"oui"| G
    G -->|"non"| AT
    AT -->|"après résolution"| G
    G -->|"oui"| CL --> F2(("Fin"))
```

La remise en service est un événement parallèle, enregistré séparément (PAN-02).

Le rapport peut être accepté par la synchronisation alors qu'une consommation reste à valider ou à arbitrer. La clôture attend l'approbation du rapport, la résolution de toutes les validations et de tous les arbitrages de stock, et la réception des pièces jointes obligatoires ou une dispense motivée du responsable (INT-07, STK-04, R27).

## 3. Contraintes

### Hors ligne

- La première connexion exige le réseau ; aucune donnée non téléchargée n'est consultable.
- Le téléphone ne garantit jamais le stock global ni l'acceptation par le serveur.
- Une révocation n'est pas reçue pendant une coupure ; elle s'applique au contact suivant ou à l'expiration de la fenêtre (D-05).
- Les données présentes sur un seul téléphone ne sont couvertes par aucune sauvegarde serveur.
- La synchronisation en arrière-plan n'est pas promise.

### Détection d'anomalies

- Données synthétiques, marquées comme telles, sans généralisation à une PME réelle.
- Graine fixe, aucune étiquette d'injection ni donnée future dans les variables.
- Un score n'est ni une probabilité de panne ni une cause.
- Un échec du job n'affecte pas le cœur métier.

## 4. Budget

Le planning exprime des heures, pas une facture. Aucun devis n'a été demandé ; aucun montant n'est donc indiqué.

| Poste | Besoin | Montant |
|---|---|---|
| Hébergement de recette | Instance commune en HTTPS ; point de départ 2 vCPU, 4 Go, à mesurer | Devis à demander |
| Stockage et sauvegarde | Base, fichiers et une copie hors du serveur | Devis à demander |
| Nom de domaine | Facultatif | Devis à demander |
| Téléphone Android de test | Appareil réel dès S3 ; vérifier s'il est déjà disponible | À confirmer |
| Connexion de test | Réseau stable pour les mesures | À confirmer |
| Licences | Aucune payante prévue dans la pile proposée, à vérifier par ADR à chaque dépendance | À confirmer |

## 5. Registre des risques

La section 17 du planning reste le registre complet. Les risques suivants sont constatés ou renforcés pendant le sprint 1.

| Risque | Signal observé | Mesure proposée | Responsable |
|---|---|---|---|
| Représentativité du cas fictif | Aucun entretien autorisé, aucune diffusion du questionnaire et aucune réponse recueillie | Documenter les hypothèses et leurs limites. L’accord sur le cas fictif et les dispenses est consigné dans ADR-017. | A |
| Dépassement de capacité | Le calendrier initial laissait un écart de 249 h | Calendrier de 24 semaines approuvé à G1. Suivre les 609 h estimées dans le plafond de 660 h. [Estimation](estimation-backlog.md) | A + B |
| Code avant G1 | Squelette Spring Boot préparé localement, hors de `main` | Ne pas l'intégrer avant G1 ; aligner le paquet avec `backend/README.md` | A |
| Contrôle des secrets | Écart à ADR-001 résolu le 8 décembre 2026 | La [règle de `main`](https://github.com/MohamedMBG/Siyana/rules/27326749) impose `conventions` et `secret-scan`. | B |
| Droits incomplets | Actions sans rôle dans la matrice | Trancher avant G1, car l'API en dépend | A |
| Exigences closes sans scénario | Huit exigences sont prévues avant leur premier scénario | Prévoir le test automatisé et le scénario de recette dès la livraison de l'exigence | A + B |
| Argument hors ligne contesté | Odoo 20 et openMAINT documentent un mode hors ligne | Parler de preuve mesurée et non d'exclusivité | B |

## 6. Décisions D-01 à D-10

Ce tableau conserve les options examinées au cadrage. Le [registre des décisions](decisions.md) consigne les décisions acceptées (D-01, D-02, D-03, D-05, D-09 et D-10) et les échéances des décisions planifiées (D-04, D-06, D-07 et D-08).

| ID | Options | Recommandation | Qui décide |
|---|---|---|---|
| D-01 | A. Interruption motivée vers `Annule` ; B. interdire l'abandon ; C. état « interrompu » dédié | A : conserve temps et consommations sans nouvel état | A + B, encadrant |
| D-02 | A. Responsable à l'acceptation, heure déclarée modifiable avec motif ; B. heure déclarée sans validation | A : l'heure détermine l'arrêt et doit être auditée | A + B |
| D-03 | A. Rattacher l'échéance à l'OT ouvert ; B. créer un second OT ; C. ignorer l'échéance | A : pas de doublon et trace de chaque occurrence | A + B |
| D-04 | A. Stockage privé Android ; B. base chiffrée d'emblée | A ; B seulement si la PME l'exige, validé au sprint 2 | B, échéance G2 |
| D-05 | A. 7 jours hors ligne et 90 jours de journal ; B. fenêtre plus courte | A, à confirmer avec la durée réelle sans réseau | A + B |
| D-06 | Demander la politique de l'établissement | Poser la question à l'encadrant sans attendre | Encadrant |
| D-07 | A. Licence permissive (MIT, Apache-2.0) ; B. copyleft ; C. tous droits réservés. Visibilité publique ou privée | À choisir avant d'ajouter des dépendances ; le dépôt est aujourd'hui public | A + B |
| D-08 | A. Français seul ; B. français et arabe | A ; B par changement de périmètre | Encadrant |
| D-09 | A. Données fictives seules ; B. données réelles après vérification légale | A | A + B |
| D-10 | A. 1 600 px, 5 Mo, 5 photos ; B. limites plus basses | A, à mesurer sur l'appareil de test | B |

D-06 et D-08 exigent une réponse extérieure à l'équipe et sont les premières à demander.
