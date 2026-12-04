# Maquettes des parcours critiques

**Statut : projet, non validé.** Maquettes filaires de contenu, sans choix graphique, des parcours critiques du [planning](Planning_GMAO_PME_14_Semaines.md), section 13. Elles n'ajoutent aucune exigence. Les personnes, machines et quantités sont fictives. Les champs et libellés marqués par un ticket attendent la décision correspondante.

Règles communes (NFR-UX-01) : un état est toujours écrit en toutes lettres, jamais porté par la seule couleur ; sur mobile, l'action principale est en bas de l'écran, accessible à une main. Les rôles et sites filtrent les données côté serveur (SOC-02, NFR-SEC-01).

## 1. Mobile : technicien

### M1 — Connexion et préparation (SOC-01, SYN-01, MOB-01)

```text
+----------------------------------+
| Siyana                           |
| Identifiant  [ technicien.demo ] |
| Mot de passe [ ************    ] |
|                                  |
| Préparation de la tournée        |
| OT affectés            6         |
| Documents choisis      3  12 Mo  |
| Espace disponible      2,1 Go    |
| [======------] 4 / 6 OT          |
|                                  |
| [         Télécharger          ] |
+----------------------------------+
```

### M2 — Mes interventions (MOB-01, MOB-06, INT-05)

```text
+----------------------------------+
| Mes interventions     HORS LIGNE |
| Dernière synchro : 08 h 12       |
| 2 envois en attente              |
| Aujourd'hui | En cours | Attente |
|----------------------------------|
| OT-0142  Ensacheuse E-07         |
| Correctif - priorité haute       |
| État : En cours                  |
| Envoi : EN ATTENTE               |
|----------------------------------|
| OT-0145  Convoyeur C-02          |
| Préventif - échéance 14 h        |
| État : Planifié                  |
| Envoi : SYNCHRONISÉ              |
|----------------------------------|
| [ Scanner ]     [ Synchroniser ] |
+----------------------------------+
```

### M3 — Scan et recherche (MOB-02, EQ-03, R26)

```text
+----------------------------------+
| Scanner un équipement            |
|  +----------------------------+  |
|  |          (caméra)          |  |
|  +----------------------------+  |
| ou code : [ E-07         ] [OK]  |
|                                  |
| ! Équipement non téléchargé.     |
|   Connectez-vous pour l'obtenir. |
+----------------------------------+
```

La fiche ouverte montre caractéristiques, documents téléchargés et historique récent (EQ-01, EQ-04). Elle n'affiche pas un document qui n'a pas été téléchargé.

### M4 — Exécution de l'OT (INT-06, MOB-03, MOB-04, STK-04)

```text
+----------------------------------+
| OT-0142  Ensacheuse E-07         |
| État : En cours - BROUILLON LOCAL|
|----------------------------------|
| Checklist                  2 / 3 |
|  [x] Consignation faite          |
|  [x] Capteur nettoyé             |
|  [ ] Essai à vide                |
| Diagnostic [ capteur encrassé  ] |
| Actions    [ nettoyage, essai  ] |
| Temps      08 h 00 - 08 h 40     |
| Pièces     Capteur P-31 x 1      |
|            Statut : À VALIDER    |
| Photos     2 / 5                 |
|----------------------------------|
| [ Pièce absente ]                |
| [      Terminer localement     ] |
+----------------------------------+
"Terminé localement. Non transmis au serveur."
```

Le message apparaît après la validation de la transaction SQLite. « Terminé localement » n'est jamais affiché comme clôturé. La limite de photos suit D-10.

### M5 — Photos (MOB-04, SYN-06, R09, R19)

```text
+----------------------------------+
| Photos de l'OT-0142              |
| [photo 1]  ENVOYÉE               |
| [photo 2]  EN ATTENTE            |
| [photo 3]  ÉCHEC   [Réessayer]   |
|                                  |
| ! Espace insuffisant : la photo  |
|   n'a pas été enregistrée.       |
| [       Prendre une photo      ] |
+----------------------------------+
```

### M6 — Centre de synchronisation et conflits (MOB-05, MOB-06, SYN-02)

```text
+----------------------------------+
| Synchronisation                  |
| Dernière réussite : 08 h 12      |
| File : 3   En cours : 1          |
|----------------------------------|
| OT-0142 rapport     EN ATTENTE   |
| OT-0142 photo 2     EN ATTENTE   |
| OT-0139 rapport     À RÉSOUDRE > |
|----------------------------------|
| [         Synchroniser         ] |
+----------------------------------+

+----------------------------------+
| À résoudre : OT-0139             |
| Motif : version serveur plus     |
| récente. Saisie conservée.       |
|             Local     Serveur    |
| Diagnostic  usure     jeu axial  |
| État        Terminé   En cours   |
|                                  |
| [    Demander un arbitrage     ] |
+----------------------------------+
```

Pour un OT réaffecté, l'écran n'expose plus la fiche retirée ni la version serveur : il garde seulement la saisie locale et le motif (SYN-04). Le responsable arbitre (matrice des droits, ADR-011).

## 2. Web : opérateur, responsable et magasinier

### W1 — Saisie et suivi d'une DI (INT-01, INT-02)

