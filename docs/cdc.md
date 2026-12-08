# Cahier des charges — Siyana

| Élément | Valeur |
|---|---|
| Version | 1.0 |
| Statut | **Validé par l’encadrant.** La référence contractuelle est le [CDC étiqueté `cdc-v1.0`](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md), révision `815628c`. |
| Origine | Reprise du planning 2.0 du 14 novembre 2026, sections 2 à 6, 7 (volumétrie), 9, 10, 15 (performance) et 16 (sécurité) |
| Relecture | Les développeurs A et B ont accepté les décisions du registre le 4 décembre 2026. Le 8 décembre 2026, l’équipe a confirmé la validation de cette révision par l’encadrant. |

Les sections 3 et 7 à 12 reprennent le texte du planning ; seuls les titres et les renvois de section changent. Aucune règle n'y est ajoutée. Les manques et contradictions relevés pendant la reprise sont listés en section 14, avec l'ADR qui les tranche.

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

**Exclusions (extensions après le PFA) :** notifications FCM, Metabase, iOS, fournisseurs et bons de commande complets, facturation, gestion de plusieurs entreprises clientes, IoT en temps réel, prédiction probabiliste de panne et intégration avec les logiciels existants de l'entreprise (clés d'API pour les appels de logiciels tiers, import CSV des données de référence).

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
| Gérer les plans préventifs (créer, modifier, désactiver) | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Saisir un relevé de compteur | Selon rôle cumulé | Oui | Équipements de ses OT affectés | Non | Non | Non |
| Autoriser une correction de compteur | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Consulter échéances et retards préventifs | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Préparer, soumettre et traiter une demande d'achat | Selon rôle cumulé | Non | Non | Non | Oui | Non |
| Approuver ou rejeter une demande d'achat | Selon rôle cumulé | Oui, hors sa propre demande sauf exception | Non | Non | Non | Non |
| Valider la remise en service (fin de l'arrêt) | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Gérer les fenêtres de production | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Arbitrer un conflit de synchronisation ou un écart de stock | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Dispenser d'une pièce jointe obligatoire | Selon rôle cumulé | Oui | Non | Non | Non | Non |
| Lister et révoquer un appareil | Oui | Non | Non | Non | Non | Non |
| Modifier le taux horaire de référence | Oui | Non | Non | Non | Non | Non |

Le rôle administrateur technique n'accorde pas automatiquement les droits métier. Pour une petite équipe, un utilisateur peut cumuler des rôles explicitement attribués. Toutes les autorisations sont contrôlées dans l'API, y compris sur les téléchargements et les endpoints de synchronisation. Les droits sont aussi limités aux sites autorisés.

Une demande d'achat est soumise et approuvée par deux personnes distinctes. Si aucune autre personne habilitée sur le site n'est disponible, y compris en cas d'absence temporaire, une personne qui cumule les rôles de magasinier et de responsable maintenance peut approuver sa propre demande ; elle indique le motif de l'indisponibilité, conservé dans l'historique d'audit de la demande ([ADR-011](decisions.md), [#126](https://github.com/MohamedMBG/Siyana/issues/126)).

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

## 5. PME industrielle fictive de référence

Le cadrage prend pour référence une **PME industrielle fictive de conditionnement**. Le cahier de quart, les appels et les fichiers Excel sont les supports de maintenance supposés dans ce scénario.

L’équipe et l’encadrant ont approuvé cette référence fictive et les dispenses d’entretien métier (#4) et de diffusion du questionnaire (#5). L’équipe a communiqué la confirmation de l’accord de l’encadrant le 8 décembre 2026. La relecture du CDC a fait l’objet d’une décision distincte, consignée en tête du document. L’étude documentaire et le questionnaire préparé font partie du dossier. Aucun entretien autorisé ni aucune diffusion n’ont eu lieu. Aucune réponse ni observation d’atelier n’a été recueillie. [ADR-017](decisions.md#adr-017--pme-fictive-et-dispenses-de-terrain-133) · [Validation du cas fictif](validation-terrain-g1.md)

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

## 7. Exigences et critères d'acceptation

**P0 :** nécessaire pour sécuriser le parcours métier ou les données. **P1 :** exigence de la version complète à terminer avant S12. **P2 :** extension après stabilisation. P1 ne signifie pas facultatif pour la soutenance. Chaque exigence est livrée dans le sprint indiqué en section 14.4 du planning et couverte par un test d'acceptation automatisé et un scénario de recette (section 13). Une fonction absente de cette liste n'est pas développée sans changement du CDC.

### A. Socle et administration

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| SOC-01 | P0 | Connexion, renouvellement, déconnexion et révocation | Un compte désactivé ne peut plus synchroniser |
| SOC-02 | P0 | Rôles et périmètre de sites | Un technicien ne peut accéder à l'OT d'un autre site |
| SOC-03 | P0 | Sites, lignes, utilisateurs et affectations | Une machine appartient à une ligne de son site |
| SOC-04 | P0 | Migrations, validations et erreurs structurées | Une installation vide démarre par migrations |
| SOC-05 | P0 | Audit métier | Une affectation, clôture ou correction de stock garde auteur et date |
| SOC-06 | P1 | Appareils enregistrés : liste et révocation par l'administrateur | Un appareil révoqué ne peut plus synchroniser et ses brouillons locaux sont conservés jusqu'à une reconnexion contrôlée |
| SOC-07 | P0 | Création de compte, mot de passe temporaire et réinitialisation par l'administrateur | Le mot de passe temporaire doit être changé à la première connexion et n'apparaît jamais dans les journaux |

### B. Équipements

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| EQ-01 | P0 | Fiche machine : code, nom, modèle, série, criticité, état et emplacement | Code métier unique et champs obligatoires validés |
| EQ-02 | P0 | Arborescence site → ligne → équipement | Filtre site/ligne cohérent sur web et mobile |
| EQ-03 | P0 | QR code contenant un identifiant stable, imprimable depuis le web | Un QR d'une machine téléchargée ouvre sa fiche hors ligne |
| EQ-04 | P1 | Documents, photos et historique | Un document choisi pour le hors ligne reste consultable après redémarrage |
| EQ-05 | P0 | Archivage | Une machine avec historique est archivée sans supprimer ses interventions |

### C. Demandes et interventions

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| INT-01 | P0 | DI créée en ligne : équipement, symptôme, gravité et présence d'un arrêt obligatoires, heure de l'arrêt le cas échéant, photo facultative | Une DI incomplète est refusée ; l'opérateur retrouve ses demandes, leur état, la décision, son auteur et son motif |
| INT-02 | P0 | Acceptation/rejet motivé | La décision conserve responsable et motif |
| INT-03 | P0 | OT correctif/préventif, priorité et échéance | Un OT préventif peut exister sans DI |
| INT-04 | P0 | Planification et affectation | Le technicien reçoit l'OT à sa prochaine synchronisation |
| INT-05 | P0 | Transitions d'états autorisées | Une transition interdite est refusée côté serveur |
| INT-06 | P0 | Checklist, diagnostic, actions et temps ; les pièces utilisées (STK-03, STK-04) et les photos (MOB-04, SYN-06) se rattachent au même rapport | Le rapport reste modifiable localement avant envoi |
| INT-07 | P0 | Vérification et clôture | Clôture impossible tant qu'un problème bloquant de stock ou rapport subsiste ; une correction après clôture, motivée par le responsable, crée une version et un audit, laisse l'OT `Cloture` et recalcule les agrégats |
| INT-08 | P1 | Réouverture contrôlée | Le responsable renvoie un OT terminé en cours avec motif audité |

### D. Préventif

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| PRE-01 | P1 | Plan calendrier avec fréquence, date d'ancrage et checklist | Une échéance produit un OT, ou se rattache à l'OT du plan déjà ouvert, et conserve sa référence de plan |
| PRE-02 | P1 | Compteur cumulatif et relevés manuels | Un relevé inférieur au précédent est signalé, pas accepté silencieusement ; un relevé saisi hors ligne garde sa date observée et le serveur le contrôle à la synchronisation (ADR-014) |
| PRE-03 | P1 | Plan par compteur et seuil | Franchir un seuil déclenche un OT sans doublon, ou se rattache à l'OT du plan déjà ouvert |
| PRE-04 | P0 | Génération idempotente, reprise après interruption | Deux exécutions du job ne créent qu'une occurrence |
| PRE-05 | P1 | Vue des échéances et retards | Une règle désactivée cesse de produire de nouveaux OT |

### E. Stock

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| STK-01 | P1 | Pièce, unité, référence, prix et seuil | Les quantités et les unités incompatibles sont refusées, de même qu'une quantité de plus de 3 décimales ou un prix de plus de 2 décimales (ADR-016) |
| STK-02 | P0 | Entrée, sortie, retour et ajustement motivé | Chaque mouvement a un auteur et une référence ; son montant est arrondi une fois au centime (`HALF_UP`) et conservé |
| STK-03 | P0 | Consommation liée à un OT | Une répétition réseau ne retire pas deux fois la quantité |
| STK-04 | P0 | Gestion des consommations hors ligne | Une pénurie, ou une quantité remise différente de la déclaration, conserve la déclaration et crée un cas à arbitrer |
| STK-05 | P1 | Alerte seuil et demande d'achat | La demande passe par brouillon, soumise, approuvée/rejetée puis traitée |
| STK-06 | P0 | Annulation/correction par contre-mouvement | Un mouvement validé n'est pas effacé de l'historique |

### F. Application technicien

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| MOB-01 | P0 | Téléchargement de la tournée | Les OT affectés, équipements et checklists sont présents localement |
| MOB-02 | P0 | Scan QR et recherche par code | Un code inconnu hors ligne affiche « équipement non téléchargé » |
| MOB-03 | P0 | Écritures SQLite et file durable | Aucune saisie validée localement n'est perdue lors d'un redémarrage normal |
| MOB-04 | P0 | Rapport, temps, checklist et photos hors ligne | Le parcours se termine sans appel réseau obligatoire |
| MOB-05 | P0 | Synchronisation et reprises | Timeout après validation serveur : aucun doublon après reprise |
| MOB-06 | P0 | État des envois et écran de conflits | L'utilisateur distingue local, en attente, synchronisé et à résoudre |
| MOB-07 | P0 | Isolement des comptes | Le compte B ne voit jamais le cache et les brouillons du compte A |

### G. Pilotage et analyse

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| PIL-01 | P1 | MTBF, MTTR et disponibilités | Les résultats correspondent au jeu de référence décrit en section 10 |
| PIL-02 | P1 | Coûts par équipement et période | Les coûts historiques restent stables si un tarif courant change ; les totaux additionnent les montants conservés de chaque mouvement et de chaque temps validé |
| PIL-03 | P1 | OT en retard, taux de préventif et seuils stock | Chaque carte affiche sa période et son périmètre |
| PIL-04 | P1 | CSV et rapport imprimable en PDF depuis le navigateur | L'export respecte les filtres et droits de la vue |
| IA-01 | P1 | Générateur de données synthétiques et extraction de variables | Deux générations avec la même graine sont reproductibles |
| IA-02 | P1 | Détection d'anomalies, comparaison et affichage | Une anomalie injectée ressort, avec score et limites explicites ; un score ancien est marqué comme tel et un échec du job n'affecte pas le fonctionnement métier |

### H. Pannes et temps de production

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| PAN-01 | P0 | Épisode de panne : début validé par le responsable à l'acceptation de la DI, heure déclarée modifiable avec motif audité ; une DI est liée à zéro ou un épisode, un épisode regroupe les DI et les OT d'un même arrêt | Plusieurs DI ou OT rattachés au même épisode comptent une seule panne |
| PAN-02 | P0 | Remise en service enregistrée séparément de la clôture de l'OT | La remise en service arrête l'arrêt machine ; la clôture de l'OT plus tard ne modifie pas les durées |
| PAN-03 | P1 | Fenêtres de production et arrêts planifiés par site ou équipement | Sans calendrier, les indicateurs affichent « données insuffisantes » |
| PAN-04 | P1 | Sessions de réparation active et intervalles d'arrêt | Deux techniciens simultanés ne doublent pas la durée de réparation de la machine, les arrêts qui se chevauchent sont dédupliqués |

### I. Synchronisation côté serveur

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| SYN-01 | P0 | Enregistrement de l'appareil et premier chargement cohérent avec curseur initial | Seules les données autorisées sont renvoyées ; un dépassement de limite est annoncé et jamais tronqué silencieusement |
| SYN-02 | P0 | Réception idempotente des commandes avec résultat par commande | Même identifiant et même contenu : même résultat ; contenu différent : erreur explicite |
| SYN-03 | P0 | Journal de changements, curseur et pagination | Aucun changement validé n'est sauté, même avec des transactions concurrentes |
| SYN-04 | P0 | Retraits d'accès et purge ciblée (réaffectation, archivage, révocation) | La projection est retirée de l'appareil concerné et le brouillon est isolé pour arbitrage |
| SYN-05 | P1 | Resynchronisation contrôlée d'un client trop ancien | Les brouillons sont conservés et rien n'est renvoyé en masse sous de nouveaux identifiants |
| SYN-06 | P0 | Pièces jointes : envoi idempotent, contrôle du type, de la taille et de l'empreinte, accès autorisé | Un envoi répété ne produit qu'une seule pièce jointe |

### J. Exigences non fonctionnelles

| ID | Priorité | Travail | Critère d'acceptation |
|---|---|---|---|
| NFR-SEC-01 | P0 | Contrôle d'accès objet par objet sur chaque ressource, fichier et endpoint de synchronisation | Un test par ressource prouve le refus hors périmètre |
| NFR-SEC-02 | P0 | Authentification : hachage adapté, JWT validés, renouvellement révocable, limitation des tentatives, journaux sans secret | Une série d'échecs est limitée ; aucun jeton ni mot de passe dans les journaux |
| NFR-SEC-03 | P0 | Secrets hors du dépôt, analyse des secrets et des dépendances en CI | Un secret ou une dépendance vulnérable fait échouer la CI |
| NFR-PERF-01 | P1 | Objectifs de performance de la section 12 mesurés | Les mesures sont consignées avec matériel et conditions, écart traité |
| NFR-OPS-01 | P0 | Déploiement reproductible par Docker Compose | Une installation depuis un dépôt propre démarre avec migrations et données de démonstration |
| NFR-OPS-02 | P0 | Sauvegarde et restauration de la base et des fichiers | Objectifs proposés : perte maximale de 24 h, reprise en moins de 4 h, à confirmer ; restauration prouvée |
| NFR-UX-01 | P1 | États vide, chargement, hors ligne et erreur ; couleur toujours doublée d'un texte ou d'une icône ; actions fréquentes à une main | Chaque écran critique expose ces états |
| NFR-DATA-01 | P0 | Données de démonstration fictives uniquement, marquées comme telles (ADR-007) | Aucune donnée personnelle réelle dans le dépôt ni dans les jeux de démonstration |
| NFR-QUAL-01 | P0 | Git, revues, tests, Docker et CI conformes à AGENTS.md | Reconstruction depuis un dépôt propre, CI verte, aucune dette connue fusionnée |

## 8. Règles métier et processus

### DI et OT

Une DI passe de **Soumise** à **Acceptée** ou **Rejetée**. Une DI acceptée peut être liée à un ou plusieurs OT pour une panne complexe. La panne est comptabilisée une seule fois, grâce à un épisode de défaillance distinct des OT.

```mermaid
stateDiagram-v2
    [*] --> Nouveau
    Nouveau --> Planifie : dater et affecter
    Nouveau --> Annule : décision motivée
    Planifie --> Annule : avant exécution
    Planifie --> EnCours : démarrer
    EnCours --> AttentePiece : déclarer un blocage
    AttentePiece --> EnCours : reprendre
    EnCours --> Annule : interruption décidée (travaux conservés)
    AttentePiece --> Annule : interruption décidée (travaux conservés)
    EnCours --> Termine : soumettre le rapport
    Termine --> EnCours : retour motivé du responsable
    Termine --> Cloture : vérifier et approuver
    Cloture --> [*]
    Annule --> [*]
```

« Affecté » est un attribut et un événement, pas un état supplémentaire. Un OT est planifié lorsque l'affectation et la date sont définies. Deux transitions mènent à `Annule`, réservées au responsable et motivées (ADR-002) : l'annulation depuis `Nouveau` ou `Planifie`, avant toute exécution, et l'interruption depuis `EnCours` ou `AttentePiece`. Après une interruption, les travaux, temps et consommations déjà saisis sont conservés et leurs coûts restent comptés ; la décision est tracée plutôt qu'une suppression. Une consommation encore à valider suit le circuit normal du magasinier ; seule une consommation validée entre dans le coût.

Règles à appliquer côté serveur :

- Le technicien démarre et renseigne ses OT affectés. Le responsable conserve la décision de clôture.
- La remise en service d'une machine est un événement distinct de la clôture administrative de l'OT.
- Une machine peut avoir plusieurs OT sans créer plusieurs pannes pour le même arrêt.
- Un rapport contient les champs nécessaires à son type d'intervention. Les temps ne peuvent être négatifs ni se chevaucher pour un même technicien.
- Le temps humain, le temps de réparation de la machine et le temps d'arrêt restent trois notions séparées.
- Les corrections après clôture relèvent d'INT-07 et restent distinctes de la réouverture : le responsable corrige avec motif, une version et un audit sont créés, l'OT reste `Cloture` et les agrégats sont recalculés de façon traçable. Une quantité se corrige par contre-mouvement (ADR-013).
- Priorité critique ne signifie pas automatiquement arrêt de production. Ce fait doit être déclaré séparément.

### Préventif

Pour le PFA, proposer des intervalles simples en jours et des compteurs cumulatifs d'heures ou de cycles. La règle calendrier reste ancrée à ses échéances prévues. Une occurrence a une clé unique `(plan_id, due_date)` ou `(plan_id, threshold_value)`.

Si une même règle accumule plusieurs échéances manquées, créer un OT de rattrapage listant les occurrences concernées et consigner celles couvertes. Si un OT du plan est déjà ouvert, l'occurrence est rattachée à cet OT sans créer de second OT ; un OT peut couvrir plusieurs occurrences, et chaque occurrence garde sa clé unique et la référence de l'OT qui la couvre (ADR-004). Un saut de compteur de 950 à 1 250 sur un intervalle de 100 doit être traité explicitement, pas créer une quantité incontrôlée d'OT.

Le compteur peut être relevé hors ligne. Les relevés sont conservés individuellement avec leur date observée et leur réception serveur. Une valeur rétrograde, une remise à zéro ou un remplacement de compteur demande une correction autorisée. Le job ne déclenche pas une échéance sur un relevé rejeté.

### Stock et coûts

Le solde validé est calculé à partir de mouvements traçables, éventuellement avec un solde matérialisé mis à jour dans la même transaction. Les contrôles de disponibilité utilisent un verrou ou une mise à jour conditionnelle pour éviter deux sorties concurrentes sur le même stock.

Le technicien peut déclarer une utilisation hors ligne mais ne peut garantir la disponibilité globale depuis son téléphone. Une déclaration crée une consommation **à valider**. Une sortie destinée à un OT passe par la validation de cette consommation, qui produit un seul mouvement lié (ADR-008). Le magasinier valide en ligne la quantité réellement remise si le stock le permet ; sinon, ou si cette quantité diffère de la déclaration, la consommation passe en **à arbitrer** et le responsable décide avec motif. Deux déclarations de la même pièce restent distinctes. Le rapport est conservé, le stock validé reste inchangé, et un écart potentiel est visible. La régularisation se fait par réception, correction justifiée ou modification de la déclaration. La clôture attend la résolution. Cela couvre explicitement la limite d'une saisie physique faite sans connexion.

Pour le PFA, retenir un prix unitaire de référence copié dans chaque mouvement validé. Ce choix est plus simple qu'une valorisation FIFO ou comptable complète. Le taux horaire de référence, unique et exprimé en MAD, est modifié par l'administrateur dans les paramètres métier, avec audit ; il est copié dans chaque ligne de temps validée et sa modification ne change pas l'historique (ADR-012). Les retours et corrections ont leur effet signé sur le coût. Les quantités ont au plus 3 décimales, les temps sont en minutes entières, les prix, taux et montants sont en MAD à 2 décimales ; une saisie plus précise est refusée. Le montant de chaque mouvement ou temps validé est arrondi une fois (`HALF_UP`) et conservé ; les totaux additionnent ces montants et un contre-mouvement reprend l'opposé exact du montant conservé (ADR-016).

## 9. Mode hors ligne

### 9.1 Ce qui fonctionne sans réseau

| Action | Hors ligne | Condition |
|---|---|---|
| Ouvrir l'application et ses tâches | Oui | Première connexion en ligne et cache préparé |
| Consulter fiche, checklist et historique récent | Oui | Données téléchargées et encore autorisées au dernier contact |
| Lire une notice | Oui | Document explicitement téléchargé |
| Scanner un QR | Oui | Machine disponible localement |
| Démarrer, renseigner et terminer localement un OT | Oui | OT affecté en cache ; validation serveur à la synchronisation |
| Saisir temps, relevés et pièces utilisées | Oui | Déclarations en attente, pas de garantie sur le stock global |
| Prendre une photo | Oui | Espace disponible et permission accordée |
| Créer un compte, charger un OT inconnu, affecter ou clôturer | Non | Opération serveur réservée aux acteurs autorisés |

L'interface affiche la dernière synchronisation, le nombre d'envois en attente et les erreurs à résoudre. « Terminé localement » ne doit jamais être affiché comme « accepté et clôturé par le serveur ».

### 9.2 Écriture durable sur le téléphone

Chaque action sauvegardée réalise **dans une seule transaction SQLite** la modification du brouillon ou de la projection locale et l'insertion de la commande correspondante dans `pending_operations`. L'écran confirme la sauvegarde après le commit local. Une fermeture de l'application après ce commit ne doit pas perdre l'action.

Pour une photo : la copier d'abord dans le stockage privé durable de l'application, calculer son empreinte, puis référencer ce chemin dans SQLite. Éviter les chemins temporaires de l'appareil photo. Au redémarrage, vérifier les fichiers référencés et supprimer seulement les orphelins suffisamment anciens. Un manque d'espace doit laisser un message explicite, sans confirmation de sauvegarde trompeuse.

### 9.3 Format d'une commande

Le contrat est à finaliser au sprint 2 dans `docs/sync-protocol.md`. Règle reprise du planning :

Le compte authentifié détermine l'auteur et les droits ; le serveur ne fait pas confiance à un `userId` envoyé librement par le client. L'horloge du téléphone aide à restituer le terrain, elle ne décide ni de l'ordre global ni de l'écrasement d'une version.

### 9.4 Idempotence et ordre des opérations

1. Le téléphone crée `operationId` une seule fois et conserve le même identifiant lors de chaque reprise.
2. Le serveur vérifie les droits puis recherche l'opération dans le périmètre du compte/appareil.
3. Si elle a déjà été appliquée avec le même contenu, il renvoie le résultat mémorisé.
4. Si le même identifiant arrive avec un contenu différent, il renvoie une erreur explicite.
5. Sinon, il exécute la commande, met à jour les données, écrit le changement de sync et le résultat idempotent **dans la même transaction PostgreSQL**.
6. Le mobile marque l'opération acquittée dans une transaction locale. Un timeout avant cet acquittement entraîne une reprise sûre.

Les commandes d'un même OT restent séquentielles. Les commandes de création précèdent celles de leurs enfants. Une commande non encore envoyée peut recevoir la version issue de l'acquittement de sa dépendance ; après le premier envoi, son contenu et sa version sont figés pour les reprises. Si une commande de l'OT est en conflit, ses dépendantes attendent ; les autres OT peuvent continuer.

Prévoir une rétention des identifiants d'opérations supérieure à la durée maximale hors ligne et à la période de reprise : pour le pilote, 90 jours de journal pour une utilisation hors ligne supportée de 7 jours depuis la dernière validation en ligne (ADR-005). Un client trop ancien passe par une procédure de resynchronisation contrôlée qui conserve ses brouillons. Il ne renvoie pas automatiquement tout son historique avec de nouveaux identifiants.

### 9.5 Téléchargement des changements

**Premier chargement :** authentification en ligne, enregistrement de l'appareil et téléchargement d'un snapshot cohérent des données autorisées avec un curseur de départ. Pour le volume du pilote, un snapshot JSON borné peut tenir en une réponse, hors fichiers. Si une limite est dépassée, annoncer le besoin d'une pagination de snapshot cohérente ; ne pas tronquer silencieusement les données.

**Ensuite :** `GET /api/v1/sync/changes?cursor=...&limit=...`. La réponse contient les changements autorisés, `nextCursor`, `hasMore` et une version de protocole. L'application applique une page et son nouveau curseur dans une seule transaction SQLite.

Le curseur utilise une révision serveur, pas `updated_at` du téléphone. Une séquence PostgreSQL seule ne garantit pas l'ordre de commit. Pour ce petit pilote, proposer un verrou sur une ligne `sync_clock`, pris par toutes les transactions qui publient des changements et gardé jusqu'au commit ; les révisions sont allouées sous ce verrou. Le téléchargement lit un watermark et ses changements dans un snapshot cohérent. Il renvoie le dernier événement effectivement transmis s'il reste des pages, ou le watermark lorsque la page termine le rattrapage. Cette solution sérialise une partie des écritures ; la mesurer au volume cible. Une capture de changements plus élaborée ne devient nécessaire que si ce verrou limite réellement la charge.

Le journal contient aussi les archivages et les retraits d'affectation. Le contrôle d'accès filtre les objets et ne laisse pas deviner les détails d'un autre site. Un retrait d'accès produit un événement de purge ciblé pour l'appareil concerné. Un brouillon lié à un OT réaffecté est isolé pour arbitrage autorisé au prochain contact, sans continuer à exposer la fiche retirée.

### 9.6 Cycle d'une synchronisation

1. Empêcher deux synchronisations simultanées sur le même compte/appareil.
2. Vérifier la session ; renouveler si possible. Si le serveur répond 401/403, suspendre les envois concernés et conserver les brouillons.
3. Télécharger les changements dans la copie serveur locale sans écraser les brouillons en attente.
4. Envoyer les commandes dans l'ordre de leurs dépendances et traiter chaque résultat individuellement.
5. Envoyer les fichiers dont la ressource parente est acceptée.
6. Télécharger les changements apparus pendant l'envoi et mettre à jour l'affichage.

Déclencheurs obligatoires : bouton « Synchroniser », ouverture ou reprise de l'application et retour réseau lorsque l'application fonctionne. Les tâches d'arrière-plan constituent une amélioration après validation du parcours manuel. Leur délai dépend des restrictions du système ; aucune promesse de synchronisation instantanée avec l'application fermée.

La présence de Wi-Fi ne prouve pas que l'API est accessible. Gérer timeouts, réseau captif, erreurs serveur et reprise avec délai croissant, par exemple 2 s, 5 s, 15 s, 30 s puis plusieurs minutes, avec variation aléatoire et bouton manuel. Une commande rejetée pour raison métier ne doit pas tourner indéfiniment dans la file réseau.

### 9.7 Résolution des conflits

| Situation | Décision proposée | Ce que voit l'utilisateur |
|---|---|---|
| Nouvelle note ou nouvelle ligne de temps avec UUID distinct | Ajout si autorisé et valide | Synchronisé |
| Même opération reçue plusieurs fois | Retour du même résultat | Un seul enregistrement |
| Champ structuré modifié sur une version ancienne | Refus avec version actuelle et copie locale conservée | À comparer/résoudre |
| Statut local incompatible avec l'état serveur | Refus de transition et arbitrage | Motif et état officiel |
| OT réaffecté pendant une exécution hors ligne | Données conservées pour examen du responsable | Affectation modifiée, envoi métier suspendu |
| Pièce insuffisante au moment de la validation | Déclaration conservée à arbitrer | Stock non validé |
| Équipement archivé ou accès retiré | Retrait de la projection accessible, traitement contrôlé du brouillon | Indisponible, action à résoudre |
| Date du téléphone incohérente | Signalement et contrôle métier | Date à vérifier |

Éviter une règle générale « la dernière date gagne », particulièrement pour les statuts, consommations et affectations. Les ajouts indépendants peuvent se combiner ; les modifications sensibles demandent une validation de version.

### 9.8 Photos différées

Une photo suit les états `LOCAL`, `PENDING`, `UPLOADING`, `UPLOADED`, `FAILED`. L'API vérifie propriétaire, type réel, taille et empreinte. L'upload est idempotent par identifiant de pièce jointe. Pour la V1, une coupure reprend le fichier entier avec le même identifiant ; aucun protocole de transfert par blocs n'est nécessaire au volume prévu.

Les photos sont compressées en JPEG à environ 1 600 px sur le grand côté, avec une limite de 5 Mo par image et de 5 photos par rapport, contrôlée sur le mobile et sur le serveur (ADR-006). Les documents techniques suivent une limite distincte, fixée avec EQ-04. Une photo en attente apparaît aussi sur le web comme telle. La clôture attend les pièces jointes annoncées comme obligatoires, ou une dispense motivée du responsable. Une photo n'est effacée localement qu'après confirmation de stockage serveur et application de la politique de conservation.

### 9.9 Sessions hors ligne et protection locale

La première connexion et la récupération des droits exigent le réseau. Ensuite, le technicien peut retrouver son espace local sur son appareil autorisé, pendant une fenêtre hors ligne de 7 jours depuis la dernière validation en ligne (ADR-005). Ce déverrouillage local ne transforme pas un JWT expiré en autorisation serveur.

Protéger les jetons par le stockage sécurisé du système, isoler la base et les photos par compte et activer le verrouillage du téléphone. Le pilote utilise le stockage privé de l'application ; si la PME exige un chiffrement applicatif au repos, valider en S3 une solution SQLite chiffrée compatible. Ne pas annoncer une base chiffrée sans l'avoir effectivement mise en œuvre et testée.

Une révocation ne peut pas être reçue pendant une coupure réseau : cette limite doit être expliquée dans le CDC. Après expiration de la fenêtre locale, bloquer l'accès métier jusqu'à vérification en ligne sans supprimer les données en attente. La déconnexion signale les envois non transmis et ne les efface pas silencieusement. Le changement de compte empêche tout accès croisé.

## 10. Indicateurs et coûts

Les formules de la présentation doivent être livrées avec leurs données sources et leurs conventions. Les valeurs calculées automatiquement n'ont de sens que si les utilisateurs distinguent panne, OT, arrêt et réparation.

### Données à saisir

| Donnée | Source et règle |
|---|---|
| Calendrier de fonctionnement | Fenêtres de production par site/équipement, pauses et arrêts planifiés explicités |
| Début de panne | Épisode déclaré et validé, pas simplement date de création de l'OT |
| Remise en service | Événement métier validé, distinct de la clôture administrative |
| Réparation active | Sessions techniques de réparation machine, sans multiplier la durée par le nombre de techniciens |
| Travail humain | Lignes par technicien pour le coût de main-d'œuvre |
| Pièces | Consommations validées, retours et prix historiques copiés |

### Formules proposées

Pour une période et un équipement donnés :

- **Temps de fonctionnement observé** = durée des fenêtres de production retenues − union des arrêts qui recoupent ces fenêtres.
- **MTBF** = temps de fonctionnement observé ÷ nombre d'épisodes de panne ayant commencé dans la période. Plusieurs OT sur un même épisode comptent comme une panne.
- **MTTR** = somme des durées actives de réparation des épisodes correctifs remis en service dans la période ÷ nombre de ces épisodes réparés. Conserver le nombre d'épisodes et la règle de cohorte dans le résultat.
- **Disponibilité modélisée du support** = MTBF ÷ (MTBF + MTTR), lorsque les deux indicateurs sont définis et comparables. Elle ne couvre pas automatiquement l'attente de pièces et tous les délais logistiques.
- **Disponibilité opérationnelle observée** = temps de fonctionnement observé ÷ durée des fenêtres de production retenues. C'est la carte principale pour répondre à « combien de temps la machine a-t-elle réellement pu produire ? ».
- **Coût main-d'œuvre** = somme des heures validées × taux horaires historiques correspondants.
- **Coût pièces** = somme signée des quantités validées × prix unitaires historiques.
- **Coût maintenance** = main-d'œuvre + pièces, hors pertes de production et achats immobilisés dans la V1.

Les deux disponibilités ont des intitulés différents à l'écran. La formule du support reste visible, accompagnée de sa convention, sans être présentée comme une mesure exacte de toute l'indisponibilité réelle. Les populations MTBF et MTTR peuvent différer aux frontières d'une période : les effectifs sont affichés et les épisodes ouverts restent identifiables.

### Cas limites

Dédupliquer les intervalles d'arrêt qui se chevauchent et les découper aux bornes de la période. Un épisode non résolu compte dans les arrêts jusqu'à la fin de la période, mais ne fournit pas encore un MTTR complet. Des calendriers absents produisent « données insuffisantes », pas un fonctionnement supposé de 24 h sur 24. Zéro panne donne MTBF « non estimable sur la période » ; zéro réparation terminée donne MTTR « non estimable ». Ne pas remplacer ces cas par zéro et afficher un résultat trompeur.

### Jeu de calcul de référence

| Entrée | Valeur |
|---|---|
| Production planifiée | 1 000 h |
| Arrêts non chevauchants | 100 h |
| Fonctionnement | 900 h |
| Pannes et réparations complètes pour ce jeu | 10 épisodes |
| Réparation machine active totale | 20 h |
| Travail humain validé | 30 h au taux de 80 MAD/h |
| Pièces | 2 unités à 120 MAD et 3 unités à 40 MAD |

**Résultats attendus :** MTBF = 90 h ; MTTR = 2 h ; disponibilité modélisée = 90 / 92 = **97,83 %** ; disponibilité observée = **90 %** ; main-d'œuvre = 2 400 MAD ; pièces = 360 MAD ; coût total = **2 760 MAD**. L'écart entre disponibilités correspond notamment aux délais hors réparation active.

Ajouter à ce jeu un arrêt chevauchant, un épisode encore ouvert, une période sans panne et une correction de mouvement. Comparer les résultats API, SQL et export à un calcul manuel conservé dans le dossier de recette.

## 11. Sécurité

- HTTPS et contrôles d'accès objet par objet. Tester explicitement l'accès à un OT ou fichier appartenant à un autre périmètre.
- Hachage des mots de passe avec un `PasswordEncoder` Spring adapté, JWT signés et validation des dates, de l'émetteur et du destinataire prévus.
- Jetons courts et renouvellement révocable. Pour le web : jeton d'accès en mémoire et renouvellement par cookie HttpOnly/Secure, avec protection CSRF et politique SameSite adaptée. Pour le mobile : stockage sécurisé du système.
- Limitation des tentatives de connexion, validation des entrées, messages d'erreur contrôlés et journaux sans mots de passe ni jetons.
- Fichiers privés, contrôle du contenu, taille limitée, nom de stockage généré, absence d'exécution et autorisation avant téléchargement.
- Secrets hors du dépôt, fournis par configuration d'environnement et mécanisme de secrets CI.
- Audits des actions sensibles et conservation limitée des données personnelles. Utiliser uniquement des personnes et des documents fictifs, y compris pour la soutenance (ADR-007). Des données réelles demanderaient une vérification légale préalable et un changement du CDC.
- Chaîne d'approvisionnement : versions et fichiers de verrouillage figés, dépendances et secrets analysés à chaque PR, mises à jour revues comme du code, toute nouvelle dépendance justifiée par un ADR.

## 12. Volumétrie et performance

Hypothèse de pilote : 2 sites, 10 lignes, 100 machines, 10 techniciens, 200 références de pièces et environ 1 000 interventions historiques. Le mobile conserve les tâches ouvertes affectées et un historique récent configuré, par exemple 90 jours, pour les équipements autorisés. Les documents volumineux sont téléchargés à la demande ou explicitement marqués pour le hors ligne.

Ces nombres servent aux tests et au jeu de démonstration. Ils ne constituent pas une promesse de capacité industrielle.

Hypothèses de recette, à confirmer sur les appareils et l'hébergement du pilote :

- Ouverture d'une fiche locale en moins de 1 seconde sur le téléphone de test.
- Sauvegarde d'un petit rapport local en moins de 500 ms hors traitement photo.
- 95 % des requêtes de lecture métier en moins de 1 seconde avec 10 utilisateurs simultanés sur le jeu cible, hors fichiers et batch IA.
- Rattrapage de 100 commandes courtes en moins de 30 secondes sur une connexion de test stable, hors photos. Consigner débit, latence, taille et matériel de mesure.

Ces objectifs n'ont pas été mesurés au stade du planning. Un dépassement doit conduire à un profilage ciblé, par exemple requêtes N+1 ou index absent, avant d'ajouter un cache ou un service supplémentaire.

## 13. Recette

Pour chaque exigence de la section 7, le plan de tests (`docs/test-plan.md`) indique le test d'acceptation automatisé, dont le nom porte l'identifiant de l'exigence, et au moins un scénario de recette R01 à R41 (planning, section 15). Un scénario n'est noté « passé » qu'après exécution réelle.

## 14. Points ouverts

### 14.1 Décisions D-01 à D-10

Une décision tranchée cite son ADR dans le [registre des décisions](decisions.md). Les autres restent ouvertes jusqu'à l'échéance indiquée.

| ID | Décision | Proposition | Échéance |
|---|---|---|---|
| D-01 | Sortie d'un OT démarré qui ne sera pas terminé | Décidé (ADR-002) : transition `EnCours` ou `AttentePiece` vers `Annule`, réservée au responsable, avec motif ; temps, travaux et consommations conservés (section 8) | G1 |
| D-02 | Qui valide le début d'un épisode de panne | Décidé (ADR-003) : le responsable, à l'acceptation de la DI ; heure déclarée par l'opérateur, modifiable avec motif audité | G1 |
| D-03 | Échéance préventive alors qu'un OT du plan est déjà ouvert | Décidé (ADR-004) : rattacher l'échéance à l'OT ouvert (section 8) | G1 |
| D-04 | Chiffrement de la base locale | Stockage privé de l'application par défaut ; chiffrement seulement si la PME l'exige, solution validée au sprint 2 | G2 |
| D-05 | Fenêtre hors ligne et rétention du journal de synchronisation | Décidé (ADR-005) : 7 jours hors ligne, 90 jours de journal | G1 |
| D-06 | Politique de l'établissement sur l'usage d'outils d'IA générative et sur leur déclaration dans le rapport | À demander à l'encadrant ; la déclaration éventuelle est rédigée par les développeurs | G1 |
| D-07 | Licence du code et visibilité du dépôt | À choisir avant d'ajouter des dépendances dont la licence pourrait contraindre ce choix | G1 |
| D-08 | Langue de l'interface | Français ; l'arabe n'est ajouté que si le terrain l'exige, par changement de périmètre | G1 |
| D-09 | Données personnelles | Décidé (ADR-007) : données fictives uniquement, marquées comme telles ; des données réelles demanderaient de vérifier les obligations légales applicables, notamment la loi marocaine 09-08 et la CNDP | G1 |
| D-10 | Limites des photos et des documents (1 600 px, 5 Mo, 5 par rapport) | Décidé (ADR-006) : valeurs de la section 9.8 ; la limite des documents techniques est fixée avec EQ-04 | G1 |

### 14.2 Questions déjà ouvertes

| Ticket | Sujet | Exigences |
|---|---|---|
| #100 | Rapprochement d'une sortie magasin et d'une déclaration hors ligne, tranché par ADR-008 | STK-02, STK-03, STK-04, INT-07 |
| #101 | Attente d'un créneau de production, tranchée par ADR-009 | INT-05, INT-06, PAN-02, PAN-04 |
| #102 | Champs de la DI, suivi par l'opérateur, création hors ligne, tranchés par ADR-010 | INT-01, INT-02, INT-04 |
| #115 | Couverture de R37 à G3 et prérequis de stock et de clôture, tranchés par ADR-015 | SOC-03, SOC-05, INT-07, STK-06 |
| #116 | Cardinalité entre DI et épisode de panne, tranchée par ADR-003 | PAN-01 |
| #117 | Arrondi des quantités et des coûts, tranché par ADR-016 | STK-01, STK-02, PIL-02 |

### 14.3 Manques et contradictions à trancher

Chaque question est tranchée par l'ADR indiqué, enregistré dans le [registre des décisions](decisions.md).

| Réf. | Constat | Sections | Question à trancher | Ticket |
|---|---|---|---|---|
| M1 | « L'annulation est autorisée avant la première exécution », alors que le diagramme prévoit une interruption après démarrage | 8, D-01 | Tranché par ADR-002 | [#110](https://github.com/MohamedMBG/Siyana/issues/110) |
| M2 | La matrice des droits n'a pas de ligne pour : plans préventifs, relevés de compteur, approbation d'une demande d'achat, remise en service, fenêtres de production, arbitrage des conflits, dispense de pièce jointe, révocation d'appareil | 3 | Tranché par ADR-011 | [#111](https://github.com/MohamedMBG/Siyana/issues/111) |
| M3 | Aucune exigence ne porte la saisie du taux horaire, nécessaire à PIL-02 | 7, 8 | Tranché par ADR-012 | [#112](https://github.com/MohamedMBG/Siyana/issues/112) |
| M4 | Les corrections après clôture sont une règle de la section 8 sans identifiant | 8 | Tranché par ADR-013 | [#113](https://github.com/MohamedMBG/Siyana/issues/113) |
| M5 | Le relevé de compteur hors ligne est permis en 9.1 mais absent de MOB-04 | 7, 9.1 | Tranché par ADR-014 | [#114](https://github.com/MohamedMBG/Siyana/issues/114) |
