# Cahier des charges — Siyana

| Élément | Valeur |
|---|---|
| Version | 0.1 |
| Statut | **Projet, non validé.** La base provisoire reste le [planning](Planning_GMAO_PME_14_Semaines.md), sections 5 et 6, jusqu'à l'étiquette `cdc-v1.0` (porte G1) |
| Origine | Reprise du planning 2.0 du 14 novembre 2026, sections 1 à 4 |
| Relecture | Développeurs A et B, puis encadrant : non réalisée |

La section 3 reprend le texte du planning. Cette version couvre les sections 1 à 6 ; les exigences et les règles métier applicables restent celles du planning.

## 1. Problème et objectif

Dans de nombreuses PME industrielles, la maintenance repose sur des fiches papier, des échanges informels et des fichiers Excel. Pannes, interventions et pièces consommées deviennent difficiles à retrouver et à exploiter.

Siyana doit permettre à une PME de connaître ses équipements, organiser sa maintenance corrective et préventive, suivre ses pièces, conserver les rapports des techniciens et calculer des indicateurs fiables. Un technicien doit pouvoir réaliser une intervention dans une zone sans réseau, fermer puis rouvrir son application, et transmettre ses données lorsqu'une connexion redevient disponible.

## 2. Périmètre

| Module | Réponse prévue | Preuve attendue |
|---|---|---|
| Équipements | Sites, lignes, machines, documents, QR, historique | Création d'une machine et consultation par QR |
| Interventions | DI, validation, OT, affectation, statuts, rapport, clôture | Parcours correctif complet |
| Préventif | Plans calendrier et compteur, checklist, génération automatique | Une échéance génère un seul OT |
| Stock | Articles, mouvements, consommations, seuils, demandes d'achat | Consommation, rupture et réapprovisionnement |
| Mobile | SQLite, lecture et écriture hors ligne, photos, synchronisation | Démonstration en mode avion et après redémarrage |
| Pilotage | MTBF, MTTR, disponibilités, coûts, exports et rapport imprimable | Comparaison avec un jeu de calcul connu |
| IA | Option A : détection d'anomalies dans les historiques | Score, facteurs observés, évaluation et limites |
| Qualité | Git, revues, tests, Docker et CI | Reconstruction depuis un dépôt propre |
| Livrables académiques | Étude de l'existant, CDC, UML, MCD, BPMN, rapport et soutenance | Dossier final versionné |

**Cadre retenu :** une PME, plusieurs sites possibles, un magasin par site ; application Android ; interface française ; coûts en MAD.

**Exclusions (extensions après le PFA) :** notifications FCM, Metabase, iOS, fournisseurs et bons de commande complets, facturation, gestion de plusieurs entreprises clientes, IoT en temps réel et prédiction probabiliste de panne.

### Scénario de réussite

1. Un opérateur signale une panne sur une machine.
2. Le responsable valide la demande, crée un OT et l'affecte.
3. Le technicien synchronise ses tâches avant d'entrer dans l'atelier.
4. En mode avion, il scanne le QR code, consulte la fiche locale, réalise sa checklist, saisit son diagnostic, ses temps, les pièces utilisées et des photos.
5. Il ferme puis relance l'application : son travail est toujours présent.
6. Il retrouve le réseau et synchronise. Les nouvelles tentatives n'engendrent aucun doublon.
7. Le magasinier traite les consommations. Le responsable vérifie et clôture l'OT.
8. L'historique, les coûts et les indicateurs reflètent les données validées. Une anomalie simulée apparaît dans le tableau de bord.

## 3. Acteurs et droits

| Fonction | Administrateur | Responsable maintenance | Technicien | Opérateur | Magasinier | Direction |
|---|---|---|---|---|---|---|
| Gérer comptes, rôles et sites | Oui | Non | Non | Non | Non | Non |
| Gérer fiches équipements | Configuration | Oui | Lecture autorisée | Lecture minimale | Lecture | Lecture |
| Créer une DI | Selon rôle cumulé | Oui | Oui | Oui | Selon rôle cumulé | Non |
| Valider/rejeter une DI | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Planifier et affecter un OT | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Saisir rapport et exécution | Selon rôle cumulé | Révision contrôlée | OT affectés | Non | Non | Non |
| Valider mouvements de stock | Selon rôle cumulé | Lecture/arbitrage | Déclarer utilisation | Non | Oui | Lecture |
| Clôturer un OT | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Consulter indicateurs et coûts | Selon rôle cumulé | Oui | Historique autorisé | Non | Vue stock | Oui |

Le rôle administrateur technique n'accorde pas automatiquement les droits métier. Pour une petite équipe, un utilisateur peut cumuler des rôles explicitement attribués. Toutes les autorisations sont contrôlées dans l'API, y compris sur les téléchargements et les endpoints de synchronisation. Les droits sont aussi limités aux sites autorisés.

## 4. Vocabulaire

| Terme | Définition retenue |
|---|---|
| DI | Demande d'intervention : signalement d'un problème sur un équipement, soumis à décision |
| OT | Ordre de travail pour une intervention corrective ou préventive, créé à l'état `Nouveau` |
| Épisode de panne | Défaillance comptée une seule fois, distincte des OT qui la traitent |
| Arrêt | Intervalle pendant lequel la machine ne produit pas ; indépendant de la priorité de la DI |
| Remise en service | Événement validé qui met fin à l'arrêt, distinct de la clôture de l'OT |
| Réparation active | Sessions techniques sur la machine, non multipliées par le nombre de techniciens |
| Temps humain | Durée de travail par technicien, base du coût de main-d'œuvre |
| Clôture | Décision administrative du responsable après vérification du rapport |
| Compteur | Valeur cumulative d'heures ou de cycles relevée sur un équipement |
| Occurrence préventive | Échéance unique d'un plan, par date ou par seuil |
| Mouvement de stock | Entrée, sortie, retour ou ajustement validé, jamais effacé |
| Consommation | Pièce déclarée sur un OT, à valider par le magasinier |
| Opération | Commande envoyée par le mobile, identifiée une seule fois et rejouable sans double effet |

## 5. Hypothèses de terrain

Aucun entretien réel n'est documenté. Conformément au planning (section 3), le cadrage s'appuie sur une **entreprise fictive** : une PME de conditionnement dont la maintenance est coordonnée par un cahier de quart, des appels et des fichiers Excel. Ces hypothèses sont à confirmer par un entretien ou par l'encadrant ; elles ne constituent pas une preuve de terrain.

## 6. Processus existant (fictif)

```mermaid
flowchart LR
    A["Opérateur : constate l'arrêt"] --> B["Cahier de quart et appel"]
    B --> C["Responsable : priorise et appelle un technicien"]
    C --> D["Technicien : diagnostique"]
    D -->|"pièce nécessaire"| E["Magasinier : remet la pièce, note sur Excel"]
    E --> F["Technicien : répare et essaie"]
    D -->|"sans pièce"| F
    F --> G["Production : confirme la reprise"]
    G --> H["Technicien : recopie ses notes plus tard"]
    H --> I["Responsable : classe le compte rendu"]
```

Difficultés supposées : signalement redit plusieurs fois, historique dispersé, notes recopiées, stock mis à jour en retard, heure de reprise confondue avec celle du compte rendu.