```text
+----------------------------------------------------------------+
| Demandes d'intervention                       [ Nouvelle DI ]  |
|----------------------------------------------------------------|
| Équipement [ E-07 Ensacheuse v ]   Gravité [ Haute v ]         |
| Symptôme   [ Arrêt répété du tapis                           ] |
| Machine à l'arrêt ( ) non (x) oui, depuis [ 07 h 45 ]          |
| Photo      [ Choisir un fichier ]                              |
|                                               [ Soumettre ]    |
|----------------------------------------------------------------|
| DI-0088  E-07  Soumise                                         |
| DI-0085  C-02  Rejetée   Motif : doublon de DI-0084            |
+----------------------------------------------------------------+
```

Équipement, symptôme, gravité et présence d'un arrêt sont obligatoires, avec l'heure en cas d'arrêt ; la photo est facultative. L'opérateur voit l'état de ses DI, la décision, son auteur et son motif (ADR-010).

### W2 — Décision du responsable (INT-02, PAN-01)

```text
+----------------------------------------------------------------+
| DI-0088  E-07 Ensacheuse          Soumise le 30/11 à 07 h 52   |
| Symptôme : arrêt répété du tapis     Gravité déclarée : haute  |
| Début de panne déclaré : 07 h 45                               |
| Début retenu [ 07 h 45 ]  Motif si modifié [                 ] |
| Épisode  (x) nouveau   ( ) épisode ouvert EP-0031              |
| Motif de rejet [                                             ] |
|                              [ Rejeter ]   [ Accepter ]        |
+----------------------------------------------------------------+
```

Le responsable valide le début à l'acceptation de la DI ; une DI est liée à zéro ou un épisode, qui peut regrouper plusieurs DI d'un même arrêt (ADR-003).

### W3 — Planification et affectation (INT-03, INT-04)

```text
+----------------------------------------------------------------+
| OT-0142  Correctif  E-07       Origine : DI-0088  État Nouveau |
| Priorité [ Haute v ]  Échéance [ 30/11 12 h ]                  |
| Date prévue [ 30/11 08 h ]  Technicien [ Technicien A v ]      |
|                                               [ Planifier ]    |
|----------------------------------------------------------------|
| Agenda du 30/11 | 08 h        | 10 h        | 14 h             |
| Technicien A    | OT-0142     |             | OT-0145          |
| Technicien B    |             | OT-0140     |                  |
+----------------------------------------------------------------+
```

### W4 — Consommations à valider (STK-03, STK-04)

```text
+----------------------------------------------------------------+
| Stock > Consommations à traiter                                |
|----------------------------------------------------------------|
| OT       Pièce           Qté  Solde  Statut                    |
| OT-0142  P-31 Capteur     1     4    À VALIDER   [ Valider ]   |
| OT-0139  P-12 Courroie    2     1    À ARBITRER  Voir l'écart  |
+----------------------------------------------------------------+
```

Une sortie destinée à l'OT passe par la validation de la consommation déclarée ; une quantité remise différente passe à arbitrer (ADR-008).

### W5 — Vérification et clôture (INT-07, INT-08)

```text
+----------------------------------------------------------------+
| OT-0142  E-07          État : Terminé     Remise en service    |
|                                           08 h 45 (validée)    |
| Rapport : diagnostic, actions, checklist 3 / 3, temps 0 h 40   |
| Historique : Nouveau > Planifié > En cours > Terminé           |
|----------------------------------------------------------------|
| Conditions de clôture                                          |
|  OK       Rapport soumis                                       |
|  BLOQUANT 1 consommation à valider                             |
|  BLOQUANT 1 pièce jointe obligatoire en attente                |
|           [ Dispenser avec motif ]                             |
|----------------------------------------------------------------|
| Motif de retour [                   ] [ Renvoyer en cours ]    |
|                                 [ Clôturer ] (indisponible)    |
+----------------------------------------------------------------+
```

Le bouton reflète le refus du serveur, il ne le remplace pas (R27). Le planning accorde la dispense motivée au responsable (section 9.8), comme l'inscrit la matrice des droits ([ADR-011](decisions.md)).

## 3. États des écrans critiques

| État | Mobile | Web |
|---|---|---|
| Vide | « Aucun OT téléchargé » et action Synchroniser | « Aucune demande » avec les filtres actifs |
| Chargement | Progression chiffrée, contenu local toujours lisible | Indicateur et libellé |
| Hors ligne | Bandeau HORS LIGNE, saisie possible | « Connexion perdue », envoi indisponible |
| Erreur serveur | Brouillon conservé, nouvelle tentative | Message et code stable, saisie conservée |
| Accès refusé | Envoi suspendu, brouillon conservé | Page d'accès refusé sans détail de l'objet |
| Caméra refusée | Saisie du code proposée | Sans objet |
| Espace insuffisant | Échec explicite, aucune fausse confirmation | Sans objet |
| Données insuffisantes | Sans objet | Libellé « données insuffisantes », jamais zéro |

## 4. Couverture

Les autres écrans de la section 13 du planning (tableau de bord, parc et fiche web, plans préventifs, demandes d'achat, administration) ne font pas partie du parcours correctif critique et ne sont pas maquettés ici. La mise en page et l'accessibilité réelles seront vérifiées sur les écrans développés (R41).
