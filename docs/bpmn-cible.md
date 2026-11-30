# BPMN cible : parcours correctif

**Statut : projet, non validé.** Ce modèle précise le logigramme du [dossier de cadrage](cadrage.md), section 2, avec les types d'éléments BPMN 2.0. Il n'ajoute aucune règle : les exigences restent celles du [planning](Planning_GMAO_PME_14_Semaines.md), sections 5 et 6. Les points soumis à décision sont signalés.

Le diagramme est écrit en Mermaid, qui ne possède pas les symboles BPMN. Le type BPMN de chaque élément est donc donné par son préfixe et par la table de la section 2. Les couloirs sont les rôles ; la piscine unique est l'entreprise fictive. Toutes les tâches du serveur appliquent les droits et les états côté API.

## 1. Diagramme

```mermaid
flowchart TB
    subgraph L1["Opérateur"]
        E1(("E1 Panne constatée"))
        T1["T1 Soumettre la DI"]
        T3["T3 Consulter le motif"]
        E2((("E2 DI rejetée")))
    end
    subgraph L2["Responsable"]
        T2["T2 Étudier la DI"]
        G1{"G1 XOR : DI acceptée ?"}
        T4["T4 Valider le début de panne"]
        T5["T5 Créer, dater et affecter l'OT"]
        T12["T12 Arbitrer l'envoi refusé"]
        T13["T13 Vérifier le rapport"]
        G7{"G7 XOR : rapport approuvé ?"}
        T15["T15 Arbitrer l'écart de stock"]
        G9{"G9 AND : jonction"}
        G10{"G10 XOR : pièces jointes obligatoires reçues ou dispensées ?"}
        T16["T16 Obtenir ou dispenser la pièce jointe"]
        T17["T17 Clôturer l'OT"]
        E3((("E3 OT clôturé")))
        E4((("E4 OT annulé, travaux conservés")))
    end
    subgraph L3["Technicien"]
        T6["T6 Télécharger la tournée (réseau requis)"]
        T7["T7 Démarrer et exécuter, avec ou sans réseau"]
        G2{"G2 XOR : blocage ?"}
        I1(["I1 Attente de pièce"])
        G3{"G3 XOR : suite décidée ?"}
        T8["T8 Terminer localement"]
        I2(["I2 Réseau retrouvé"])
        T9["T9 Synchroniser (réseau requis)"]
    end
    subgraph L4["Siyana"]
        T10["T10 Contrôler droits, version et idempotence"]
        G4{"G4 XOR : rapport accepté ?"}
        G5{"G5 AND : séparation"}
    end
    subgraph L5["Magasinier"]
        G6{"G6 XOR : consommation à traiter ?"}
        T14["T14 Valider la consommation"]
        G8{"G8 XOR : stock suffisant ?"}
    end

    E1 --> T1 --> T2 --> G1
    G1 -->|non| T3 --> E2
    G1 -->|"oui, avec arrêt"| T4 --> T5
    G1 -->|"oui, sans arrêt"| T5
    T5 --> T6 --> T7 --> G2
    G2 -->|"pièce absente"| I1 --> G3
    G3 -->|reprise| T7
    G3 -->|"interruption du responsable"| E4
    G2 -->|"abandon décidé par le responsable"| E4
    G2 -->|non| T8 --> I2 --> T9 --> T10 --> G4
    G4 -->|"non, brouillon conservé"| T12 --> T9
    G4 -->|oui| G5
    G5 --> T13 --> G7
    G7 -->|"non, retour motivé"| T7
    G7 -->|oui| G9
    G5 --> G6
    G6 -->|oui| T14 --> G8
    G8 -->|"oui, mouvement validé"| G6
    G8 -->|non| T15 --> G6
    G6 -->|non| G9
    G9 --> G10
    G10 -->|non| T16 --> G10
    G10 -->|oui| T17 --> E3
```

Un retour motivé (G7) ramène le rapport à T7. La branche stock est réévaluée à la synchronisation suivante ; G9 attend l'approbation de la dernière version du rapport et l'absence de consommation à valider ou à arbitrer. Le passage par `AttentePiece` et l'interruption sont des transitions contrôlées par le serveur (INT-05) : hors ligne, la déclaration reste locale jusqu'à T9.

Le planning ne précise pas le traitement d'une consommation encore à valider quand un OT est interrompu (E4) ; ce point est à trancher avec D-01 ([#110](https://github.com/MohamedMBG/Siyana/issues/110)).

## 2. Éléments

| Élément | Type BPMN 2.0 | Exigences | Scénarios |
|---|---|---|---|
| E1 | Événement de début | INT-01 | R01 |
| T1, T3 | Tâche utilisateur | INT-01, INT-02 | R01 |
| T2, G1 | Tâche utilisateur, passerelle exclusive | INT-02 | R01 |
| T4 | Tâche utilisateur | PAN-01, D-02, [#116](https://github.com/MohamedMBG/Siyana/issues/116) | R33 |
| T5 | Tâche utilisateur | INT-03, INT-04 | R02 |
| T6 | Tâche utilisateur | SYN-01, MOB-01 | R02, R40 |
| T7, T8 | Tâche utilisateur | INT-05, INT-06, MOB-02 à MOB-04 | R04, R19, R26 |
| G2, I1, G3 | Passerelle exclusive, événement intermédiaire, passerelle exclusive | INT-05, état `AttentePiece`, [#101](https://github.com/MohamedMBG/Siyana/issues/101) | R03 |
| I2, T9 | Événement intermédiaire, tâche utilisateur | MOB-05, SYN-06 | R05, R09, R12 |
| T10, G4 | Tâche de service, passerelle exclusive | SYN-02, NFR-SEC-01 | R05 à R07, R32 |
| T12 | Tâche utilisateur | SYN-04, MOB-06, [#111](https://github.com/MohamedMBG/Siyana/issues/111) | R07, R10 |
| G5, G9 | Passerelle parallèle | INT-07 | R27 |
| T13, G7 | Tâche utilisateur, passerelle exclusive | INT-07, INT-08 | R27, R28 |
| G6, T14, G8 | Passerelle exclusive, tâche utilisateur, passerelle exclusive | STK-03, STK-04, [#100](https://github.com/MohamedMBG/Siyana/issues/100) | R08, R36 |
| T15 | Tâche utilisateur | STK-04 | R08, R27 |
| G10, T16, T17 | Passerelle exclusive, tâches utilisateur | INT-07, SYN-06 | R27 |
| E2, E3 | Événement de fin | INT-02, INT-07 | R01, R27 |
| E4 | Événement de fin | INT-05, D-01, [#110](https://github.com/MohamedMBG/Siyana/issues/110) | R03 |

## 3. Hors du flux principal

| Processus | Déclencheur | Déroulement | Exigences |
|---|---|---|---|
| Remise en service | Machine de nouveau disponible | Événement enregistré à tout moment après T4, avant ou sans clôture ; il arrête l'intervalle d'arrêt. Le rôle est à confirmer (#111) | PAN-02, R33 |
| Annulation avant exécution | Décision du responsable | De `Nouveau` ou `Planifie` vers `Annule`, avec motif | INT-05, R03 |
| Préventif | Échéance ou seuil | Siyana crée l'occurrence et l'OT sans doublon, puis le flux reprend à T5 pour dater et affecter | PRE-01 à PRE-04, R15, R35 |
| Réapprovisionnement | Seuil de stock | Alerte, puis demande en brouillon, soumise, approuvée ou rejetée, traitée | STK-05, R24 |
