# Étude de l'existant : benchmark et premiers parcours

**Statut : document de travail du sprint 1, à relire.** Il prépare le CDC et ne crée, ne modifie ni ne retire aucune exigence. La base provisoire reste le [planning](Planning_GMAO_PME_14_Semaines.md), sections 5 et 6.

**Tickets :** #5 (benchmark, premiers parcours) ; questions liées #100, #101 et #102.

## 1. Méthode et limites

Le benchmark compare Odoo Maintenance et openMAINT, comme prévu en section 3 du planning.

- **Sources.** Documentation officielle, page ou brochure de l'éditeur et code source public, consultés le 28 novembre 2026 et listés en section 5. Chaque constat renvoie à sa source `[O..]` ou `[M..]`.
- **Nature des sources.** Les pages d'openMAINT sont surtout commerciales et la brochure [M3] date de 2017. Elles décrivent une intention de l'éditeur, pas un comportement vérifié.
- **Aucune prise en main.** Aucune des deux solutions n'a été installée ni essayée. Le benchmark ne contient donc ni mesure, ni capture, ni jugement d'ergonomie.
- **Lecture de « non décrit ».** La fonction n'apparaît pas dans les sources consultées. Cela ne prouve pas son absence du produit, d'un module complémentaire ou d'une édition payante.
- **Terrain.** Le [CDC](cdc.md) décrit la PME industrielle fictive de référence. Les hypothèses du scénario restent distinctes des résultats de l’étude documentaire. La dispense d’entretien est soumise à l’acceptation de l’encadrant (#4).

### BPMN de l’existant supposé

Ce modèle reprend le scénario fictif de la section 6 du [CDC](cdc.md). La piscine représente la PME de conditionnement. Chaque couloir indique qui exécute la tâche. Les cercles marquent les événements de début et de fin, les losanges le choix exclusif du passage au magasin et la réunion des deux chemins.

```mermaid
flowchart TB
    subgraph production["Production"]
        debut(("Arrêt constaté")) --> signaler["Opérateur : noter l’arrêt au cahier de quart et appeler"]
        reprise["Confirmer la remise en service"]
    end
    subgraph maintenance["Responsable maintenance"]
        affecter["Fixer la priorité et appeler le technicien"]
        classer["Classer le compte rendu"] --> finProjet(("Compte rendu classé"))
    end
    subgraph intervention["Technicien"]
        diagnostic["Diagnostiquer"] --> besoin{"Pièce nécessaire ?"}
        jonction{"×"} --> reparer["Réparer et essayer"]
        notes["Retranscrire les notes"]
    end
    subgraph magasin["Magasinier"]
        remettre["Remettre la pièce et noter la sortie sur le tableur"]
    end
    signaler --> affecter --> diagnostic
    besoin -->|Oui| remettre --> jonction
    besoin -->|Non| jonction
    reparer --> reprise --> notes --> classer
```

Dans ce scénario, l’heure de reprise et l’heure de transcription peuvent différer. Le questionnaire permet de vérifier qui consigne chacune et sur quel support. Aucun délai de ressaisie, écart de stock ou temps d’arrêt n’a été mesuré en atelier.

## 2. Comparaison

| Critère | Odoo Maintenance (19.0) | openMAINT | Conséquence pour Siyana |
|---|---|---|---|
| Équipements | Fiche avec catégorie, modèle, série, équipe, technicien, emplacement ; rattachement à un poste de travail [O1] [O2] | Inventaire des actifs, sites, installations et documents ; géoréférencement et BIM [M2] [M3] | EQ-01, EQ-02 et EQ-04 couvrent le besoin ; GIS et BIM sont hors périmètre |
| Signalement | La demande de maintenance porte elle-même type, équipe, responsable, date, durée et étape [O3] | Signalement, qualification, approbation, puis un ou plusieurs ordres de travail ; portail de signalement sous licence non libre [M1] [M2] | La séparation DI et OT (INT-01 à INT-03) est confirmée par openMAINT |
| États | Étapes modifiables par glisser-déposer, dont « Repaired » et « Scrap » [O3] | Processus guidé avec approbation et contrôle comptable final [M1] | INT-05 et INT-07 exigent des transitions contrôlées par le serveur |
| Plusieurs OT pour une panne | Non décrit | Plusieurs ordres pour une même maintenance corrective complexe [M1] | PAN-01 : plusieurs OT, un seul épisode de panne |
| Checklist | Modèle de feuille de travail si l'option est activée ; consignes en PDF, texte ou diaporama [O3] | Checklists du plan, résultats enregistrés pendant l'exécution [M1] | INT-06 et PRE-01 |
| Préventif calendrier | La demande suivante est créée au passage de la précédente à une étape terminée ; l'échéance est calculée à partir de la date planifiée [O5] | Calendrier et ordres générés automatiquement à intervalle configurable, d'après le manuel de maintenance [M1] [M2] | PRE-01 et PRE-04 : échéance ancrée, génération par job idempotent, indépendante de la clôture précédente |
| Préventif compteur | Non décrit | Maintenance sur compteur annoncée [M3] | PRE-02 et PRE-03 |
| Stock | Module complémentaire : accès aux numéros de série depuis l'équipement [O6] ; consommation de pièces sur une demande non décrite | Pièces prélevées enregistrées, disponibilité mise à jour automatiquement, rapport des mouvements [M1] [M4] | STK-03 et STK-04 : une déclaration hors ligne ne modifie pas le stock avant validation |
| Indicateurs | MTBF, MTTR, dernière panne et prochaine panne estimée, en jours [O2] | Temps d'exécution par catégorie, priorité et équipe, retards, coûts par site et activité [M1] | PIL-01 à PIL-03 ; voir section 3.2 |
| Mobile | Le mode hors ligne documenté est une fonction générale, non spécifique à la maintenance [O4] [O7] | Application Android, iOS et iPadOS : photo, lecture d'étiquette, travail sans réseau [M5] | MOB-01 à MOB-07 ; voir section 3.1 |
| Licence | Module `maintenance` sous LGPL-3 [O5] | AGPL-3 pour l'application ; application mobile non libre, liée à un abonnement [M3] [M5] | Aucun code repris ; la licence du projet reste ouverte (D-07) |

## 3. Enseignements

### 3.1 Le hors ligne existe ailleurs : il ne suffit pas à distinguer Siyana

| Point | Odoo 19.0 [O4] | Odoo 20.0 [O7] | openMAINT (application CMDBuild, extension Mobile Offline) [M5] [M6] | Règle provisoire de Siyana |
|---|---|---|---|---|
| Consultation sans réseau | Vues et fiches déjà ouvertes en ligne | Vues et fiches déjà ouvertes, recherches déjà faites | Ressources incluses dans le jeu de données téléchargé | Tournée affectée téléchargée explicitement (MOB-01) |
| Écriture sans réseau | Non : lecture seule | Modification des fiches déjà ouvertes ; création si un enregistrement du même type a déjà été créé en ligne | Classes et champs autorisés en écriture dans le jeu de données ; processus et vues en lecture seule | OT affecté en cache, rapport complet (MOB-04) |
| Photos sans réseau | Lecture seule | Consultation, ni ajout ni suppression | Pièces jointes indisponibles en mode hors ligne, y compris les photos | Copie locale durable puis envoi différé (MOB-04, SYN-06) |
| Retour du réseau | Sans objet | File locale synchronisée automatiquement | Modifications revues par l'administrateur avant application | Résultat par commande, conflits visibles (SYN-02, MOB-06) |
| Limite annoncée | 2 Go, données locales effacées par un rechargement forcé | Mêmes limites ; prévu pour de courtes interruptions | Abonnement requis | 7 jours hors ligne (D-05, [ADR-005](decisions.md#adr-005--fenêtre-hors-ligne-et-rétention-du-journal-d-05)) |

Le rapport et la soutenance ne doivent donc pas affirmer que les solutions existantes n'ont pas de mode hors ligne. La formulation défendable est la suivante : Siyana vise un parcours technicien complet sans réseau, photos comprises, avec une reprise sans doublon et des conflits explicites, et le prouve par les scénarios R04 à R14. Cette preuve reste à produire.

### 3.2 Un indicateur automatique n'est juste que si ses événements le sont

Dans le code du module Odoo 19.0 [O5], pour les demandes correctives terminées d'un équipement :

- le MTTR est la moyenne du nombre entier de jours entre la date de demande et la date de clôture ;
- le MTBF est le nombre de jours calendaires entre la date de mise en service et la dernière panne, divisé par le nombre de demandes ;
- la dernière panne est datée par la demande la plus récente.

Le calcul ne sépare donc pas attente, réparation active et clôture administrative, et ne retranche pas les périodes sans production. Deux demandes pour un même arrêt comptent deux fois.

**Illustration fictive.** Une panne débute à 07 h 45, la machine repart à 08 h 45 et la demande est clôturée le lendemain. Avec ce calcul, fondé sur des dates sans heure, la réparation vaut 1 jour alors que l'arrêt a duré 1 heure.

Ce constat appuie les règles déjà proposées : épisode distinct des OT (PAN-01), remise en service distincte de la clôture (PAN-02), calendrier de production (PAN-03), sessions de réparation (PAN-04) et affichage « données insuffisantes » ou « non estimable » plutôt qu'un zéro (section 10 du planning).

### 3.3 Préventif : ne pas faire dépendre une échéance de la clôture précédente

Lorsque la prochaine occurrence est créée à la clôture de la précédente, un OT oublié suspend la série. Une clé unique `(plan_id, due_date)`, un job rejouable et un rattrapage explicite évitent ce cas. Si un OT du plan est encore ouvert, l'échéance lui est rattachée (D-03, [ADR-004](decisions.md#adr-004--échéance-préventive-avec-un-ot-du-plan-déjà-ouvert-d-03)).

### 3.4 Stock : la mise à jour automatique ne résout pas la double trace

openMAINT annonce une disponibilité mise à jour par les pièces prélevées. Les sources ne précisent pas comment une sortie magasin et une déclaration saisie hors ligne pour la même pièce sont rapprochées. Pour Siyana, la validation de la consommation produit un seul mouvement lié à la sortie destinée à l'OT (#100, [ADR-008](decisions.md#adr-008--rapprochement-dune-sortie-magasin-et-dune-déclaration-100)).

### 3.5 Ce que le benchmark ne justifie pas

GIS, BIM, gestion de baux, énergie, achats complets, portail public et déclenchement par capteurs existent dans les solutions étudiées. Ils ne sont pas dans le backlog et leur présence ailleurs n'est pas un motif d'ajout.

## 4. Premiers parcours utilisateurs

Ces parcours mettent en ordre les exigences existantes pour préparer les cas d'utilisation et les maquettes (ticket #7). Ils sont fictifs et à confirmer avec les rôles concernés.

### Vue d'ensemble

```mermaid
flowchart LR
    A["Opérateur : DI"] --> B{"Responsable : décision"}
    B -->|"rejetée, motif"| R["Décision visible par l'opérateur"]
    B -->|"acceptée"| C["Responsable : OT planifié et affecté"]
    C --> D["Technicien : téléchargement en ligne"]
    D --> E["Technicien : exécution, avec ou sans réseau"]
    E --> F["Synchronisation"]
    F -->|"conflit ou refus"| G["Responsable : arbitrage"]
    G -->|"après résolution"| F
    F --> S{"Toutes les validations de stock sont traitées ?"}
    S -->|"non"| H["Magasinier : validation des consommations"]
    H -->|"stock suffisant"| S
    H -->|"stock insuffisant"| A2["Responsable : arbitrage de l'écart"]
    A2 -->|"après régularisation"| S
    F -->|"rapport accepté"| I["Responsable : vérification"]
    I -->|"retour motivé"| E
    I -->|"approuvé"| K{"Rapport approuvé ET stock sans blocage ET pièces jointes obligatoires reçues ou dispensées ?"}
    S -->|"oui ou sans consommation"| K
    K -->|"oui"| J["OT clôturé"]
    K -->|"non"| W["Attendre la résolution des blocages"]
    W -->|"après résolution"| K
```

La remise en service n'est pas une étape de cette chaîne : elle est enregistrée à part, avant ou sans clôture (PAN-02). Le retour motivé du responsable remet l'OT en cours (INT-08).

Le responsable approuve le rapport et attend la résolution des blocages de stock et la réception de toutes les pièces jointes obligatoires avant de clôturer. Il peut accorder une dispense motivée pour une pièce jointe manquante (INT-07, R27).

### P1 — Opérateur : signaler et suivre

| Étape | Exigences |
|---|---|
| Choisir l'équipement, décrire le symptôme et la gravité, indiquer s'il y a un arrêt et préciser son heure le cas échéant. Ajouter une photo au besoin | INT-01 |
| Retrouver l'état de ses demandes, la décision, son auteur et son motif | INT-01, INT-02 |

**Cas à traiter :** demande rejetée (R01) ; machine sans arrêt mais critique, l'arrêt étant déclaré séparément de la priorité. La création d'une DI se fait en ligne (#102, [ADR-010](decisions.md#adr-010--champs-et-suivi-dune-di-102)). Le canal d'urgence du site ne dépend pas de l'application.

### P2 — Responsable : décider, planifier, clôturer

| Étape | Exigences |
|---|---|
| Accepter ou rejeter la DI avec motif ; valider le début de panne (D-02) | INT-02, PAN-01 |
| Créer l'OT, fixer priorité et échéance, dater et affecter ; rattacher à un épisode existant si c'est la même panne | INT-03, INT-04, PAN-01 |
| Suivre les états et les blocages | INT-05, PIL-03 |
| Arbitrer un brouillon isolé ou un conflit | SYN-04, MOB-06 |
| Vérifier rapport, temps, consommations et pièces jointes, puis clôturer ou renvoyer | INT-07, INT-08 |

**Cas à traiter :** transition interdite (R03), clôture bloquée par une consommation à arbitrer (R27), réouverture (R28). Le technicien note l'attente d'un créneau de production dans le rapport, sans changement d'état de l'OT ni ouverture d'une session de réparation active (#101, [ADR-009](decisions.md#adr-009--attente-dun-créneau-de-production-101)).

### P3 — Technicien : intervenir sans réseau

| Étape | Réseau | Exigences |
|---|---|---|
| Se connecter et télécharger la tournée | Requis | SOC-01, SYN-01, MOB-01 |
| Scanner le QR ou chercher par code | Non requis | MOB-02, EQ-03 |
| Consulter la fiche et les documents choisis | Non requis | EQ-04 |
| Démarrer, remplir checklist, diagnostic, actions et temps | Non requis | INT-06, MOB-03, MOB-04 |
| Déclarer les pièces, prendre des photos | Non requis | STK-04, MOB-04 |
| Terminer localement, fermer et rouvrir l'application | Non requis | MOB-03 |
| Synchroniser, distinguer local, en attente, synchronisé et à résoudre | Requis | MOB-05, MOB-06, SYN-02, SYN-06 |

**Cas à traiter :** code non téléchargé (R26), fermeture forcée (R04), réponse perdue (R05), conflit de version (R07), coupure pendant l'envoi d'une photo (R09), OT réaffecté (R10), espace insuffisant (R19). « Terminé localement » n'est jamais affiché comme clôturé.

### P4 — Magasinier : valider et réapprovisionner

| Étape | Exigences |
|---|---|
| Enregistrer entrée, sortie, retour ou ajustement motivé | STK-02 |
| Valider une consommation si le stock le permet ; sinon la laisser à arbitrer | STK-03, STK-04 |
| Corriger par contre-mouvement | STK-06 |
| Traiter l'alerte de seuil et préparer une demande d'achat | STK-05 |

**Cas à traiter :** dernière pièce demandée deux fois (R08), unité incompatible (R36), quantité remise différente de la déclaration et soumise à arbitrage (#100, R08 et R27).

### P5 — Direction et administrateur

La direction consulte indicateurs et coûts avec période, périmètre et données insuffisantes visibles (PIL-01 à PIL-04, IA-02). L'administrateur gère comptes, rôles, sites et appareils (SOC-01 à SOC-03, SOC-06, SOC-07), sans droit métier automatique.

## 5. Sources

Consultées le 28 novembre 2026, sauf [M6] consultée le 29 novembre 2026. La documentation Odoo a été lue dans son dépôt public (branche `19.0` ou `20.0`), dont les pages ci-dessous sont issues.

| Réf. | Source |
|---|---|
| O1 | [Odoo 19.0, Add new equipment](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/maintenance/add_new_equipment.html) |
| O2 | [Odoo 19.0, Maintenance setup](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/maintenance/maintenance_setup.html) |
| O3 | [Odoo 19.0, Maintenance requests](https://www.odoo.com/documentation/19.0/applications/inventory_and_mrp/maintenance/maintenance_requests.html) |
| O4 | [Odoo 19.0, Offline mode](https://www.odoo.com/documentation/19.0/applications/general/offline_mode.html) |
| O5 | Code du module `maintenance`, branche 19.0 : [modèle](https://github.com/odoo/odoo/blob/19.0/addons/maintenance/models/maintenance.py) et [manifeste](https://github.com/odoo/odoo/blob/19.0/addons/maintenance/__manifest__.py) |
| O6 | Code du module `stock_maintenance`, branche 19.0 : [manifeste](https://github.com/odoo/odoo/blob/19.0/addons/stock_maintenance/__manifest__.py) |
| O7 | [Odoo 20.0, Offline mode](https://www.odoo.com/documentation/20.0/applications/general/offline_mode.html) |
| M1 | [openMAINT, Facility Maintenance](https://www.openmaint.org/en/product/modules/facility-maintenance) |
| M2 | [CMDBuild, openMAINT for Facility Management](https://docs.cmdbuild.org/docs/overview/vertical-solutions/openmaint) |
| M3 | [openMAINT, brochure](https://www.openmaint.org/en/resources/brochure) (PDF créé en mars 2017) |
| M4 | [openMAINT, Logistic Management](https://www.openmaint.org/en/product/modules/logistic-management) |
| M5 | [CMDBuild, Mobile App](https://www.cmdbuild.org/en/project/features/mobile-app) |
| M6 | [CMDBuild 4.3, manuel de l'extension Mobile Offline](https://docs.cmdbuild.org/docs/plugins/generic/mobile-offline/usage-manual) |

## 6. Suites

| Suite | Ticket |
|---|---|
| Obtenir la décision de l’encadrant sur la dispense d’entretien | #4 |
| Essayer une démo des deux solutions si elle est accessible, et corriger ce document en conséquence | #5 |
| Obtenir la décision de l’encadrant sur la dispense de diffusion du questionnaire | #5 |

Les [maquettes](maquettes.md) et le [BPMN cible](bpmn-cible.md) détaillent les parcours du ticket #7.
