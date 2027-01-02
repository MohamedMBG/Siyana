# Registre des décisions

Ce registre conserve les décisions d'architecture et de périmètre du projet. Une décision ouverte `D-NN` du planning devient une entrée `ADR-NNN` lorsqu'elle est tranchée. Une entrée n'est jamais supprimée : une décision remplacée est marquée « remplacée par ADR-NNN ».

## Format d'une entrée

```text
### ADR-NNN — Titre court
- Date :
- Statut : proposée | acceptée | remplacée par ADR-NNN
- Décideurs :
- Exigences concernées : (identifiants du CDC)
- Contexte :
- Décision :
- Alternatives écartées :
- Conséquences :
- Condition de réexamen : (seuil mesuré ou événement)
```

## Index

| ADR | Titre | Statut | Date |
|---|---|---|---|
| ADR-001 | Analyse des secrets en CI avec gitleaks | acceptée | 2026-11-14 |
| ADR-002 | Abandon d'un OT démarré (D-01, #110) | acceptée | 2026-11-30 |
| ADR-003 | Début et rattachement d'un épisode de panne (D-02, #116) | acceptée | 2026-11-30 |
| ADR-004 | Échéance préventive avec un OT du plan déjà ouvert (D-03) | acceptée | 2026-11-30 |
| ADR-005 | Fenêtre hors ligne et rétention du journal (D-05) | acceptée | 2026-11-30 |
| ADR-006 | Limites des photos (D-10) | acceptée | 2026-11-30 |
| ADR-007 | Données fictives (D-09) | acceptée | 2026-11-30 |
| ADR-008 | Rapprochement d'une sortie magasin et d'une déclaration (#100) | acceptée | 2026-11-30 |
| ADR-009 | Attente d'un créneau de production (#101) | acceptée | 2026-11-30 |
| ADR-010 | Champs et suivi d'une DI (#102) | acceptée | 2026-11-30 |
| ADR-011 | Droits absents de la matrice (#111) | acceptée | 2026-11-30 |
| ADR-012 | Origine du taux horaire (#112) | acceptée | 2026-11-30 |
| ADR-013 | Corrections après clôture (#113) | acceptée | 2026-11-30 |
| ADR-014 | Relevé de compteur hors ligne (#114) | acceptée | 2026-11-30 |
| ADR-015 | Passage de R37 par étapes (#115) | acceptée | 2026-11-30 |
| ADR-016 | Arrondi des quantités et des coûts (#117) | acceptée | 2026-11-30 |
| ADR-017 | PME fictive et dispenses de terrain (#133) | acceptée | 2026-12-08 |
| ADR-018 | Versions du socle backend (#9) | remplacée par ADR-029 | 2026-12-12 |
| ADR-019 | Portes qualité du backend en CI (#139) | proposée | 2026-12-12 |
| ADR-020 | Stockage local Android G2 (#143) | proposée | 2026-12-18 |
| [ADR-021](adr-021-sync-clock.md) | Révisions du journal de synchronisation G2 | proposée | 2026-12-14 |
| ADR-022 | Vérification des mots de passe et signature des JWT (#145) | proposée | 2026-12-14 |
| ADR-023 | Limitation des tentatives de connexion par adresse du client (#145) | proposée | 2026-12-15 |
| ADR-024 | Point de santé Actuator pour Compose (#139) | proposée | 2026-12-15 |
| ADR-025 | Rotation des jetons de renouvellement et fenêtre de rejeu (#145) | proposée | 2026-12-17 |
| ADR-026 | Stockage des jetons de session Android (#149) | proposée | 2026-12-18 |
| ADR-027 | Notes textuelles additives au jalon G2 (#155) | acceptée | 2026-12-19 |
| ADR-028 | Socle et vérifications du back-office web (#146) | proposée | 2026-12-20 |
| ADR-029 | Correctif Spring Boot 4.1.4 pour l’avis Tomcat GHSA-hjgg-fgrg-v37h | proposée | 2026-12-22 |
| ADR-030 | Identifiant de compte dans les réponses de session (#136) | proposée | 2026-12-23 |
| ADR-031 | Rôles et administration des comptes (#161) | acceptée | 2026-12-24 |
| ADR-032 | Développement en solo et revue des pull requests | acceptée | 2026-12-24 |
| ADR-033 | Priorité, modèle de l’OT et périmètre de site de la synchronisation (#52, #164) | acceptée | 2026-12-24 |
| ADR-034 | Comptes, mots de passe temporaires et premier administrateur (#45) | acceptée | 2026-12-24 |
| ADR-035 | Trace d’audit métier (#44) | acceptée | 2026-12-24 |
| ADR-036 | Fiche machine (#47) | acceptée | 2026-12-25 |
| ADR-037 | Saisie, suivi et décision d’une DI (#50, #51) | acceptée | 2026-12-25 |
| ADR-038 | Planification, affectation et transitions d’un OT (#53, #54) | acceptée | 2026-12-25 |
| ADR-039 | Enregistrement de l’appareil et contenu du chargement initial (#61, #62) | acceptée | 2026-12-25 |
| ADR-040 | Changement obligatoire du mot de passe dans l’application mobile (#45) | acceptée | 2026-12-25 |
| ADR-041 | OT créé depuis une DI acceptée (#52, #51) | acceptée | 2026-12-25 |
| ADR-042 | Scan des QR codes et recherche par code dans l’application mobile (#63, #186) | acceptée | 2026-12-28 |
| ADR-043 | Rapport d’intervention : diagnostic, actions et temps (#55) | acceptée | 2026-12-28 |
| ADR-044 | Lecture des OT et des techniciens affectables par le responsable (#52, #53) | acceptée | 2027-01-01 |
| ADR-045 | Données de fuseau du navigateur et heure du Maroc (#98) | acceptée | 2027-01-02 |
| ADR-046 | Plans préventifs calendrier et génération idempotente | acceptée | 2027-01-02 |
| ADR-047 | Étiquette QR imprimable d’une machine (#49) | acceptée | 2027-01-02 |
| ADR-048 | Épisodes de panne et remise en service (#56, #57) | proposée | 2027-01-02 |

Les entrées ADR-001 à ADR-016 sont acceptées par les développeurs A et B, accord donné hors GitHub le 2026-12-04 ; aucune approbation n'est enregistrée sur GitHub. Leurs règles sont reportées dans le CDC, le planning et les documents qu'elles touchent. Une acceptation qui change le périmètre exige aussi l'accord de l'encadrant.

## Arbitrage G1 du 8 décembre 2026

L’équipe a confirmé deux décisions de l’encadrant pour [#3](https://github.com/MohamedMBG/Siyana/issues/3). Le [CDC v1.0](https://github.com/MohamedMBG/Siyana/blob/cdc-v1.0/docs/cdc.md) correspond à la révision `815628c`. Le calendrier retenu couvre 24 semaines pour les 609 h estimées, avec un plafond de 660 h après G1. Les dispenses de terrain relèvent d’ADR-017. [Ventilation des charges](estimation-backlog.md)

## Décisions planifiées

| Décision | Qui répond | Échéance |
|---|---|---|
| D-04 Chiffrement de la base locale | Développeur B, proposée dans ADR-020 | G2 |
| D-06 Politique de l'établissement sur l'usage d'outils génératifs | Encadrant | G1 |
| D-07 Licence du code et visibilité du dépôt | Développeurs A et B | G1 |
| D-08 Langue de l'interface (français par défaut) | Encadrant | G1 |

## Entrées

### ADR-001 — Analyse des secrets en CI avec gitleaks
- Date : 2026-11-14
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : NFR-SEC-03, NFR-QUAL-01
- Contexte : NFR-SEC-03 exige qu'un secret ajouté au dépôt fasse échouer la CI. Le dépôt est public : tout secret commité est immédiatement exposé. Aucun code applicatif n'existe encore, donc seule l'analyse des secrets peut être mise en place ; l'analyse des dépendances viendra avec les premiers manifestes.
- Décision : exécuter gitleaks 8.30.1 (licence MIT, projet maintenu, archive Linux x64 de 8,2 Mo) dans le workflow `secret-scan`, sur les commits de chaque PR vers `main`. Le binaire est téléchargé depuis la publication officielle et vérifié par sa somme SHA-256 épinglée avant exécution. Les secrets détectés sont masqués dans les journaux. Le job `secret-scan` est ajouté aux contrôles obligatoires de `main`.
- Alternatives écartées :
  - Action GitHub tierce de gitleaks : exécute du code externe référencé par une étiquette modifiable, alors que le binaire épinglé par somme de contrôle est vérifiable.
  - trufflehog : licence AGPL-3.0, plus contraignante que MIT pour un dépôt dont la licence reste à choisir (D-07).
  - Analyse native GitHub seule : utile en complément mais ne produit pas de contrôle bloquant propre au dépôt et ne couvre pas les règles ajoutées par l'équipe.
- Conséquences : un faux positif bloque la PR jusqu'à son traitement par une exception ciblée dans le dépôt. La montée de version se fait par PR, avec nouvelle somme SHA-256. Les secrets déjà publiés sur un autre canal ne sont pas détectés.
- Condition de réexamen : nouvelle version corrective de sécurité de gitleaks, faux positif ne pouvant être traité par une exception ciblée, ou passage du dépôt en privé.

### ADR-002 — Abandon d'un OT démarré (D-01, #110)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : INT-05, R03
- Contexte : le planning (section 6) autorise l'annulation avant la première exécution et prévoit une interruption après démarrage, sans nommer deux transitions distinctes.
- Décision : distinguer deux transitions vers `Annule`, réservées au responsable et motivées : l'annulation depuis `Nouveau` ou `Planifie`, et l'interruption depuis `EnCours` ou `AttentePiece`. Après une interruption, travaux, temps et consommations restent conservés et comptés. Une consommation encore à valider suit le circuit normal du magasinier ; seule une consommation validée entre dans le coût.
- Alternatives écartées : interdire l'abandon (OT bloqués indéfiniment) ; état « interrompu » dédié (état supplémentaire sans besoin démontré).
- Conséquences : la phrase du CDC est reformulée ; R03 vérifie les deux transitions et leur refus aux autres rôles.
- Condition de réexamen : besoin de terrain de distinguer les OT interrompus des OT annulés.

### ADR-003 — Début et rattachement d'un épisode de panne (D-02, #116)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : PAN-01, INT-02, R33
- Contexte : le début d'un épisode doit être validé ; la cardinalité entre DI et épisode n'est pas fixée.
- Décision : le responsable valide le début à l'acceptation de la DI ; l'heure déclarée est modifiable avec un motif audité. Une DI est liée à zéro ou un épisode ; un épisode peut regrouper plusieurs DI d'un même arrêt. Un nouvel arrêt indépendant demande une nouvelle DI.
- Alternatives écartées : heure déclarée sans validation (indicateurs non fiables) ; plusieurs épisodes par DI (début et décision ambigus).
- Conséquences : le lien facultatif est porté par la DI ; R33 ajoute deux DI du même arrêt, comptées comme une panne.
- Condition de réexamen : exemple réel d'une DI couvrant des arrêts indépendants.

### ADR-004 — Échéance préventive avec un OT du plan déjà ouvert (D-03)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : PRE-01, PRE-03, PRE-04, R15
- Contexte : une échéance peut survenir alors qu'un OT du même plan est ouvert.
- Décision : rattacher l'occurrence à l'OT ouvert, sans créer de second OT ; un OT peut couvrir plusieurs occurrences.
- Alternatives écartées : second OT (doublon de travail) ; ignorer l'échéance (perte de trace).
- Conséquences : chaque occurrence garde sa clé unique et la référence de l'OT qui la couvre.
- Condition de réexamen : retour de terrain demandant un OT par échéance.

### ADR-005 — Fenêtre hors ligne et rétention du journal (D-05)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : SYN-03, SYN-05, MOB-05, R23
- Contexte : la durée hors ligne supportée borne la rétention du journal et des identifiants d'opérations.
- Décision : 7 jours hors ligne depuis la dernière validation en ligne et 90 jours de rétention ; au-delà, resynchronisation contrôlée.
- Alternatives écartées : fenêtre plus courte (moins tolérante, sans mesure qui la justifie).
- Conséquences : R23 vérifie le dépassement ; une révocation n'est reçue qu'au contact suivant.
- Condition de réexamen : durée réelle sans réseau supérieure à 7 jours, ou volume du journal excessif à la mesure.

### ADR-006 — Limites des photos (D-10)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : MOB-04, SYN-06, R09, R19
- Contexte : les photos différées consomment stockage et réseau.
- Décision : JPEG d'environ 1 600 px sur le grand côté, 5 Mo par image au serveur et 5 photos par rapport. Les documents techniques suivent une limite distincte, à fixer avec EQ-04.
- Alternatives écartées : limites plus basses, sans mesure qui les justifie.
- Conséquences : les limites sont contrôlées sur le mobile et sur le serveur.
- Condition de réexamen : photos illisibles ou envoi trop long sur l'appareil de test.

### ADR-007 — Données fictives (D-09)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : NFR-DATA-01
- Contexte : le dépôt est public et aucun terrain réel n'est documenté.
- Décision : utiliser uniquement des données fictives, marquées comme telles.
- Alternatives écartées : données réelles anonymisées, qui demandent une vérification légale préalable (notamment loi 09-08 et CNDP).
- Conséquences : le rapport indique la limite de représentativité.
- Condition de réexamen : accord d'une PME pour partager des données.

### ADR-008 — Rapprochement d'une sortie magasin et d'une déclaration (#100)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : STK-02, STK-03, STK-04, INT-07, R08, R27
- Contexte : une pièce remise au technicien peut être saisie par le magasin et par le mobile.
- Décision : une sortie destinée à un OT passe par la validation de la consommation déclarée, qui produit un seul mouvement lié. Le magasinier valide la quantité réellement remise ; si elle diffère de la déclaration, la consommation passe à arbitrer et le responsable décide avec motif. Deux déclarations de la même pièce restent distinctes.
- Alternatives écartées : sortie d'abord puis rapprochement (deux écritures à relier) ; rapprochement automatique par pièce et OT (n'identifie pas une sortie).
- Conséquences : R08 et R27 couvrent les quantités égales, divergentes, répétées et rejouées.
- Condition de réexamen : procédure de magasin réelle imposant la sortie avant toute déclaration.

### ADR-009 — Attente d'un créneau de production (#101)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : INT-05, INT-06, PAN-02, PAN-04
- Contexte : le cycle prévoit `AttentePiece`, pas l'attente d'un créneau.
- Décision : ne pas créer d'état ; le technicien l'indique dans les actions du rapport. Cette attente n'ouvre jamais de session de réparation active.
- Alternatives écartées : motif ou état dédié, qui change le CDC.
- Conséquences : cette attente n'est pas mesurée séparément dans la première version.
- Condition de réexamen : besoin confirmé par la maintenance et la production.

### ADR-010 — Champs et suivi d'une DI (#102)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : INT-01, INT-02, R01
- Contexte : les champs obligatoires et les informations visibles par l'opérateur ne sont pas fixés.
- Décision : équipement, symptôme, gravité et présence d'un arrêt sont obligatoires, avec l'heure en cas d'arrêt ; la photo est facultative. L'opérateur voit l'état de ses DI, la décision, son auteur et son motif. La création hors ligne d'une DI reste hors périmètre.
- Alternatives écartées : photo obligatoire (bloque un signalement) ; suivi étendu ou DI hors ligne (changement du CDC).
- Conséquences : le canal d'urgence du site reste indépendant de l'application.
- Condition de réexamen : entretien avec un opérateur contredisant ces champs.

### ADR-011 — Droits absents de la matrice (#111)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : SOC-02, SOC-06, PRE-01, PRE-02, PRE-03, PRE-05, STK-04, STK-05, PAN-02, PAN-03, SYN-02, INT-07, NFR-SEC-01, R32
- Contexte : la matrice du CDC (section 3) n'attribue pas les actions ci-dessous.
- Décision : attribuer les droits suivants, limités aux sites autorisés.

  | Action | Rôle proposé |
  |---|---|
  | Créer, modifier ou désactiver un plan préventif | Responsable |
  | Saisir un relevé de compteur | Responsable ou technicien, ce dernier uniquement pour un équipement lié à un OT qui lui est affecté |
  | Autoriser une correction de compteur | Responsable |
  | Consulter échéances et retards | Responsable |
  | Préparer, soumettre et traiter une demande d'achat | Magasinier |
  | Approuver ou rejeter une demande d'achat | Responsable |
  | Valider la remise en service, qui fixe la fin de l'arrêt machine | Responsable |
  | Gérer les fenêtres de production | Responsable |
  | Arbitrer un conflit de synchronisation ou un écart de stock | Responsable |
  | Dispenser d'une pièce jointe obligatoire | Responsable |
  | Lister et révoquer un appareil | Administrateur |

- Pour STK-05, la séparation confie la soumission et l'approbation à deux personnes distinctes lorsqu'elles sont disponibles. Si aucune autre personne habilitée sur le site n'est disponible pour assurer cette séparation, y compris en cas d'absence temporaire, une personne qui cumule les rôles de magasinier et de responsable maintenance peut approuver sa propre demande. Elle indique le motif de l'indisponibilité, conservé dans l'historique d'audit de la demande. Cette règle est intégrée au CDC par le ticket `cdc-change` [#126](https://github.com/MohamedMBG/Siyana/issues/126).
- Alternatives écartées : attribution à plusieurs rôles par défaut (droits trop larges) ; nouveaux rôles (hors CDC).
- Conséquences : la matrice du CDC (section 3) et du planning (section 4) contient ces lignes ; R32 vérifie chaque refus. Un cumul de rôles explicite reste possible.
- Condition de réexamen : organisation de terrain différente.

### ADR-012 — Origine du taux horaire (#112)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : PIL-02, R17
- Contexte : un taux est copié dans chaque temps validé, sans source définie.
- Décision : un taux de référence unique en MAD, modifié par l'administrateur dans les paramètres métier, avec audit. Il est copié à la validation et ne modifie pas l'historique.
- Alternatives écartées : taux par technicien (donnée personnelle et saisie supplémentaires) ; référence externe (dépendance).
- Conséquences : R17 modifie le taux et vérifie que les coûts validés ne changent pas.
- Condition de réexamen : coût par qualification demandé par l'encadrant.

### ADR-013 — Corrections après clôture (#113)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : INT-07, INT-08, PIL-02, STK-06
- Contexte : la règle de la section 6 du planning n'a pas d'identifiant ; INT-08 concerne un OT `Termine`.
- Décision : rattacher la correction à INT-07, distincte de la réouverture. Le responsable corrige avec motif ; une version et un audit sont créés, l'OT reste `Cloture` et les agrégats sont recalculés. Une quantité se corrige par contre-mouvement.
- Alternatives écartées : étendre INT-08 (change son sens) ; nouvel identifiant (changement du CDC).
- Conséquences : un critère d'acceptation est ajouté à INT-07 et son estimation est révisée.
- Condition de réexamen : charge incompatible avec le sprint 5.

### ADR-014 — Relevé de compteur hors ligne (#114)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : PRE-02, MOB-04, R20
- Contexte : la section 9.1 du planning permet le relevé hors ligne, MOB-04 ne le cite pas.
- Décision : le rattacher à PRE-02. La déclaration locale garde sa date observée et le serveur la contrôle ; un relevé rejeté ne déclenche rien.
- Alternatives écartées : l'ajouter à MOB-04 (change son critère) ; le retirer (changement du CDC).
- Conséquences : R20 est joué en ligne et après synchronisation ; l'estimation de PRE-02 est révisée.
- Condition de réexamen : charge incompatible avec le sprint 4.

### ADR-015 — Passage de R37 par étapes (#115)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : SOC-03, SOC-05, STK-06, INT-07, R37
- Contexte : R37 est demandé à G3, alors que STK-06 relève du sprint 4 et INT-07 du sprint 5.
- Décision : vérifier création et affectation à G3, correction de stock à G4 et clôture à G5, puis rejouer R37 complet à G5. L'ordre de livraison ne change pas.
- Alternatives écartées : avancer STK-06 et INT-07 au sprint 3, déjà surchargé.
- Conséquences : la porte G3 du planning et le plan de tests sont corrigés après acceptation.
- Condition de réexamen : livraison anticipée des prérequis.

### ADR-016 — Arrondi des quantités et des coûts (#117)
- Date : 2026-11-30
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-04
- Exigences concernées : STK-01, STK-02, PIL-02, R17, R36
- Contexte : le planning demande un arrondi défini, sans précision ni étape de calcul.
- Décision : quantités à 3 décimales au plus, temps en minutes entières, prix, taux et montants en MAD à 2 décimales. Une saisie plus précise est refusée. Le montant de chaque mouvement ou temps validé est arrondi une fois (`HALF_UP`) et conservé ; les totaux additionnent ces montants. Un contre-mouvement reprend l'opposé exact du montant conservé.
- Alternatives écartées : arrondir seulement le total (le détail peut différer du total affiché).
- Conséquences : le jeu de référence reste inchangé (2 400, 360 et 2 760 MAD) ; un cas d'arrondi est ajouté aux tests.
- Condition de réexamen : unité ou tarif exigeant plus de décimales.

### ADR-017 — PME fictive et dispenses de terrain (#133)

- Date : 2026-12-08
- Statut : acceptée
- Décideurs : équipe projet et encadrant. L’accord de l’équipe et la confirmation de l’accord de l’encadrant ont été communiqués par l’équipe le 8 décembre 2026. [#133](https://github.com/MohamedMBG/Siyana/issues/133)
- Exigences concernées : cadrage du sprint 1, tickets #4 et #5.
- Contexte : aucun entretien métier autorisé, aucune diffusion du questionnaire et aucune réponse ou observation d’atelier.
- Décision : l’équipe et l’encadrant approuvent la PME fictive de conditionnement comme référence et accordent les dispenses d’entretien métier et de diffusion du questionnaire. Le questionnaire préparé reste dans le dossier.
- Alternative examinée : mener l’entretien et diffuser le questionnaire par un canal autorisé pour confronter le scénario aux pratiques d’une PME réelle.
- Conséquences : les processus décrits reposent sur des hypothèses. La décision clôt le volet terrain du sprint 1. La validation du CDC et l’arbitrage du calendrier restent des décisions distinctes à G1. L’estimation de 609 h exclut le sprint 1.
- Condition de réexamen : l’encadrant demande une vérification de terrain ou pose une condition à l’une des dispenses.

### ADR-018 — Versions du socle backend (#9)

- Date : 2026-12-12
- Statut : remplacée par ADR-029
- Décideurs : validation donnée pour la tranche SOC-04 du lot [#9](https://github.com/MohamedMBG/Siyana/issues/9).
- Exigences concernées : SOC-04, NFR-QUAL-01, R39.
- Contexte : le planning retient Java 21, Spring Boot, Maven, PostgreSQL, JPA et Flyway. Le socle doit être reproductible en local et en CI.
- Décision : utiliser le JDK 21, Spring Boot 4.1.3 et le wrapper Maven 3.3.4 avec Maven 3.10.3 et contrôle SHA-256 de la distribution. Spring Boot fixe notamment Hibernate ORM 7.4.15.Final, Flyway 12.4.0 et le pilote JDBC PostgreSQL 42.7.14. Le serveur de référence pour le test d’intégration est PostgreSQL 17.12. La CI exécute `clean verify` sur chaque PR vers `main`. [Configuration Spring Boot](https://docs.spring.io/spring-boot/4.1/system-requirements.html) · [Versions Maven](https://maven.apache.org/docs/history.html) · [Versions PostgreSQL](https://www.postgresql.org/support/versioning/)
- Dépendances d’exécution : Spring Boot fournit le serveur HTTP et l’intégration JPA, Flyway Community applique les migrations et pgJDBC connecte le backend à PostgreSQL. Spring Boot et Flyway Community utilisent Apache 2.0, pgJDBC utilise BSD-2-Clause. Les trois projets sont maintenus. Le JAR exécutable contenant leurs bibliothèques pesait 52,4 Mo lors de la vérification locale. [Publication Spring Boot](https://spring.io/blog/2026/11/20/spring-boot-4-1-3-available-now/) · [Flyway Community](https://github.com/flyway/flyway) · [Licence pgJDBC](https://jdbc.postgresql.org/license/)
- Alternatives écartées : Maven installé séparément, qui laisse varier la version selon le poste, et base en mémoire pour le test, qui ne vérifie pas les migrations sur le moteur cible.
- Conséquences : le test démarre avec une instance PostgreSQL jetable. Flyway applique et trace les migrations au démarrage, puis Hibernate valide le schéma.
- Condition de réexamen : correctif de sécurité, fin de maintenance d’une version ou incompatibilité constatée en CI.

### ADR-019 — Portes qualité du backend en CI (#139)

- Date : 2026-12-12
- Statut : proposée
- Décideurs : développeurs A et B, accord à donner lors de la revue de la [PR #142](https://github.com/MohamedMBG/Siyana/pull/142).
- Exigences concernées : NFR-QUAL-01, NFR-SEC-03, R39.
- Contexte : le planning demande des portes bloquantes dès la première PR de code. ADR-001 prévoit l'analyse des dépendances avec les premiers manifestes. Le socle ne contient encore ni module métier ni endpoint.
- Décision : `clean verify` échoue sur un écart de format (Spotless 3.12.0 avec google-java-format 2.0.0, style AOSP), sur un avertissement du compilateur (`-Xlint:all` et `failOnWarning`) et sur une anomalie SpotBugs (greffon Maven 4.10.5.0). Le job `backend` produit ensuite l'inventaire CycloneDX des dépendances résolues, tests compris, et l'analyse avec osv-scanner 2.7.1. Toute vulnérabilité signalée fait échouer le job, sans seuil de gravité. Le binaire est vérifié par sa somme SHA-256 avant exécution.
- Dépendances de construction : Spotless, google-java-format, le greffon SpotBugs, CycloneDX et osv-scanner utilisent Apache 2.0. SpotBugs utilise LGPL-2.1. Aucun de ces outils n'est embarqué dans le JAR. La version du greffon CycloneDX est fixée par Spring Boot.
- Le même job bloquant analyse aussi les versions résolues dans `mobile/pubspec.lock`. Le test hors ligne vérifie la détection d’un avis synthétique Maven et d’un avis synthétique Pub.
- Couverture Android au sprint 2. Le job `mobile` exige au moins 80 % des lignes exécutables de `report_store.dart`, qui écrit les brouillons et la file `pending_operations`. Le seuil reprend le plancher proposé dans `AGENTS.md`. Le contrôle échoue également si le rapport LCOV ne contient aucune ligne pour ce fichier. Étendre le périmètre à la synchronisation mobile lors de l’introduction des envois.
- Frontières entre modules : à partir du module identité, le test `NFRQUAL01_crossModuleDependenciesUseOnlyExportedTypes` utilise `jdeps` du JDK pour refuser une dépendance Java entre modules vers un type interne. `SessionService` et son exception `Rejected` sont les types exposés pour le contrôle de la session.
- Le seuil de couverture est prévu avec le premier module métier. Le contrôle des routes OpenAPI commence avec les endpoints de session. Leur suivi reste dans [#139](https://github.com/MohamedMBG/Siyana/issues/139).
- Alternatives écartées :
  - Analyse directe de `pom.xml` par osv-scanner : les versions héritées de Spring Boot ne sont pas résolues et l'analyse réussit sans contrôler les dépendances.
  - OWASP Dependency-Check : télécharge la base NVD complète et recommande une clé d'API, donc un secret de plus en CI.
- Conséquences : une vulnérabilité publiée peut bloquer une PR sans rapport avec elle, jusqu'à la mise à jour ou une exception ciblée et justifiée. L'analyse dépend de la disponibilité du service OSV. La règle de protection de `main` exige la réussite des jobs `backend` et `mobile` avant la fusion. [Règle de protection](https://github.com/MohamedMBG/Siyana/rules/27326749)
- Condition de réexamen : création du premier module métier, faux positif ne pouvant être traité par une exception ciblée, ou fin de maintenance d'un outil.

### ADR-020 — Stockage local Android G2

**Statut :** décision technique proposée pour revue G2 (#143).

Flutter 3.47.9 utilise `sqflite` pour accéder au moteur SQLite fourni par
Android et gérer les transactions et les migrations sans couche ORM. La
version verrouillée 2.4.7 est publiée par Tekartik sous licence BSD-2-Clause.
Les publications 2.4.6 et 2.4.7 de novembre et décembre 2026 attestent d’une
maintenance active. L’archive publiée de 2.4.7 pèse 81 667 octets. Cette
mesure porte sur le paquet source compressé.
[Historique des versions](https://pub.dev/packages/sqflite/versions) ·
[Licence](https://github.com/tekartik/sqflite/blob/master/sqflite/LICENSE) ·
[Archive mesurée](https://pub.dev/api/archives/sqflite-2.4.7.tar.gz)

Drift apporterait des requêtes typées et réactives, au prix d’une couche
supplémentaire pour les deux tables de cette tranche. Un canal de plateforme
vers l’API SQLite Android imposerait de maintenir le pont natif et ses tests.
[Drift](https://pub.dev/packages/drift)

Chaque compte ouvre son propre fichier SQLite dans le répertoire privé de
l’application. Le compte fictif G2 conserve le fichier historique
`siyana.db`. La migration de la version 1 renomme la file en
`pending_operations` et préserve les brouillons et UUID existants. Elle ne
renomme la file que si l’ancienne table existe : réinstaller l’APK de la
version 1 remet la version du schéma à 1 sans restaurer l’ancien nom. Le
numéro de build passe à 2 pour qu’Android refuse ce retour en arrière lors
d’une installation normale. Le schéma initial d’une nouvelle base crée
directement `pending_operations`.
Une transaction enregistre le brouillon et sa commande. Le test de rollback
provoque l’échec de l’insertion dans la file et vérifie que le brouillon
n’est pas enregistré.

La tranche de [#147](https://github.com/MohamedMBG/Siyana/pull/147) n’envoyait aucune commande : l’opération lit le brouillon
courant et une modification conserve son UUID. Depuis la tranche d’envoi
([#152](https://github.com/MohamedMBG/Siyana/pull/152)), le premier envoi
fait passer la commande à l’état `frozen` dans `pending_operations`, comme
le décrit le [dictionnaire de données](data-dictionary.md).

Les contrôles intégrés utilisent les délégués français du SDK Flutter. Le
catalogue du rapport fournit les libellés de l’écran et les messages d’état.

La base SQLite n’est pas chiffrée par l’application. Le stockage des jetons
relève du stockage sécurisé Android lors de l’intégration de la session.
`android:allowBackup="false"` exclut l’application de la sauvegarde jusqu’à
Android 11. À partir d’Android 12, il ne couvre que la sauvegarde dans le
cloud : les règles `data_extraction_rules.xml` excluent aussi les bases
SQLite du transfert d’appareil à appareil, afin que les brouillons et UUID
en attente d’un compte ne soient pas copiés sur un autre téléphone. Les
recettes R04 des 20 et 24 décembre 2026 n’ont pas vérifié cette exclusion
sur appareil.
Avant un pilote réel, vérifier l’exigence de chiffrement de la PME et les
règles d’isolation locale et de verrouillage du téléphone.
Réexaminer le choix de `sqflite` si le pilote exige un chiffrement
applicatif ou si le paquet cesse d’être maintenu.

### ADR-022 — Vérification des mots de passe et signature des JWT (#145)

- Date : 2026-12-14
- Statut : proposée
- Décideurs : développeurs A et B lors de la revue de la PR #145.
- Exigences concernées : SOC-01, NFR-SEC-02, R11, R31.
- Contexte : l’API de session vérifie des mots de passe et doit valider la signature, les dates, l’émetteur et le destinataire de ses jetons d’accès.
- Décision : conserver `spring-security-crypto` et son `BCryptPasswordEncoder`, et utiliser `spring-security-oauth2-jose` pour émettre et vérifier des JWT HS256. Spring Boot fixe les deux modules à la version 7.1.3 et Nimbus JOSE + JWT, dépendance transitive, à la version 10.9.1.
- Licence, maintenance et taille : les modules sont maintenus par le projet Spring Security et Nimbus par Connect2id, sous licence Apache 2.0. Le JAR de `spring-security-crypto` 7.1.3 téléchargé par Maven pèse 118 835 octets. Celui du module JOSE pèse 152 486 octets. Avec Spring Security Core, OAuth2 Core et Nimbus, l’ajout JOSE représente 1 734 872 octets de JAR. [Spring Security](https://spring.io/projects/spring-security) · [Nimbus JOSE + JWT](https://connect2id.com/products/nimbus-jose-jwt)
- Alternatives écartées : une implémentation locale de BCrypt et de JWT ferait porter au projet la maintenance des primitives et de la validation du format. Un fournisseur d’identité externe ajouterait un service à exploiter pour le pilote. Une signature asymétrique serait pertinente si d’autres services devaient vérifier les jetons sans partager la clé de signature.
- Conséquences : en déploiement, la clé de signature provient du gestionnaire de secrets ; sans clé configurée, l’application refuse de démarrer, ce qui évite des jetons signés par des clés différentes selon les instances. PostgreSQL permet de révoquer l’accès et le renouvellement ensemble. Les deux modules et leurs dépendances transitives entrent dans l’analyse de sécurité du backend.
- Condition de réexamen : avis de sécurité, fin de maintenance ou besoin d’un vérificateur indépendant du service de session.

### ADR-023 — Limitation des tentatives de connexion par adresse du client (#145)

- Date : 2026-12-15
- Statut : proposée
- Décideurs : développeurs A et B lors de la revue de la PR #145.
- Exigences concernées : SOC-01, NFR-SEC-02, R11.
- Contexte : NFR-SEC-02 exige qu’une série d’échecs de connexion soit limitée. Un plafond commun à tous les clients, compté avant la vérification du mot de passe, permettait à n’importe quel client anonyme d’épuiser le quota et de bloquer toutes les connexions. Un plafond par adresse électronique seule permettait aussi de bloquer un utilisateur connu par cinq mauvais mots de passe par minute.
- Décision : compter les tentatives avant la vérification du mot de passe, dans des fenêtres de 60 secondes : 20 tentatives par adresse du client, et 5 tentatives par adresse électronique normalisée depuis une même adresse du client. Une connexion réussie remet à zéro le compteur de cette adresse électronique pour cette adresse du client. L’adresse du client est l’adresse de l’homologue de la connexion HTTP. Les clés de compteur sont des empreintes SHA-256, comme auparavant.
- Alternatives écartées :
  - Ne compter que les échecs dans les compteurs existants : une suite de connexions invalides remplit toujours le plafond commun et bloque tous les utilisateurs.
  - Conserver un compteur par adresse électronique seule à côté du compteur par adresse du client : il freine une attaque répartie sur un compte, mais permet toujours de bloquer un utilisateur connu depuis une autre machine.
- Conséquences : un client ne peut plus bloquer que ses propres tentatives. Une attaque répartie sur de nombreuses adresses n’est limitée que par leur nombre et par le coût de BCrypt, y compris pour la charge processeur. Derrière un proxy inverse, les en-têtes de transfert de confiance doivent être configurés ; sinon tous les clients partagent l’adresse du proxy et donc un seul compteur. Plusieurs utilisateurs derrière une même adresse publique partagent la limite de 20 tentatives par minute.
- Condition de réexamen : mise en place du proxy inverse du déploiement, limite de 20 tentatives atteinte par des utilisateurs légitimes partageant une adresse, ou attaque répartie observée pendant le pilote.

### ADR-024 — Point de santé Actuator pour Compose (#139)

- Date : 2026-12-15
- Statut : proposée
- Décideurs : développeurs A et B, accord à donner lors de la revue de la [PR #144](https://github.com/MohamedMBG/Siyana/pull/144).
- Exigences concernées : NFR-OPS-01, NFR-QUAL-01, R39.
- Contexte : le démarrage Compose doit attendre que l'API soit prête, migrations Flyway appliquées et base joignable, avant que la CI vérifie la migration initiale. Un port HTTP ouvert ne prouve pas que l'application est prête.
- Décision : ajouter `spring-boot-starter-actuator`, dont la version est fixée par Spring Boot 4.1.3, et garder sa configuration par défaut. Seul `/actuator/health` est exposé en HTTP. Il renvoie l'état global et les noms des groupes de sondes, sans détail ni composant. Le test `NFROPS01_exposesOnlyHealthStatusOverHttp` fixe la réponse exacte et vérifie que `env`, `beans`, `configprops`, `heapdump` et `health/db` renvoient 404.
- Dépendance d'exécution : Spring Boot Actuator et Micrometer utilisent Apache 2.0. HdrHistogram est placé dans le domaine public (CC0) ou sous BSD-2-Clause. Les trois projets sont maintenus. Les bibliothèques ajoutées pèsent 2,2 Mo dans le JAR exécutable, qui pesait 54,5 Mo lors de la vérification locale du 15 décembre 2026.
- Alternatives écartées :
  - Contrôleur de santé écrit dans le projet : il refait ce que le framework fournit et ajoute un endpoint hors du contrat `/api/v1`.
  - Contrôle du seul port TCP de l'API : il réussit avant la fin du démarrage et ne vérifie pas la base.
- Conséquences : `/actuator/health` répond sans authentification sur la boucle locale de la machine Compose. Toute exposition d'un autre endpoint Actuator, ou des détails de santé, fait échouer le test.
- Condition de réexamen : besoin de métriques ou d'un autre endpoint Actuator, avis de sécurité sur Actuator ou Micrometer, ou exposition de l'API hors de la boucle locale.

### ADR-025 — Rotation des jetons de renouvellement et fenêtre de rejeu (#145)

- Date : 2026-12-17
- Statut : proposée
- Décideurs : développeurs A et B lors de la revue de la PR #145.
- Exigences concernées : SOC-01, NFR-SEC-02, R11, R31.
- Contexte : chaque renouvellement remplace le jeton de renouvellement. Une réponse perdue sur un réseau instable, ou deux renouvellements simultanés depuis deux onglets qui partagent le même cookie, ne doivent pas déconnecter le client. La revue a aussi relevé qu’un jeton déjà utilisé restait rejouable sans limite de durée tant qu’aucun de ses successeurs n’avait servi, soit jusqu’à 7 jours pour un appareil resté hors ligne après un renouvellement.
- Décision : toutes les paires émises à partir du dernier jeton utilisé restent valides jusqu’à ce que l’une d’elles serve ; les autres et leurs JWT sont alors refusés. Le dernier jeton utilisé peut être présenté de nouveau pendant 2 minutes après sa première utilisation (`renewed_at`) ; un rejeu ne prolonge pas cette fenêtre. Au-delà, le serveur répond 401 `SESSION_REJECTED`.
- Alternatives écartées :
  - Aucun délai de rejeu : une réponse perdue ou un second onglet déconnecte l’utilisateur.
  - Rejeu sans limite de durée : un jeton divulgué reste utilisable jusqu’à l’échéance de la session.
  - Nombre de rejeux limité sans durée : un jeton divulgué reste utilisable plusieurs jours.
  - Révocation de la session au rejeu d’un jeton périmé : un nouvel essai légitime mais tardif fermerait la session ; la détection de réutilisation n’est pas exigée par le CDC.
- Conséquences : un client qui rejoue son ancien jeton plus de 2 minutes après son utilisation doit se reconnecter en ligne ; le mobile suspend alors ses envois et conserve ses brouillons (CDC, section 9). Chaque renouvellement ajoute une ligne à `session_refresh_tokens`, soit au plus environ 1 000 lignes par semaine pour une session renouvelée toutes les 10 minutes sans interruption. Ces lignes sont supprimées avec leur session ; aucune purge planifiée n’est livrée, l’exploitation supprime les sessions échues d’après `refresh_until`.
- Condition de réexamen : sessions légitimes refusées après un nouvel essai tardif pendant le pilote, volume de `session_refresh_tokens` qui pèse sur l’exploitation, ou gestion des appareils prévue au sprint 9.

### ADR-026 — Stockage des jetons de session Android (#149)

La session Android doit survivre au redémarrage pendant la fenêtre hors ligne
prévue par ADR-005. Le technicien doit pouvoir réessayer une déconnexion après
une erreur réseau (SOC-01, R11, R31).

Le projet utilise `flutter_secure_storage` 11.2.0, verrouillé dans
`pubspec.lock`. Le stockage Android chiffre les données avec AES-GCM et
protège la clé avec Android Keystore. Les jetons sont enregistrés ensemble
pour chaque origine du serveur. La dépendance est maintenue, sous licence BSD
à trois clauses, et son archive publiée pèse 385 215 octets. Un pont natif
vers Android Keystore ferait porter au projet l’entretien du chiffrement,
du stockage et des migrations.
[Paquet publié](https://pub.dev/packages/flutter_secure_storage/versions/11.2.0)

Les préférences de l’application sont exclues de la sauvegarde et du transfert
Android. Le changement de compte attend la révocation de la session précédente.
Une erreur transitoire laisse les jetons disponibles pour réessayer, même après
la fermeture de l’accès hors ligne. Les brouillons et la file SQLite restent
disponibles à la prochaine connexion de leur compte.

Réexaminer ce choix si un avis de sécurité concerne la dépendance, si sa
maintenance prend fin ou si le pilote exige un verrouillage local supplémentaire.

### ADR-027 — Notes textuelles additives au jalon G2 (#155)

- Date : 2026-12-19
- Statut : acceptée
- Décideurs : développeurs A et B, accord donné hors GitHub le 2026-12-15 ; aucune approbation n’est enregistrée sur GitHub. L’option 3 est implémentée sur `main` depuis [#151](https://github.com/MohamedMBG/Siyana/pull/151) et intégrée au pilote Android par [#152](https://github.com/MohamedMBG/Siyana/pull/152).
- Exigences concernées : SYN-02, MOB-05, INT-06, R05, R07.
- Contexte : le rapport G2 contient du texte libre. Entre sa saisie hors ligne et sa réception, une autre intervention peut modifier la version de l’OT.
- Décision : appliquer l’option 3 de [#155](https://github.com/MohamedMBG/Siyana/issues/155). Le serveur ajoute une note valide et autorisée avec un nouvel `operationId`, y compris sur une version de base ancienne. L’ajout laisse la version de l’OT inchangée. Les modifications structurées du rapport INT-06 restent soumises au contrôle de version prévu au CDC §9.7.
- Alternatives écartées : traiter la note G2 comme un champ structuré ferait rejeter les ajouts indépendants sur une version ancienne. Étendre la règle additive au rapport structuré supprimerait le contrôle de version requis pour ces modifications.
- Conséquences : chaque note produit sa propre entrée de journal. Un rejeu identique conserve l’accusé et les dates d’origine. Le serveur rejette la réutilisation d’un identifiant avec une autre commande.
- Condition de réexamen : préciser le classement de chaque nouveau champ lors de l’introduction du rapport structuré INT-06.

### ADR-028 — Socle et vérifications du back-office web (#146)

- Date : 2026-12-20
- Statut : proposée
- Décideurs : développeurs A et B, accord à donner lors de la revue de la [PR #146](https://github.com/MohamedMBG/Siyana/pull/146).
- Exigences concernées : NFR-QUAL-01, NFR-SEC-03, R39.
- Contexte : les tickets #10 et #140 demandent un socle React et TypeScript reproductible en local et en CI.
- Décision : utiliser Node.js 24.19.0, TypeScript 6.0.3 et Vite 8.4.2. Le job web installe les versions du verrou npm, analyse les dépendances, vérifie les types et le lint, exécute les tests et compile le site de production.
- Dépendances d’exécution : React 19.3.1 fournit les composants et React DOM 19.3.1 les monte dans le navigateur. Les deux paquets sont maintenus et sous licence MIT. Le registre npm indique respectivement 178 663 et 8 067 632 octets décompressés. [React](https://www.npmjs.com/package/react/v/19.3.1) · [React DOM](https://www.npmjs.com/package/react-dom/v/19.3.1)
- Alternatives écartées : une page HTML seule ne fournirait pas le socle React demandé. Un framework de rendu serveur ajouterait un serveur web applicatif au socle.
- Conséquences : `npm ci` reproduit l’installation depuis une copie propre. Le job web échoue si `npm audit` signale une dépendance vulnérable, y compris parmi les dépendances de développement. [Documentation npm audit](https://docs.npmjs.com/cli/v11/commands/npm-audit/)
- Condition de réexamen : avis de sécurité, fin de maintenance ou incompatibilité entre les versions épinglées.

### ADR-029 — Correctif Spring Boot 4.1.4 pour l’avis Tomcat GHSA-hjgg-fgrg-v37h

- Date : 2026-12-22
- Statut : proposée
- Décideurs : développeurs A et B, accord à donner lors de la revue de la PR qui applique ce correctif.
- Exigences concernées : NFR-SEC-03, SOC-04, NFR-QUAL-01, R39.
- Contexte : l’analyse des dépendances en CI signale l’avis critique [GHSA-hjgg-fgrg-v37h](https://osv.dev/GHSA-hjgg-fgrg-v37h) (CVE-2026-118028, CVSS 9.1) sur `tomcat-embed-core` 11.0.27, fourni par Spring Boot 4.1.3. Les versions de Tomcat 11 antérieures à 11.0.29 sont concernées. Le job `backend` échoue. ADR-018 prévoit un réexamen en cas de correctif de sécurité.
- Décision : passer à Spring Boot 4.1.4, qui fournit Tomcat 11.0.30, Hibernate ORM 7.4.18.Final, Flyway 12.4.0 et le pilote JDBC PostgreSQL 42.7.15. Le JDK 21, le wrapper Maven 3.3.4, Maven 3.10.3 et PostgreSQL 17.12 restent ceux d’ADR-018. [Publication Spring Boot 4.1.4](https://github.com/spring-projects/spring-boot/releases/tag/v4.1.4)
- Alternatives écartées : fixer `tomcat.version` à 11.0.29 en gardant Spring Boot 4.1.3, qui écarte Tomcat de la combinaison testée par Spring Boot et impose de retirer la surcharge plus tard ; ignorer l’avis dans le scanner, ce qui laisse la faille en place.
- Conséquences : un seul numéro de version change dans `backend/pom.xml`. Les autres versions gérées par Spring Boot suivent la publication corrective 4.1.4.
- Condition de réexamen : nouvel avis de sécurité, fin de maintenance de Spring Boot 4.1 ou incompatibilité constatée en CI.

### ADR-030 — Identifiant de compte dans les réponses de session (#136)

- Date : 2026-12-23
- Statut : proposée
- Décideurs : développeurs A et B, accord à donner lors de la revue de la [PR #148](https://github.com/MohamedMBG/Siyana/pull/148).
- Exigences concernées : SOC-01, R11.
- Contexte : le navigateur partage le cookie de renouvellement entre tous les onglets. Après une connexion d’un autre compte dans un autre onglet, un renouvellement peut rendre la session de cet autre compte, et une déconnexion peut la révoquer. Le client web doit donc connaître le compte d’une session renouvelée avant de l’utiliser ou de la fermer. Le contrat déclare le jeton d’accès opaque pour les clients.
- Décision : les réponses de connexion et de renouvellement, web et mobile, contiennent `accountId`, l’UUID du compte de la session. Le client web refuse une réponse de session sans identifiant valide. Il compare l’identifiant avant d’utiliser un renouvellement ou d’appeler la déconnexion. S’il diffère, il efface la session locale sans révoquer celle de l’autre compte. Une connexion web réussie révoque la session du cookie qu’elle remplace, qui resterait sinon valide sans détenteur jusqu’à son expiration. Les onglets exécutent la connexion, le renouvellement suivi du rechargement et la vérification suivie de la déconnexion sous un même verrou du navigateur (API Web Locks), pour qu’aucune requête de session d’un autre onglet ne s’intercale.
- Alternatives écartées : lire la revendication `sub` du jeton d’accès, ce qui contredit le contrat opaque et fige le format du jeton ; ne pas vérifier le compte, ce qui laisse un onglet afficher ou révoquer la session d’un autre compte.
- Conséquences : l’ajout est compatible. Le client mobile actuel ignore le champ. Chaque requête du client web échoue après 15 secondes sans réponse complète, afin qu’une requête bloquée ne retienne pas le verrou des autres onglets. Le serveur reste seul juge de l’authentification.
- Condition de réexamen : changement du contrat de session ou utilisation de l’identifiant par le client mobile pour isoler ses données locales.

### ADR-031 — Rôles et administration des comptes (#161)

- Date : 2026-12-24
- Statut : acceptée
- Décideurs : Mohamed BAGHDAD (développeur A), décision du 2026-12-24 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests). Aucune revue du développeur B n’est enregistrée. La décision est mise en œuvre par [#165](https://github.com/MohamedMBG/Siyana/pull/165), [#166](https://github.com/MohamedMBG/Siyana/pull/166) et [#167](https://github.com/MohamedMBG/Siyana/pull/167).
- Exigences concernées : SOC-02, SOC-03, NFR-SEC-01, R03, R32.
- Contexte : la section 3 du CDC définit six fonctions cumulables, réserve la gestion des comptes, des rôles et des sites à l’administrateur, précise que le rôle administrateur technique n’accorde pas les droits métier et limite les droits aux sites autorisés.
- Décision : la table `roles` contient six codes fixes : `ADMIN`, `MAINTENANCE_MANAGER`, `TECHNICIAN`, `OPERATOR`, `STOREKEEPER` et `MANAGEMENT`. `user_roles` les cumule. Le serveur relit les rôles en base à chaque requête protégée : un retrait s’applique aux sessions déjà ouvertes. Les opérations d’administration des comptes, des rôles, des sites et des lignes portent sur tout le déploiement, qui sert une seule PME (planning, section 8) ; un site nouveau n’a pas encore de périmètre. Un appelant sans le rôle `ADMIN` reçoit `403 ACCESS_DENIED`. `ADMIN` n’accorde aucun droit métier : les lectures et actions métier sont filtrées par les sites affectés au compte, et un objet métier hors périmètre est traité comme introuvable. La lecture de la structure des sites et des lignes (`GET /api/v1/sites`) demande au moins un rôle, `ADMIN` compris au titre de la configuration des fiches (CDC, section 3) ; elle reste limitée aux sites affectés, et un compte sans rôle reçoit `403 ACCESS_DENIED`, même s’il a un site affecté. Le dernier administrateur actif ne peut pas perdre le rôle `ADMIN` (`409 LAST_ADMINISTRATOR`).
- Alternatives écartées : porter les rôles dans le JWT, ce qui retarderait un retrait jusqu’à l’expiration du jeton ; limiter l’administrateur à ses sites, ce qui l’empêcherait de créer un site ; une matrice de permissions configurable, non demandée par le CDC.
- Conséquences : chaque requête protégée lit les rôles du compte. Des retraits concurrents du rôle `ADMIN` sont sérialisés par un verrou sur les lignes des administrateurs. Une affectation ne réécrit pas les rôles conservés. Une future désactivation de compte devra prendre le même verrou, car un compte désactivé ne compte pas comme administrateur. La création des comptes et du premier administrateur relève de SOC-07 (#45).
- Condition de réexamen : plusieurs PME par déploiement, ou mesure NFR-PERF-01 montrant que la lecture des rôles dépasse l’objectif de latence.

### ADR-032 — Développement en solo et revue des pull requests

- Date : 2026-12-24
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-24.
- Exigences concernées : NFR-QUAL-01, porte G2 ([#8](https://github.com/MohamedMBG/Siyana/issues/8)).
- Contexte : les règles de contribution exigent l’approbation de chaque pull request par l’autre développeur. Le développeur B n’a enregistré aucune revue ni aucun commentaire sur GitHub. La porte G2 et les pull requests du sprint 3 restaient bloquées sans relecteur.
- Décision : à partir du 2026-12-24, Mohamed BAGHDAD développe seul. Chaque pull request garde ses contrôles. L’auteur relit tout le diff et remplit la liste de contrôle du relecteur dans la pull request. Les tests automatisés de non-régression et les six vérifications CI requises (`conventions`, `secret-scan`, `backend`, `mobile`, `compose`, `web`) doivent réussir. Les conversations sont résolues avant une fusion par squash. Une revue outillée reste indicative et ne compte pas comme approbation. Mohamed BAGHDAD peut accepter seul une décision « proposée » dont l’accord devait être donné en revue, en indiquant la date. Aucun document ne présente une revue du développeur B qui n’a pas eu lieu.
- Hors du champ de cette décision : l’accord de l’encadrant reste requis pour tout changement du CDC ou du périmètre, et toute exigence de l’encadrant sur les revues s’applique en plus de ces règles.
- Alternatives écartées : bloquer les fusions jusqu’à une revue du développeur B, ce qui arrête le projet ; demander à l’encadrant de relire chaque pull request, ce qui dépasse le point hebdomadaire prévu.
- Conséquences : le planning suppose deux développeurs (section 14.1). Le travail du développeur B (mobile, web, analyse d’anomalies) revient au développeur A. L’effet sur la capacité et le calendrier n’est pas encore évalué : il sera présenté à l’encadrant, et aucune réduction de périmètre n’est décidée ici. La règle de dette zéro et les portes qualité restent inchangées.
- Condition de réexamen : arrivée ou retour d’un second développeur, ou demande de l’encadrant.

### ADR-033 — Priorité, modèle de l’OT et périmètre de site de la synchronisation (#52, #164)

- Date : 2026-12-24
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision prise le 2026-12-24 selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests).
- Exigences concernées : INT-03, SOC-02, NFR-SEC-01, R02, R03.
- Contexte : INT-03 demande un OT correctif ou préventif avec une priorité et une échéance, et précise qu’un OT préventif peut exister sans DI. Le CDC exige une priorité sans en lister les niveaux : la section 8 mentionne une priorité « critique » et les maquettes, non validées, affichent « Haute ». SOC-02 interdit à un technicien d’accéder à l’OT d’un autre site, et la section 3 étend ce contrôle aux endpoints de synchronisation. La projection pilote `sync_work_order` du jalon G2 ne porte aucun site.
- Décision :
  1. La priorité d’un OT a exactement quatre niveaux : `LOW`, `NORMAL`, `HIGH` et `CRITICAL` (Basse, Normale, Haute, Critique). Une priorité critique ne déclare pas un arrêt de production (CDC, section 8).
  2. La table `work_orders` (V7) porte le type `CORRECTIVE` ou `PREVENTIVE`, la priorité, l’échéance UTC, l’état `NEW` (« Nouveau »), la version, l’auteur tiré de la session et la date d’enregistrement serveur. Le site est repris de l’équipement ; la clé étrangère composite `(equipment_id, site_id)` vers `equipment (id, site_id)` garantit qu’un OT porte toujours le site de sa machine. Aucune colonne ne désigne une DI : INT-01 et INT-02 ne sont pas livrées, et un OT existe sans DI. Seul le rôle `MAINTENANCE_MANAGER` crée un OT (`POST /api/v1/work-orders`) et le lit (`GET /api/v1/work-orders/{workOrderId}`) ; le technicien reçoit ses OT affectés par la synchronisation.
  3. Un OT ou un équipement d’un site non affecté au compte est traité comme inexistant : `404 WORK_ORDER_NOT_FOUND` ou `404 EQUIPMENT_NOT_FOUND`, avec la même réponse qu’un identifiant inconnu. La création contrôle le site et insère l’OT dans une seule instruction, qui verrouille en partage la ligne d’affectation du site : un retrait concurrent attend la fin de l’insertion, ou la fait refuser s’il est validé avant.
  4. Chaque lecture et chaque commande de synchronisation sur `sync_work_order` exige que l’OT existe dans `work_orders` et que son site soit affecté au compte. Chaque lecture reste une seule requête, pour garder un snapshot cohérent ; la commande verrouille l’affectation comme la création. Une clé étrangère `NOT VALID` relie `sync_work_order.id` à `work_orders.id` : toute nouvelle ligne du pilote désigne un OT réel. Les lignes G2 antérieures sans OT restent en place, car leurs notes et leurs reçus les référencent, mais sortent de tout périmètre de site. La colonne `version` de `sync_work_order` reste celle des accusés de synchronisation.
- Alternatives écartées : trois niveaux (Basse, Normale, Haute), qui ne nomment pas la priorité critique de la section 8 ; une échelle numérique, sans libellé pour l’interface ; répondre `403` hors périmètre, ce qui révélerait l’existence de l’OT ; ajouter un site à `sync_work_order`, ce qui dupliquerait celui de l’OT ; valider la clé étrangère ou supprimer les lignes G2 sans OT, ce qui ferait échouer la migration d’une base pilote existante ou effacerait ses notes et reçus.
- Conséquences : `scripts/seed-g2-pilot.sh` crée le site, la ligne, la machine, l’OT, l’affectation et le rôle `TECHNICIAN` du technicien fictif ; relancé sur une base pilote existante, il rattache la ligne G2 à son OT. Un retrait de site masque aussitôt l’OT et ses notes. Après une réaffectation, un nouveau chargement initial les restitue ; le curseur déjà avancé ne les renvoie pas. L’événement de purge ciblé d’un retrait d’accès relève de la suite du CDC (section 9.5). Les modules `workorders` et `sync` lisent `equipment` et `user_sites` en SQL afin que le contrôle et l’accès forment une seule instruction. INT-05 élargira la contrainte d’état.
- Condition de réexamen : fusion de la projection pilote dans `work_orders` par INT-04 et MOB-01, ou CDC validé qui fixe d’autres niveaux de priorité.

### ADR-034 — Comptes, mots de passe temporaires et premier administrateur (#45)

- Date : 2026-12-24
- Statut : acceptée
- Décideurs : Mohamed BAGHDAD (développeur A), décision du 2026-12-24.
- Exigences concernées : SOC-07, NFR-SEC-02, R31.
- Contexte : SOC-07 demande la création des comptes, un mot de passe temporaire et sa réinitialisation par l’administrateur ; le mot de passe temporaire doit être changé à la première connexion et n’apparaître dans aucun journal. Une installation vide n’a aucun compte, donc aucun administrateur pour créer les suivants (ADR-031).
- Décision :
  - Premier administrateur : au démarrage, si la table des comptes est vide et que `SIYANA_BOOTSTRAP_ADMIN_EMAIL` et `SIYANA_BOOTSTRAP_ADMIN_PASSWORD` sont renseignées, le backend crée un compte actif avec le rôle `ADMIN` et ce mot de passe, marqué temporaire. Dès qu’un compte existe, les variables sont ignorées. Un verrou consultatif PostgreSQL pris dans la transaction de création garantit qu’au plus un compte est créé si plusieurs instances démarrent ensemble. Une adresse invalide, un mot de passe hors politique ou une seule variable renseignée empêche le démarrage, avec un message qui nomme la variable sans sa valeur.
  - Création et réinitialisation : `POST /api/v1/admin/accounts` crée un compte actif sans rôle ni site, et `POST /api/v1/admin/accounts/{accountId}/password-reset` remplace le mot de passe d’un compte. Dans les deux cas, le serveur génère avec `SecureRandom` un mot de passe temporaire de 20 caractères URL-safe (120 bits), le renvoie une seule fois à l’administrateur avec `Cache-Control: no-store`, ne conserve que son empreinte BCrypt et ne le journalise pas. La réinitialisation révoque toutes les sessions ouvertes du compte dans la même instruction SQL.
  - Changement obligatoire : la connexion avec un mot de passe temporaire réussit et les réponses de connexion et de renouvellement portent `passwordChangeRequired`. Tant que `must_change_password` est vrai, le service de session refuse toute route protégée avec `403 PASSWORD_CHANGE_REQUIRED` ; le contrôle est central, aucune route ne peut l’oublier. `POST /api/v1/auth/password` vérifie le mot de passe actuel hors transaction, compte les tentatives dans les compteurs de connexion du compte et de l’adresse du client (ADR-023), puis enregistre le nouveau mot de passe, lève l’obligation et révoque les autres sessions du compte ; la session appelante reste valide. Un mot de passe actuel incorrect renvoie `400 CURRENT_PASSWORD_INVALID`.
  - Politique de mot de passe : un nouveau mot de passe est non vide, compte de 12 à 72 caractères et au plus 72 octets en UTF-8, limite de BCrypt ; il diffère du mot de passe actuel. Sinon `400 PASSWORD_POLICY`. Les mots de passe existants restent acceptés à la connexion.
- Alternatives écartées :
  - Commande ponctuelle en ligne de commande pour créer le premier administrateur : elle ajoute une procédure manuelle hors de Docker Compose et une seconde manière de démarrer l’application.
  - Mot de passe temporaire saisi par l’administrateur : il le connaîtrait et pourrait le réutiliser, et sa qualité dépendrait de la saisie.
  - Réinitialisation en libre-service par courriel : le CDC ne la demande pas et elle exigerait un service d’envoi de courriels.
- Conséquences : l’administrateur transmet le mot de passe temporaire à l’utilisateur hors de l’application. Une réponse perdue ne peut pas être relue ; il faut réinitialiser de nouveau. Les variables d’amorçage sont des secrets du fichier `.env` privé ou du gestionnaire de secrets ; Spring interprétant `${` comme une référence de propriété, le mot de passe d’amorçage ne contient pas cette séquence. Une connexion qui a vérifié l’ancien mot de passe pendant une réinitialisation peut ouvrir une session, mais celle-ci reste soumise au changement obligatoire, qui exige le mot de passe temporaire. Le back-office web propose le changement obligatoire ; l’application mobile suit [ADR-040](#adr-040--changement-obligatoire-du-mot-de-passe-dans-lapplication-mobile-45).
- Condition de réexamen : exigence de réinitialisation en libre-service ou d’expiration des mots de passe temporaires, fournisseur d’identité externe, ou mot de passe temporaire perdu de façon répétée pendant le pilote.

### ADR-035 — Trace d’audit métier (#44)

- Date : 2026-12-24
- Statut : acceptée
- Décideurs : Mohamed BAGHDAD (développeur A), décision du 2026-12-24.
- Exigences concernées : SOC-05, SOC-03, R37.
- Contexte : SOC-05 demande qu’une affectation, une clôture ou une correction de stock garde son auteur et sa date, et la section 11 du CDC demande l’audit des actions sensibles. À G3, R37 vérifie la création des comptes, des sites et des lignes et les affectations (ADR-015) ; la correction de stock (G4) et la clôture (G5) viendront avec STK-06 et INT-07.
- Décision : la table `audit_events` conserve, pour chaque changement, l’auteur, l’action, le type et l’identifiant de la ressource, la date du serveur et un résumé JSON de l’état obtenu. Le service exporté `AuditTrail` du module `identity` écrit l’événement dans la transaction du changement : il refuse d’être appelé hors transaction, un changement annulé ne laisse aucun événement et un changement validé a toujours le sien. L’auteur est le compte de la session, jamais une valeur du corps. La date vient de l’horloge de l’application, en UTC et à la microseconde. Le résumé ne contient ni mot de passe, ni empreinte, ni jeton. Des déclencheurs refusent la modification, la suppression et la troncature des événements. Sont enregistrées la création d’un compte et la réinitialisation de son mot de passe (SOC-07, ADR-034), la création d’un site et d’une ligne, et l’affectation des rôles et des sites d’un compte. La création du premier administrateur au démarrage (ADR-034) n’est pas enregistrée : elle n’a pas de session, donc pas d’auteur, et aucun auteur n’est inventé pour elle. `GET /api/v1/admin/audit-events` renvoie les événements du plus récent au plus ancien, par pages de 1 à 100 (50 par défaut), avec un curseur `before` égal à l’identifiant du dernier événement lu. Elle est réservée au rôle `ADMIN`, car ces événements portent tous sur l’administration (ADR-031). Les futurs événements métier (affectation d’un OT, clôture, correction de stock) seront lus par leurs propres ressources métier, dans le périmètre de sites du lecteur, et non par cette route d’administration.
- Alternatives écartées : des déclencheurs qui copient chaque modification de ligne, qui ne connaissent pas l’auteur de la session et enregistrent des colonnes plutôt que l’action métier ; un journal dans les logs applicatifs, qui n’est ni transactionnel avec le changement ni interrogeable, et dont la conservation dépend de l’exploitation.
- Conséquences : chaque nouvelle opération auditée appelle `AuditTrail` dans sa transaction et documente son action dans le dictionnaire de données. Une correction se trace par un nouvel événement. Le curseur `before` sert la consultation : contrairement au journal de synchronisation (ADR-021), il ne garantit pas qu’une lecture page par page voie un événement validé après une transaction plus récente. La table grandit sans purge ; aucune durée de conservation n’est fixée à ce jour.
- Condition de réexamen : une durée de conservation ou une purge demandée par le CDC, ou une mesure NFR-PERF-01 montrant que l’écriture de l’événement dépasse l’objectif de latence.

### ADR-036 — Fiche machine (#47)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-25 selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests), pour tous les points de la décision. Aucune revue du développeur B n’est enregistrée.
- Exigences concernées : EQ-01, EQ-02, SOC-02, SOC-05, NFR-SEC-01, R34.
- Contexte : EQ-01 demande une fiche machine avec code, nom, modèle, série, criticité, état et emplacement, un code métier unique et des champs obligatoires validés, sans lister les niveaux de criticité ni les états ni les champs obligatoires. Le planning (section 8) demande un code unique par PME. La section 3 du CDC donne la gestion des fiches au responsable maintenance, la « configuration » à l’administrateur, la lecture au technicien, au magasinier et à la direction, et une « lecture minimale » à l’opérateur. Depuis V6, `equipment` ne porte que le site et la ligne ; les bases pilotes G2 contiennent déjà une machine. `GET /api/v1/equipment` sert la liste des équipements de la synchronisation mobile (ADR-033).
- Décision :
  1. La criticité a exactement trois niveaux : `HIGH`, `MEDIUM` et `LOW` (Haute, Moyenne, Faible).
  2. L’état a exactement deux valeurs : `IN_SERVICE` et `OUT_OF_SERVICE` (En service, Hors service). L’archivage reste distinct et relève d’EQ-05.
  3. L’emplacement est un texte libre obligatoire de 160 caractères au plus.
  4. Le code (32 caractères au plus), le nom (160), la criticité, l’état, l’emplacement et la ligne sont obligatoires. Le modèle (160) et le numéro de série (64) sont facultatifs, car le CDC ne les déclare pas obligatoires et une machine ancienne peut ne pas avoir de plaque lisible. Les textes sont enregistrés sans les espaces qui les entourent ; un texte vide ou contenant un caractère de contrôle est refusé en `400 INVALID_REQUEST`.
  5. Le code est unique pour toute la PME sans tenir compte de la casse (index unique sur `upper(code)`), et la casse saisie est conservée. Un doublon reçoit `409 EQUIPMENT_CODE_TAKEN`.
  6. Les routes sont sous `/api/v1/machines`, pour ne pas changer `GET /api/v1/equipment` de la synchronisation, dont la réponse et le sens restent inchangés pour le mobile. `POST /api/v1/machines` crée une fiche sur une ligne dont le site est repris ; `PUT /api/v1/machines/{machineId}` remplace les champs modifiables si la `version` envoyée est la version actuelle, sinon `409 VERSION_CONFLICT` avec `currentVersion` ; `GET /api/v1/machines/{machineId}` lit une fiche ; `GET /api/v1/machines` les liste, triées par code, avec les filtres facultatifs `siteId` et `lineId`. Le site et la ligne ne changent pas après la création.
  7. Seul `MAINTENANCE_MANAGER` crée et modifie une fiche. `ADMIN` lit les fiches de ses sites sans les créer ni les modifier (ADR-031) : la « configuration » de la section 3 est lue comme la lecture accordée pour la structure par ADR-031, et non comme la saisie. Tout compte qui détient au moins un rôle lit les fiches de ses sites ; un compte qui n’a que le rôle `OPERATOR` reçoit la lecture minimale : identifiant, site, ligne, code et nom.
  8. Une machine, ou une ligne, d’un site non affecté au compte est traitée comme inexistante : `404 EQUIPMENT_NOT_FOUND` ou `404 LINE_NOT_FOUND`, avec la réponse d’un identifiant inconnu. Un filtre sur un site ou une ligne hors périmètre, ou sur une ligne d’un autre site que le site demandé, donne une liste vide. La création et la modification verrouillent en partage la ligne d’affectation du site, comme la création d’un OT (ADR-033).
  9. La création et la modification enregistrent `EQUIPMENT_CREATED` et `EQUIPMENT_UPDATED` dans leur transaction (ADR-035), avec l’état obtenu. Ce sont des événements métier : la lecture d’administration `GET /api/v1/admin/audit-events` ne renvoie que les ressources `ACCOUNT`, `SITE` et `LINE`, ce que son contrat déclarait déjà. Aucune colonne `created_by` ou `created_at` n’est ajoutée : la trace porte l’auteur et la date serveur de chaque changement, et la date des machines pilotes est inconnue.
  10. La migration V10 remplit les machines existantes avant de rendre les colonnes obligatoires : `code` vaut l’identifiant sans tirets en majuscules, unique comme lui ; `name` reprend le plus petit nom de la machine dans `sync_work_order`, celui que la synchronisation affiche, sans espaces autour, ou à défaut le code ; `criticality` vaut `MEDIUM`, `state` `IN_SERVICE`, `location` le nom de la ligne et `version` 0. Ces valeurs sont fictives et le responsable les corrige par la modification.
- Alternatives écartées : quatre niveaux de criticité calqués sur la priorité de l’OT, que le CDC ne demande pas ; un état « archivé », qui confondrait EQ-01 et EQ-05 ; un code sensible à la casse, qui laisserait coexister `P-01` et `p-01` ; une liste sous `GET /api/v1/equipment` distinguée par ses paramètres, qui mêlerait deux contrats et changerait la route mobile ; répondre `400` à un filtre incohérent, qui révélerait qu’une ligne existe sur un autre site ; laisser `ADMIN` saisir les fiches, contraire à ADR-031 sans texte plus précis du CDC.
- Conséquences : `scripts/seed-g2-pilot.sh` renseigne la fiche de la machine fictive ; relancé sur une base pilote existante, il conserve la fiche remplie par V10. La liste des équipements de la synchronisation lit toujours le nom de `sync_work_order` ; MOB-01 la reliera à la fiche. Le déplacement d’une machine vers une autre ligne n’est pas proposé. La lecture de l’historique d’audit d’une fiche relève d’EQ-04. Le web et le mobile n’affichent pas encore les fiches.
- Condition de réexamen : CDC validé qui fixe d’autres niveaux, états ou champs obligatoires ; demande de déplacer une machine ; ou lecture de la configuration par l’administrateur précisée par l’encadrant.

### ADR-037 — Saisie, suivi et décision d’une DI (#50, #51)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-25 selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests), pour la gravité, le report de la photo et le motif de toute décision (points 1, 2 et 5). Aucune revue du développeur B n’est enregistrée. Les autres points appliquent le CDC, ADR-010, ADR-031, ADR-033 et ADR-035.
- Exigences concernées : INT-01, INT-02, SOC-02, SOC-05, NFR-SEC-01, R01.
- Contexte : INT-01 demande une DI créée en ligne avec l’équipement, le symptôme, la gravité et la présence d’un arrêt obligatoires, l’heure de l’arrêt le cas échéant et une photo facultative ; une DI incomplète est refusée et l’opérateur retrouve ses demandes, leur état, la décision, son auteur et son motif. INT-02 demande une acceptation ou un rejet motivé dont la décision conserve le responsable et le motif. La section 8 fait passer une DI de Soumise à Acceptée ou Rejetée. La section 3 réserve la création au responsable maintenance, au technicien et à l’opérateur, l’administrateur et le magasinier n’y accédant que par un rôle cumulé, et la décision au responsable maintenance. Le CDC ne liste pas les niveaux de gravité.
- Décision :
  1. La gravité a exactement quatre niveaux : `LOW`, `NORMAL`, `HIGH` et `CRITICAL` (Basse, Normale, Haute, Critique). C’est une déclaration de l’auteur : elle ne fixe ni la priorité d’un OT ni un arrêt de production.
  2. La photo facultative n’est pas livrée ici : elle exige la chaîne des pièces jointes (contrôle du type, de la taille et de l’empreinte de SYN-06, limites d’[ADR-006](#adr-006--limites-des-photos-d-10)). Aucun champ provisoire n’est ajouté. Le ticket [#50](https://github.com/MohamedMBG/Siyana/issues/50) reste ouvert pour la photo.
  3. La table `intervention_requests` (V11) porte le site repris de l’équipement, avec la clé étrangère composite `(equipment_id, site_id)` comme pour un OT (ADR-033), le symptôme (1 à 1 000 caractères sans caractère de contrôle, espaces de début et de fin retirés), la gravité, la présence d’un arrêt, l’heure UTC de l’arrêt, l’état, l’auteur et la date de soumission, l’auteur, la date et le motif de la décision, et une version. Des contraintes imposent l’heure de l’arrêt si et seulement si un arrêt est déclaré, et les trois colonnes de décision si et seulement si la DI n’est plus soumise. Le code reste dans le module `workorders`, qui regroupe DI et OT (`backend/README.md`).
  4. `POST /api/v1/intervention-requests` soumet une DI, `GET /api/v1/intervention-requests/mine` liste les DI de l’appelant et `GET /api/v1/intervention-requests/{requestId}` en lit une. Ces routes demandent l’un des rôles `MAINTENANCE_MANAGER`, `TECHNICIAN` ou `OPERATOR` : `ADMIN` et `STOREKEEPER` seuls ne suffisent pas, `MANAGEMENT` jamais. Un auteur lit ses propres DI, le responsable toutes celles de ses sites. `GET /api/v1/intervention-requests?status=` liste les DI des sites du responsable dans un état, et `POST /api/v1/intervention-requests/{requestId}/accept` et `/reject` décident ; ces trois routes sont réservées à `MAINTENANCE_MANAGER`. Chaque lecture et chaque décision est limitée aux sites affectés au compte, relus à chaque requête. Une DI hors périmètre est traitée comme inconnue (`404 REQUEST_NOT_FOUND`), un équipement hors périmètre aussi (`404 EQUIPMENT_NOT_FOUND`). La soumission et la décision verrouillent en partage les lignes d’affectation, comme la création d’un OT : un retrait de site concurrent attend leur fin, ou les fait refuser s’il est validé avant.
  5. Toute décision porte un motif non vide, acceptation comme rejet : INT-02 demande que la décision conserve le responsable et le motif, et ADR-010 rend visibles à l’opérateur la décision, son auteur et son motif, sans distinguer l’acceptation du rejet. Un motif absent ou vide est refusé en `400 INVALID_REQUEST`.
  6. Une décision ne s’applique qu’à une DI soumise, par une mise à jour conditionnelle sur l’état : de deux décisions concurrentes, une seule aboutit, l’autre reçoit `409 REQUEST_ALREADY_DECIDED`, comme toute décision sur une DI déjà décidée.
  7. La soumission, l’acceptation et le rejet écrivent `REQUEST_SUBMITTED`, `REQUEST_ACCEPTED` et `REQUEST_REJECTED` dans la trace d’audit, dans la même transaction (ADR-035). Les détails ne contiennent que des identifiants, l’état, la gravité, la présence d’un arrêt et le motif de la décision ; jamais le symptôme, texte libre.
  8. L’acceptation ne crée aucun OT et n’ouvre aucun épisode de panne : la création d’OT depuis une DI acceptée et PAN-01 sont des livraisons ultérieures.
  9. L’heure de l’arrêt est seulement exigée ou interdite selon la présence d’un arrêt : le CDC ne fixe aucune borne, et aucune tolérance sur une heure future n’est inventée.
- Alternatives écartées : motif exigé au seul rejet, comme le montre la maquette W2 non validée, ce qui laisserait une acceptation sans motif contrairement à INT-02 ; gravité confondue avec la priorité de l’OT, alors que le CDC sépare l’arrêt de la priorité (section 4) ; un module `requests`, hors de la liste des modules du backend ; un champ de photo provisoire, qui serait de la dette ; répondre `403` hors périmètre, ce qui révélerait l’existence de la DI.
- Conséquences : INT-01 reste partiel jusqu’à la photo. Les listes ne sont pas paginées : une liste renvoie toutes les DI de son périmètre. Un retrait de site masque aussitôt les DI de ce site, y compris à leur auteur. Le lien entre une DI acceptée et ses OT, et l’épisode de panne validé à l’acceptation (ADR-003), ajouteront leurs colonnes par une nouvelle migration.
- Condition de réexamen : livraison de SYN-06 (photo), CDC validé qui fixe d’autres niveaux de gravité ou un motif facultatif à l’acceptation, ou mesure NFR-PERF-01 montrant qu’une liste non paginée dépasse l’objectif de latence.

### ADR-038 — Planification, affectation et transitions d’un OT (#53, #54)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décisions du 2026-12-25 prises seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests) (points 1 et 2). Les autres points précisent leur mise en œuvre. La planification (points 1, 3 à 5 et la projection du point 6) est livrée avec INT-04 ; les transitions (point 2, leurs événements et le filtre des OT annulés du point 6) suivent avec INT-05, sans autre migration.
- Exigences concernées : INT-04, INT-05, SOC-02, SOC-05, NFR-SEC-01, R02, R03.
- Contexte : INT-04 demande que le technicien reçoive l’OT planifié à sa prochaine synchronisation, et INT-05 qu’une transition interdite soit refusée par le serveur. La section 8 du CDC fixe le cycle `Nouveau`, `Planifie`, `EnCours`, `AttentePiece`, `Termine`, `Cloture` et `Annule` ; « Affecté » est un attribut et un événement, pas un état, et un OT est planifié lorsque l’affectation et la date sont définies. ADR-002 distingue l’annulation avant exécution et l’interruption après démarrage, réservées au responsable et motivées. La section 9.7 exclut la règle « la dernière date gagne » pour les statuts et les affectations. ADR-033 a gardé la projection pilote `sync_work_order` et prévu son réexamen avec INT-04.
- Décision :
  1. Un OT a un seul technicien. `PUT /api/v1/work-orders/{workOrderId}/assignment`, réservé au rôle `MAINTENANCE_MANAGER`, fixe le technicien et la date prévue en UTC et passe l’OT de `NEW` à `PLANNED`. Le technicien doit être un compte actif qui détient le rôle `TECHNICIAN` et le site de l’OT ; tout autre compte reçoit `404 TECHNICIAN_NOT_FOUND`, comme un identifiant inconnu. Le changement de technicien ou de date reste permis tant que l’OT est `PLANNED`. Dans la même transaction, la ligne `sync_work_order` de l’OT est créée ou passe au nouveau technicien : il reçoit l’OT au chargement initial suivant, par lequel commence chaque cycle de synchronisation, et l’ancien ne le reçoit plus.
  2. `POST /api/v1/work-orders/{workOrderId}/{command}` applique les transitions de G3 : `start` (`PLANNED` vers `IN_PROGRESS`), `wait-for-part` (`IN_PROGRESS` vers `WAITING_PART`) et `resume` (`WAITING_PART` vers `IN_PROGRESS`) par le technicien affecté ; `cancel` (`NEW` ou `PLANNED` vers `CANCELLED`) et `interrupt` (`IN_PROGRESS` ou `WAITING_PART` vers `CANCELLED`, travaux conservés) par le responsable, avec un motif de 1 à 1 000 caractères. La fin d’intervention (rapport INT-06), le retour et la clôture (INT-07) ne sont pas livrés : une commande inconnue reçoit `400 INVALID_REQUEST` et toute autre transition `409 TRANSITION_NOT_ALLOWED`, sans modification. La commande fixe le rôle exigé, contrôlé avant la lecture du corps. Un technicien qui vise un OT qui ne lui est pas affecté, ou d’un site non affecté, reçoit `404 WORK_ORDER_NOT_FOUND`, comme pour un identifiant inconnu ; la lecture d’un OT reste réservée au responsable (ADR-033).
  3. Chaque commande porte la version de l’OT sur laquelle elle a été décidée. Le serveur verrouille la ligne de l’OT et la ligne d’affectation du site de l’appelant, puis revalide et verrouille le rôle exigé de l’appelant avant de comparer la version et l’état. Un retrait concurrent du rôle validé avant ce contrôle entraîne un refus 403. Une commande acceptée augmente la version de 1. Une version périmée reçoit `409 VERSION_CONFLICT`, et les deux refus 409 renvoient `currentStatus` et `currentVersion`. De deux commandes concurrentes sur la même version, une seule réussit ; un retrait de site concurrent est attendu, puis la commande est refusée.
  4. Chaque planification et chaque transition écrit dans sa transaction un événement `AuditTrail` (ADR-035) avec l’auteur de la session et la date du serveur : `WORK_ORDER_PLANNED`, `WORK_ORDER_REASSIGNED`, `WORK_ORDER_STARTED`, `WORK_ORDER_WAITING_PART`, `WORK_ORDER_RESUMED`, `WORK_ORDER_CANCELLED` et `WORK_ORDER_INTERRUPTED`. Le motif d’une annulation ou d’une interruption n’est conservé que dans cet événement. Comme pour les fiches machines (ADR-036), la route d’administration de la trace ne les renvoie pas : `ADMIN` n’accorde aucun droit métier (ADR-031).
  5. V12 élargit la contrainte d’état aux seuls états atteignables (`NEW`, `PLANNED`, `IN_PROGRESS`, `WAITING_PART`, `CANCELLED`) et ajoute `assignee_id` et `planned_at`. Des contraintes imposent que ces deux colonnes soient renseignées ensemble, qu’un OT `NEW` n’ait pas de technicien et qu’un OT `PLANNED`, `IN_PROGRESS` ou `WAITING_PART` en ait un. Un OT annulé garde son technicien.
  6. La projection `sync_work_order` reste distincte de `work_orders`. Le module `sync` exporte `WorkOrderProjection`, appelé dans la transaction de planification : le module `workorders` n’écrit pas dans les tables de la synchronisation. Chaque planification écrit `account_id`, `equipment_id` et `equipment_name`, repris du nom de la fiche machine (V10, ADR-036) ; la colonne `version` reste celle des accusés de note. Le chargement initial et la liste des équipements écartent les OT `CANCELLED` par un filtre de lecture : les lignes restent en place, car les notes et les reçus les référencent. L’envoi des notes et le journal gardent leurs règles (ADR-027, ADR-033) : une note sur un OT annulé reste acceptée pour son technicien, et l’ancien technicien d’un OT réaffecté reçoit `404 WORK_ORDER_NOT_FOUND` et garde son brouillon pour examen (CDC §9.7).
- Alternatives écartées : une seule route de transitions avec l’action dans le corps, qui obligerait à lire le corps avant de connaître le rôle exigé ; une transition unique vers `CANCELLED` quel que soit l’état, qui effacerait la distinction d’ADR-002 et laisserait interrompre un OT démarré à l’insu du responsable ; inclure `FINISHED` et `CLOSED` dans la contrainte dès V12, alors qu’aucune commande ne les atteint ; fusionner la projection dans `work_orders`, qui changerait le chargement initial du pilote avant MOB-01 ; supprimer la ligne de projection d’un OT annulé, que référencent ses notes ; des colonnes d’auteur, de date et de motif d’annulation dans `work_orders`, qui dupliqueraient l’événement d’audit.
- Conséquences : le responsable lit le technicien, la date prévue, l’état et la version d’un OT. Le chargement initial ne porte ni l’état ni la date prévue : MOB-01 étendra la projection. Les commandes de transition hors ligne du technicien passeront par la synchronisation avec MOB-04 ; d’ici là, ces routes servent en ligne. L’événement de purge ciblé d’une réaffectation relève de SYN-04 : un appareil qui a déjà l’OT le garde jusqu’à son chargement initial suivant. La lecture de l’historique d’un OT, motifs compris, dans le périmètre de site du lecteur, n’est pas livrée. Un renommage de la machine atteint la projection à la planification suivante de l’OT.
- Condition de réexamen : MOB-01 (fusion ou extension de la projection, réexamen d’ADR-033 reporté à ce ticket), MOB-04 (transitions hors ligne), INT-06 et INT-07 (états terminé et clôturé), ou besoin de plusieurs techniciens par OT.

### ADR-039 — Enregistrement de l’appareil et contenu du chargement initial (#61, #62)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A) a retenu le 2026-12-25, selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests), l’ordre des tranches : l’enregistrement de l’appareil et le contenu du chargement initial d’abord, les checklists ensuite. Il a accepté les points 1 à 6 le 2026-12-25 et le point 7 le 2026-12-26, selon ADR-032.
- Exigences concernées : SYN-01, MOB-01, MOB-07, SOC-02, NFR-SEC-01, R02, R40.
- Contexte : le CDC (section 9.5) prévoit pour le premier chargement une authentification en ligne, l’enregistrement de l’appareil et un snapshot cohérent des données autorisées avec un curseur de départ ; une limite dépassée est annoncée, jamais tronquée en silence. MOB-01 demande que les OT affectés, leurs équipements et leurs checklists soient présents sur le téléphone. Le chargement G2 ne porte que l’identifiant de l’OT, la version des accusés et le nom de la machine (conséquences d’[ADR-038](#adr-038--planification-affectation-et-transitions-dun-ot-53-54)). Les checklists n’existent pas encore côté serveur (INT-06, PRE-01).
- Décision :
  1. `PUT /api/v1/sync/devices/{deviceId}`, sans corps, enregistre l’appareil pour le compte de la session et répond `204`. L’identifiant est l’UUID canonique que l’application crée une fois et envoie déjà dans chaque commande ; un autre texte reçoit `400 INVALID_REQUEST`. La route suit la règle du chargement initial (point 7) : une session valide dont le mot de passe n’est plus temporaire et le rôle `TECHNICIAN`, sans site exigé ; un autre compte reçoit `403 ACCESS_DENIED` sans écriture. La répétition ne change que `last_registered_at`. La table `sync_devices` (V14) a pour clé le couple compte et appareil : le même identifiant enregistré par deux comptes donne deux lignes (MOB-07). Le chargement initial et les commandes n’exigent pas l’enregistrement dans cette tranche ; rien d’autre ne lit la table avant SOC-06.
  2. Chaque OT du chargement garde `id`, `version` et `equipmentName`, et reçoit `equipmentId`, `kind`, `priority`, `status`, `dueAt` et `plannedAt`, dates en UTC. La collection `equipment` contient les machines distinctes des OT listés avec les champs de la fiche (ADR-036) : identifiant, code, nom, modèle, numéro de série, criticité, état, emplacement, site et ligne, triées par code sans tenir compte de la casse comme la liste des fiches.
  3. Le chargement retient les lignes de projection `sync_work_order` du compte jointes à `work_orders`, sur un site affecté au compte (ADR-033), à l’état `PLANNED`, `IN_PROGRESS` ou `WAITING_PART`, triées par date prévue puis par identifiant. Un OT `NEW` qui garde une ligne pilote, un OT `CANCELLED` et une ligne G2 sans OT n’y figurent pas. La projection reste distincte de `work_orders` (ADR-038, point 6) : l’état, les dates et la machine sont lus dans `work_orders` et `equipment`.
  4. Le rôle, la tournée, les machines, les changements et la révision haute relèvent du même instantané dans une seule transaction `REPEATABLE READ` : une planification validée pendant le chargement en est absente avec sa machine, une réaffectation validée pendant le chargement le laisse tel qu’il était au début.
  5. La limite de 500 éléments vaut pour les OT, les machines et les changements ; au-delà, `409 SNAPSHOT_TOO_LARGE` sans résultat partiel. Chaque OT a une seule machine : les machines ne dépassent donc pas la limite quand les OT la respectent. Le snapshot n’est pas paginé.
  6. Les checklists ne font pas partie de cette tranche ; [#62](https://github.com/MohamedMBG/Siyana/issues/62) reste ouvert pour elles.
  7. Le chargement initial et l’enregistrement de l’appareil exigent le rôle `TECHNICIAN`, relu à chaque requête comme les autres rôles (ADR-031). Le chargement porte la fiche complète des machines et le détail des OT, que la section 3 du CDC n’ouvre pas aux autres rôles dans cette mesure : un opérateur n’a que la lecture minimale des fiches. Un compte sans ce rôle reçoit `403 ACCESS_DENIED` sans donnée, même s’il garde des OT planifiés à son nom. Seuls les comptes qui chargent la tournée enregistrent donc des appareils. Le rôle est verrouillé jusqu’à la fin de la transaction d’enregistrement : si le retrait du rôle est validé en premier, l’enregistrement est refusé. Le journal, l’envoi des notes et la liste des équipements exigent le même rôle, relu à chaque requête avant la lecture des paramètres ou du corps ([ticket #185](https://github.com/MohamedMBG/Siyana/issues/185)). La revue du nombre d’appareils enregistrés, avec le seuil de 10 par technicien, est décrite dans le [protocole de synchronisation](sync-protocol.md#revue-des-appareils-enregistrés-pendant-le-pilote-syn-01-soc-06).
- Alternatives écartées : copier l’état et les dates dans `sync_work_order`, qui dupliquerait `work_orders` et devrait suivre chaque transition ; fusionner la projection dans `work_orders`, alors que les notes et les reçus G2 référencent ses lignes ; exiger l’enregistrement pour charger ou envoyer, qui refuserait les versions installées de l’application avant que SOC-06 livre la révocation ; paginer le snapshot, alors que le CDC admet une réponse bornée pour le volume du pilote ; une création par `POST` avec un corps, alors que l’identifiant suffit et que `PUT` est idempotent.
- Conséquences : une version antérieure de l’application ignore les nouveaux champs et continue de fonctionner. `scripts/seed-g2-pilot.sh` planifie l’OT fictif pour le technicien, et planifie aussi l’OT encore nouveau d’une base pilote existante, sans quoi il sortirait de la tournée. Le journal garde ses règles : la collection `changes` peut contenir les notes d’un OT absent de la tournée, par exemple annulé. Le nom de machine de la projection peut différer de la fiche jusqu’à la planification suivante ; la collection `equipment` porte le nom actuel. Le nombre d’appareils enregistrés par technicien n’est pas limité.
- Condition de réexamen : SOC-06 (liste, révocation et enregistrement exigé), livraison des checklists (INT-06, PRE-01), transitions hors ligne (MOB-04), états terminé et clôturé (INT-06, INT-07), ou volume du pilote qui approche 500 éléments par collection, ou technicien qui dépasse 10 appareils enregistrés.

### ADR-040 — Changement obligatoire du mot de passe dans l’application mobile (#45)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-25 selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests).
- Exigences concernées : SOC-07, NFR-SEC-02, R31.
- Contexte : [ADR-034](#adr-034--comptes-mots-de-passe-temporaires-et-premier-administrateur-45) laisse l’écran mobile de changement obligatoire à livrer. D’ici là, l’application traite le refus `403 PASSWORD_CHANGE_REQUIRED` comme une session à rétablir : elle efface les jetons et redemande la connexion. La connexion avec le mot de passe temporaire réussit, puis la synchronisation est refusée de nouveau : le technicien tourne en boucle sans pouvoir envoyer ses rapports.
- Décision :
  - Quand la connexion renvoie `passwordChangeRequired: true`, ou qu’une route protégée, synchronisation comprise, répond `403 PASSWORD_CHANGE_REQUIRED`, l’application garde la session enregistrée et affiche l’écran de changement : mot de passe actuel, nouveau mot de passe et confirmation. Aucune synchronisation ne démarre ni ne continue avant un changement réussi ; le retour au premier plan et le retour du réseau ne la relancent pas. Les brouillons, la file d’envoi, les `operationId` et les contenus figés restent intacts : une opération figée avant le refus est renvoyée à l’identique.
  - L’application envoie `POST /api/v1/auth/password` avec le jeton d’accès de la session. Sur `204`, elle garde les mêmes jetons, recharge le compte puis synchronise.
  - Sur `401 SESSION_REJECTED`, les jetons sont effacés et l’écran « Session à renouveler » s’affiche, brouillons conservés, comme pour toute session révoquée.
  - `400 CURRENT_PASSWORD_INVALID`, `400 PASSWORD_POLICY` et `429` affichent un message en français. `400 INVALID_REQUEST`, que la validation de saisie ne laisse atteindre qu’avec un mot de passe actuel de plus de 72 octets, est présenté comme un mot de passe actuel incorrect.
  - La validation de saisie reprend la politique d’ADR-034 sans la remplacer : mot de passe actuel non vide ; nouveau mot de passe non blanc, d’au moins 12 unités UTF-16 comme le serveur, d’au plus 72 octets en UTF-8 et différent de l’actuel ; confirmation identique. Le serveur reste seul juge.
  - L’écran propose la déconnexion existante, avec sa confirmation.
  - Les mots de passe ne sont ni journalisés ni enregistrés, ni dans le stockage sécurisé ni dans SQLite. Les champs sont vidés à chaque envoi au serveur. L’indicateur de changement obligatoire n’est pas enregistré : après un redémarrage, le premier refus `403` réaffiche l’écran.
- Alternatives écartées :
  - Garder le refus `403` comme session à rétablir : le technicien se reconnecte en boucle et ne synchronise jamais.
  - Enregistrer l’indicateur dans le stockage sécurisé : il ajoute un champ à l’enregistrement de session d’[ADR-026](#adr-026--stockage-des-jetons-de-session-android-149), alors que le refus du serveur ramène l’écran dès l’appel suivant.
  - Déconnecter après le changement pour imposer une nouvelle connexion : le serveur garde la session appelante, la reconnexion n’apporte rien.
- Conséquences : cette décision remplace ce que les conséquences d’ADR-034 disent de l’application mobile ; le back-office web propose déjà le changement obligatoire. Après un redémarrage hors ligne, la tournée en cache reste lisible et les brouillons restent modifiables ; leur envoi attend le changement. L’écran propose la déconnexion habituelle : elle signale les rapports non synchronisés et les conserve sur l’appareil, comme depuis l’onglet « Compte » (CDC, section 9.9).
- Condition de réexamen : expiration des mots de passe temporaires ou changement volontaire demandés par le CDC, ou technicien bloqué de façon répétée sur l’écran pendant le pilote.

### ADR-041 — OT créé depuis une DI acceptée (#52, #51)

- Date : 2026-12-25
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-25 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests) (points 3 et 4). Les autres points appliquent le CDC, ADR-033, ADR-035 et ADR-037.
- Exigences concernées : INT-03, INT-02, SOC-02, NFR-SEC-01, R01, R02.
- Contexte : la section 8 du CDC prévoit qu’« une DI acceptée peut être liée à un ou plusieurs OT pour une panne complexe ». INT-03 demande un OT correctif ou préventif et précise qu’un OT préventif peut exister sans DI. R01 attend qu’aucun OT ne soit créé automatiquement à l’acceptation, R02 qu’une DI acceptée donne un OT créé puis affecté. La maquette W3, non validée, affiche l’origine de l’OT (« Origine : DI-0088 »). [ADR-033](#adr-033--priorité-modèle-de-lot-et-périmètre-de-site-de-la-synchronisation-52-164) a créé `work_orders` sans colonne de DI, et [ADR-037](#adr-037--saisie-suivi-et-décision-dune-di-50-51) a laissé ce lien à une migration ultérieure.
- Décision :
  1. V13 ajoute à `work_orders` la colonne facultative et indexée `request_id`. Une clé étrangère composite `(request_id, site_id, equipment_id)` vers `intervention_requests (id, site_id, equipment_id)` impose qu’un OT lié porte le site et la machine de sa DI. Les OT existants gardent `NULL`. Plusieurs OT peuvent désigner la même DI.
  2. `POST /api/v1/work-orders` accepte la clé facultative `requestId` ; le corps reste strict par ailleurs et `requestId: null` est refusé en `400 INVALID_REQUEST`. Le serveur lit la DI dans les sites affectés au responsable et verrouille en partage la ligne de la DI et la ligne d’affectation, puis insère l’OT dans la même transaction. Une DI inconnue ou d’un autre site reçoit `404 REQUEST_NOT_FOUND`, avec la même réponse ; une DI soumise ou rejetée reçoit `409 REQUEST_NOT_ACCEPTED`. Une DI acceptée ne change plus d’état (CDC, section 8) : le contrôle reste valable jusqu’au commit.
  3. L’OT porte la machine de sa DI : un `equipmentId` différent est refusé en `400 REQUEST_EQUIPMENT_MISMATCH`, car le corps contredit une donnée qui ne change pas. Le serveur ne déduit pas la machine de la DI : `equipmentId` reste obligatoire, comme pour un OT sans DI.
  4. Seul un OT `CORRECTIVE` répond à une DI : la DI signale un problème (CDC, section 4) et la section 8 la rattache à une panne, alors que le préventif naît d’un plan (PRE-01). Un OT `PREVENTIVE` avec `requestId` est refusé en `400 INVALID_REQUEST`, et la contrainte `work_orders_request_kind_check` le refuse aussi en base.
  5. `GET /api/v1/work-orders/{workOrderId}` et la réponse de création renvoient `requestId`, `null` pour un OT sans DI. Le lien est fixé à la création : aucune commande ne l’ajoute ni ne le change ensuite.
  6. La création d’un OT n’écrit toujours pas d’événement d’audit (ADR-033, ADR-038) : aucun périmètre d’audit n’est ajouté ici.
- Alternatives écartées : une table d’association entre DI et OT, inutile tant qu’un OT répond à une seule DI ; déduire la machine et le site de la DI sans `equipmentId`, qui ferait de `equipmentId` une clé facultative selon le cas ; contrôler l’état `ACCEPTED` en base par une clé incluant l’état, qui dupliquerait l’état de la DI dans `work_orders` ; créer l’OT automatiquement à l’acceptation, contraire à R01.
- Conséquences : un OT correctif peut répondre à une DI acceptée de son site et de sa machine, ce que R02 exercera avec la planification d’INT-04. L’épisode de panne validé à l’acceptation (PAN-01, ADR-003) reste à livrer ; il regroupera les DI et les OT d’un même arrêt. La liste des OT d’une DI et l’affichage de l’origine dans le back-office ne sont pas livrés.
- Condition de réexamen : confirmation ou refus des points 3 et 4, livraison de PAN-01, ou besoin d’un OT qui réponde à plusieurs DI.

### ADR-042 — Scan des QR codes et recherche par code dans l’application mobile (#63, #186)

- Date : 2026-12-28 ; acceptée le 2027-01-01
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests). Le point 1 répond à la question [#186](https://github.com/MohamedMBG/Siyana/issues/186) ; la bibliothèque du point 4 est une dépendance nouvelle qui exige cet ADR.
- Exigences concernées : MOB-02, EQ-03, EQ-01, R26, R34.
- Contexte : EQ-03 demande un QR « contenant un identifiant stable » et MOB-02 un scan et une recherche par code ; un code inconnu hors ligne affiche « équipement non téléchargé ». Le CDC ne fixe pas le contenu exact du QR. Le code métier d’une machine se modifie (ADR-036, `PUT /api/v1/machines/{machineId}`) ; son UUID ne change jamais. Aucune impression de QR n’existe encore côté web. Le chargement initial stocke dans `pilot_equipment`, par compte, les machines des OT de la tournée avec leur identifiant et leur code (ADR-039).
- Décision :
  1. Le QR contient l’UUID de la machine, en texte canonique, sans préfixe ni adresse. L’application l’accepte en majuscules ou avec des espaces autour, et le cherche par identifiant dans `pilot_equipment`. Tout autre contenu affiche « QR non reconnu » sans recherche. Le web qui imprimera le QR (EQ-03) devra encoder exactement ce texte. Option 1 de #186.
  2. La recherche par code est exacte, sans tenir compte de la casse (lettres ASCII) ni des espaces autour, comme l’unicité du code (ADR-036). Elle lit uniquement le fichier SQLite du compte connecté et ne fait aucune requête réseau. Un code ou un QR absent de `pilot_equipment` affiche « Équipement non téléchargé » avec « Connectez-vous pour l’obtenir. » hors ligne ou « Synchronisez votre tournée, puis réessayez. » en ligne. Une machine n’est téléchargée que si un OT de la tournée la porte (ADR-039) ; aucune autre machine n’est demandée au serveur.
  3. La fiche ouverte affiche les champs d’EQ-01 déjà téléchargés : code, nom, modèle, numéro de série, criticité, état et emplacement. Les documents et l’historique relèvent d’EQ-04 et ne sont pas téléchargés : la fiche ne les montre pas. Aucune table, colonne ni route n’est ajoutée ; le schéma SQLite reste en version 5.
  4. Le scan utilise `mobile_scanner` 7.5.1, version épinglée avec `pubspec.lock`. Licence BSD-3-Clause ; éditeur vérifié steenbakker.dev ; version 7.5.1 publiée le 2026-12-11 sur pub.dev ; dépendances Dart : `web`, `meta`, `collection`, `flutter_web_plugins` et `plugin_platform_interface`, déjà présentes dans `pubspec.lock` sauf le paquet lui-même. Sur Android il embarque ML Kit en version groupée : le README du paquet annonce un surcoût d’environ 3 à 10 Mo, chiffre du fournisseur non mesuré ici. La version groupée fonctionne sans Play Services ni réseau ; la version non groupée télécharge son modèle au premier usage et ne convient donc pas au scan hors ligne.
  5. L’application déclare la permission `CAMERA` et la caméra non obligatoire. Android la demande au démarrage de la caméra, sur l’onglet « Scanner ». Un refus ou une caméra absente affiche « Accès à la caméra refusé » ou « Caméra indisponible » ; la recherche par code reste utilisable. La caméra n’est montée que sur l’onglet « Scanner » visible et s’arrête pendant l’affichage d’une fiche.
  6. Le scan reste derrière `QrScannerBuilder`, une fonction qui rend la vue caméra et reçoit le texte lu. Les tests la remplacent par un bouton : aucun test automatisé n’exerce la caméra réelle.
- Alternatives écartées : le code métier comme contenu du QR, que la modification d’une fiche rendrait caduc sur toutes les étiquettes imprimées ; une adresse ou un schéma d’application (`siyana://…`), que le CDC ne demande pas et que le téléphone ne ferait pas ouvrir à l’application sans configuration supplémentaire ; `qr_code_scanner`, dont la dernière publication date du 2022-08-15 ; `camera` avec `google_mlkit_barcode_scanning`, deux dépendances et le code de liaison entre l’aperçu et le détecteur pour un résultat équivalent ; la version non groupée de ML Kit, inutilisable hors ligne avant son premier téléchargement.
- Conséquences : l’APK grossit de la taille de ML Kit ; la mesure sur l’APK de recette sera consignée dans le journal de sprint. Un QR imprimé avec un autre contenu que l’UUID ne s’ouvre pas dans l’application. Le scan réel (R26) n’a pas été exécuté sur Android physique. Une machine dont le seul OT quitte la tournée disparaît du téléphone au chargement suivant et redevient « non téléchargée ».
- Condition de réexamen : impression du QR côté web (EQ-03), téléchargement des documents de la fiche (EQ-04), surcoût de taille mesuré jugé trop élevé, ou paquet `mobile_scanner` abandonné ou signalé vulnérable.

### ADR-043 — Rapport d’intervention : diagnostic, actions et temps (#55)

- Date : 2026-12-28
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2026-12-28 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests), pour tous les points de la décision. Aucune revue du développeur B n’est enregistrée. Le diagnostic et les actions (points 1 à 7) sont livrés avec la migration V15 et les lignes de temps (point 8) avec la migration V16.
- Exigences concernées : INT-06, SYN-02, SYN-03, SOC-02, NFR-SEC-01, R04.
- Contexte : INT-06 demande un rapport avec checklist, diagnostic, actions et temps, modifiable localement avant l’envoi. La section 3 du CDC donne la saisie du rapport au technicien sur ses OT affectés et une révision contrôlée au responsable. La section 8 interdit les temps négatifs ou qui se chevauchent pour un même technicien, sépare temps humain, temps de réparation et temps d’arrêt, et compte les temps en minutes entières. La section 9.7 ajoute une nouvelle ligne de temps à UUID distinct si elle est autorisée et valide, et refuse un champ structuré modifié sur une version ancienne, avec la version actuelle, la copie locale restant à comparer. [ADR-027](#adr-027--notes-textuelles-additives-au-jalon-g2-155) a gardé ce contrôle de version pour le rapport structuré. [ADR-038](#adr-038--planification-affectation-et-transitions-dun-ot-53-54) fixe les états atteignables : `NEW`, `PLANNED`, `IN_PROGRESS`, `WAITING_PART` et `CANCELLED`.
- Décision :
  1. Un OT a au plus un rapport par technicien : la table `work_reports` a pour clé `(work_order_id, technician_id)`. Le diagnostic et les actions sont deux textes facultatifs de 4 000 caractères au plus, non blancs, sans caractère nul ni demi-paire de substitution, retours à la ligne permis et conservés tels que saisis, comme une note. Au moins l’un des deux est renseigné. Chaque commande porte l’état complet des deux champs : un champ absent ou `null` est vide.
  2. Le diagnostic et les actions s’écrivent par la commande de synchronisation `POST /api/v1/sync/operations` avec `type: "WORK_REPORT"`. Un `type` absent ou nul désigne une note ([ADR-027](#adr-027--notes-textuelles-additives-au-jalon-g2-155)). Le type `WORK_TIME` désigne une ligne de temps (point 8). Un type inconnu reçoit `400 INVALID_REQUEST`. `observedAt` est obligatoire pour le diagnostic, les actions et les lignes de temps.
  3. Seul le technicien affecté à l’OT écrit son rapport, s’il détient le rôle `TECHNICIAN` et le site de l’OT. Sans le rôle, le serveur répond `403 ACCESS_DENIED`. Si l’OT est inconnu ou si les affectations à l’OT ou au site manquent, il répond `404 WORK_ORDER_NOT_FOUND`, même pour une reprise (ADR-033). La commande verrouille en partage l’OT, l’affectation du site et le rôle : une transition, un retrait de site ou de rôle concurrent attend sa fin. Une modification de la liste des sites conserve les lignes des affectations maintenues afin qu’une commande concurrente puisse toujours les verrouiller.
  4. Le rapport ne s’écrit que sur un OT `IN_PROGRESS` ou `WAITING_PART`, où le technicien exécute l’intervention (CDC, section 8). Dans tout autre état, le serveur répond `409 REPORT_NOT_ALLOWED` avec `currentStatus`. Un OT planifié doit d’abord être démarré, par la route en ligne d’ADR-038 jusqu’à MOB-04. Après une annulation ou une interruption, le rapport déjà saisi reste conservé et lisible, mais n’est plus modifié. Les états terminé et clôturé n’existent pas encore ; la règle les exclut d’office.
  5. Le rapport porte une version, 1 à sa création. `baseVersion` désigne la version du rapport sur laquelle la modification a été décidée, 0 tant qu’il n’existe pas. Une version différente de la version actuelle reçoit `409 VERSION_CONFLICT` avec `currentVersion`, sans modification. Il n’y a jamais de « dernière écriture gagnante ». L’accusé renvoie la nouvelle version du rapport.
  6. Le reçu de chaque commande appliquée est conservé dans `work_report_operations`, avec son contenu, dans la transaction qui verrouille `sync_clock`, alloue la révision et écrit le rapport. Le serveur contrôle les droits, puis le reçu, puis l’état et la version : une reprise identique reçoit l’accusé initial même si l’OT a été interrompu ou si le rapport a changé depuis. Un identifiant d’opération est unique par compte pour les notes, les rapports et les lignes de temps. Un autre contenu, un autre appareil ou un autre type de commande reçoit `409 OPERATION_ID_REUSED`.
  7. `includeWorkReports=true` active la lecture des rapports lors du chargement initial et dans le journal incrémental. Le journal sert alors chaque modification acceptée dans l’ordre des révisions (SYN-03). Par défaut, les deux routes ne renvoient que les notes. La ligne `work_report_operations` sert à la fois de reçu et d’entrée de journal `type: "WORK_REPORT"`. La ligne `work_reports` porte la révision de sa dernière modification et permet au chargement initial avec `includeWorkReports=true` de servir l’état courant du rapport dans son instantané. Les entrées de note restent sans `type`. Le rapport est visible dans la synchronisation uniquement par son auteur si son rôle `TECHNICIAN` et ses affectations à l’OT et au site sont confirmés dans le même instantané. Le module `identity` fournit les sites affectés et `workorders` les identifiants des OT visibles ; le module `sync` filtre les entrées de rapport avec ces identifiants avant la pagination. Le champ `version` porte la version de l’OT dans la projection de synchronisation et `reportVersion` celle du rapport. Le responsable lit les rapports d’un OT par `GET /api/v1/work-orders/{workOrderId}/reports`, réservé au rôle `MAINTENANCE_MANAGER` comme la lecture d’un OT (ADR-033), dans le périmètre de ses sites. Le rôle, l’affectation au site et les rapports sont lus dans le même instantané ; un OT hors périmètre reçoit `404 WORK_ORDER_NOT_FOUND`.
  8. Les temps sont des lignes additives créées par le mobile avec leur propre UUID, en minutes entières, jamais négatives ni chevauchantes pour un même technicien. La commande `WORK_TIME` applique les mêmes droits et états d’OT que `WORK_REPORT`. Le rapport et ses temps sont associés par le couple OT et technicien, ce qui permet de saisir le temps avant le diagnostic. Le serveur contrôle les intervalles de tous les OT du technicien sous le verrou du journal. La contrainte d’exclusion `work_time_entries_no_overlap` applique la même règle dans la base, y compris à une écriture qui contourne le service ; elle utilise l’extension PostgreSQL `btree_gist`, fournie avec l’image officielle. Deux intervalles qui se touchent et une durée nulle sont permis. La ligne `work_time_entries` sert de reçu et d’entrée de journal. L’accusé conserve la version fixe 1 ; `includeWorkTimes=true` ajoute les lignes autorisées au chargement initial et au journal, indépendamment de `includeWorkReports`. Le temps humain reste distinct du temps de réparation et du temps d’arrêt, qui relèvent de PAN-04. La copie du taux horaire appartient au temps validé (ADR-012, PIL-02, INT-07).
- Hors du champ de cette décision : les résultats de checklist se rattachent aux points de la checklist du plan préventif de l’OT ; PRE-01 n’étant pas livré, ils ne sont pas portés ici et [#55](https://github.com/MohamedMBG/Siyana/issues/55) reste ouvert pour eux. La fin d’intervention (`EnCours` vers `Termine`) et les champs exigés selon le type d’intervention arrivent avec la transition qui soumet le rapport. La révision contrôlée du responsable relève d’INT-07. Les pièces et les photos se rattacheront au même rapport avec STK-03, STK-04 et SYN-06. Aucun événement d’audit n’est écrit : ADR-035 ne range pas la saisie du rapport parmi les actions sensibles, et le rapport garde son auteur et ses dates.
- Alternatives écartées : traiter le diagnostic et les actions comme des notes additives, ce qui supprimerait le contrôle de version exigé par la section 9.7 ; une version par champ, que le CDC ne demande pas ; une route d’écriture web, que le CDC ne demande pas à ce stade ; accepter le rapport sur un OT planifié, avant le démarrage exigé par la section 8 ; accepter une modification sur un OT annulé, contraire à la décision d’interruption.
- Conséquences : le module `sync` exporte `WorkReports` et son type `Report`, que `workorders` appelle pour lire les rapports dans le snapshot du contrôle d’accès. Le mobile garde la copie locale d’une modification refusée et l’affiche à comparer ou résoudre. Une application qui omet les deux paramètres de sélection reçoit les changements de note, chacun avec `narrative`. Un client qui active la lecture des rapports ou des temps part du curseur d’un chargement initial avec la même sélection. Les éléments sélectionnés comptent dans la limite de 500 changements du chargement initial. Complément du 2027-01-01, décidé par Mohamed BAGHDAD : le chargement initial ne sert et ne compte les rapports et les temps que pour les OT `PLANNED`, `IN_PROGRESS` ou `WAITING_PART`, les états de la tournée ; le travail des OT sortis de la tournée ne bloque donc plus la synchronisation d’un technicien. Le journal incrémental et la lecture du responsable restent inchangés, et toutes les lignes sont conservées. Les notes gardent leur règle : celles de tous les OT affectés comptent toujours dans la limite. Le rôle de migration doit pouvoir créer l’extension `btree_gist`, ce que permet le droit `CREATE` sur la base. Le curseur de ce chargement reste la révision haute du journal.
- Condition de réexamen : livraison de PRE-01 (checklists), de la transition qui termine l’OT, de MOB-04 (démarrage hors ligne) ou d’INT-07 (révision et correction), CDC validé qui fixe les champs exigés par type d’intervention, ou besoin de plusieurs techniciens par OT.

### ADR-044 — Lecture des OT et des techniciens affectables par le responsable (#52, #53)

- Date : 2027-01-01
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2027-01-01 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests). Aucune revue du développeur B n’est enregistrée.
- Exigences concernées : INT-03, INT-04, SOC-02, NFR-SEC-01, R02.
- Contexte : le CDC (section 3) donne au responsable maintenance la planification et l’affectation d’un OT. L’API permet de créer, lire et planifier un OT dont l’identifiant est connu ([ADR-038](#adr-038--planification-affectation-et-transitions-dun-ot-53-54)), mais aucune route ne permet au back-office de retrouver les OT à planifier ni de choisir un technicien. La liste des comptes est réservée à l’administrateur.
- Décision :
  1. `GET /api/v1/work-orders?status=…` renvoie les OT des sites affectés au responsable dans un état, triés par échéance puis par identifiant. L’état est obligatoire, comme pour la liste des DI ([ADR-037](#adr-037--saisie-suivi-et-décision-dune-di-50-51)).
  2. `GET /api/v1/work-orders/{workOrderId}/technicians` renvoie l’identifiant et l’adresse des comptes que la planification de cet OT accepte : actifs, avec le rôle `TECHNICIAN` et le site de l’OT. L’adresse est le seul libellé d’un compte ; ni les rôles ni les autres sites ne sont renvoyés.
  3. Les deux routes sont réservées au rôle `MAINTENANCE_MANAGER`. Un OT inconnu ou d’un autre site reçoit `404 WORK_ORDER_NOT_FOUND`. La planification contrôle à nouveau le technicien : la liste ne donne aucun droit.
- Alternatives écartées : ouvrir la liste des comptes de l’administrateur au responsable, qui exposerait les rôles et les sites de tous les comptes ; une liste des techniciens par site, qui demanderait au client de répéter la règle d’affectation ; une liste d’OT sans état, qui renverrait aussi les OT annulés.
- Conséquences : le back-office peut proposer la planification sans saisie d’identifiant. Aucune donnée ni migration n’est ajoutée. La liste n’est pas paginée.
- Condition de réexamen : volume d’OT par état mesuré au-delà de ce que l’écran affiche dans les objectifs de NFR-PERF-01, ou ajout d’un nom aux comptes.

### ADR-045 — Données de fuseau du navigateur et heure du Maroc (#98)

- Date : 2027-01-02
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2027-01-02 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests). Aucune revue du développeur B n’est enregistrée.
- Exigences concernées : NFR-UX-01, INT-01, INT-03, INT-04.
- Contexte : le back-office convertit les heures du site avec `Intl` et le fuseau `Africa/Casablanca`, donc avec les données de fuseau du navigateur. Le Maroc reste à UTC+0 depuis le 2026-09-20 à 02:00 ; la base de l’IANA le contient depuis la version 2026c, publiée le 2026-07-08. Node 24.19.0, utilisé par les tests, embarque la version 2026b et calcule encore UTC+1. Un navigateur aux données antérieures à 2026c affiche les dates postérieures à ce changement avec une heure de trop ; une heure d’arrêt, une échéance ou une date prévue saisie dans ce navigateur est enregistrée une heure trop tôt, sans avertissement.
- Décision :
  1. Garder `Intl` comme seule source du décalage, sans décalage fixe dans le code, comme le demande le [dictionnaire de données](data-dictionary.md).
  2. Exiger pour la recette et le déploiement un navigateur dont les données de fuseau sont en version 2026c ou plus récente. Contrôle : `new Date('2026-12-15T09:00Z').toLocaleString('fr', { timeZone: 'Africa/Casablanca' })` doit afficher 09:00.
  3. Dater les tests de conversion avant le 2026-09-20, où les versions 2026b et 2026c donnent le même résultat, jusqu’à ce que Node embarque la version 2026c.
- Alternatives : embarquer une base de fuseaux dans le back-office, une dépendance de plus à mettre à jour à chaque changement ; convertir les heures sur le serveur, ce qui change le contrat de l’API et déplace la même mise à jour vers Java et PostgreSQL ; refuser la saisie quand le contrôle du point 2 échoue, une protection dans le code à retenir si le navigateur n’est pas maîtrisé.
- Conséquences : aucun contrôle automatique ne détecte un navigateur ancien. Les heures déjà enregistrées depuis un tel navigateur ne se distinguent pas des autres.
- Condition de réexamen : Node embarquant la version 2026c ou plus récente, nouveau changement de l’heure légale au Maroc, navigateur de recette en échec au contrôle du point 2, ou usage depuis des postes non maîtrisés.

### ADR-046 — Plans préventifs calendrier et génération idempotente

- **Date** 2027-01-02
- **Statut** acceptée
- **Décideur** Mohamed BAGHDAD (développeur A), décision du 2027-01-02 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests). Aucune revue du développeur B n’est enregistrée. L’accord du 2027-01-02 couvre V17 (plans et checklist) et V18 (lien plan–OT, occurrences et index de génération).
- **Exigences** PRE-01 ([#59](https://github.com/MohamedMBG/Siyana/issues/59)), PRE-04 ([#60](https://github.com/MohamedMBG/Siyana/issues/60)), SOC-02, NFR-SEC-01, R15 (calendrier à G3), R35 (G4).
- **Contexte** Le CDC validé, sections 3, 7 et 8, et les ADR-004 et ADR-011 imposent un plan ancré, une occurrence au plus par date, le rattachement à l’OT ouvert du même plan et le contrôle des sites. Le [dictionnaire](data-dictionary.md#modèle-des-plans-calendrier-et-de-leurs-occurrences-pre-01-pre-04) fixe le schéma accepté. Le périmètre couvre la checklist du plan et le backend calendrier. Les compteurs, la vue des échéances et retards PRE-05, la copie et l’exécution de la checklist et les changements de synchronisation, de mobile et de back-office relèvent de livraisons ultérieures.

#### Contrat HTTP et accès

| Route sous `/api/v1` | Entrée et résultat |
|---|---|
| `POST /preventive-plans` | `equipmentId`, `frequencyDays`, `anchorDate` et `checklist`. Réponse `201` avec le détail du plan et `Location: /api/v1/preventive-plans/{planId}`. Le plan démarre actif, à la version 0. |
| `GET /preventive-plans` | `limit` (50 par défaut, de 1 à 100) et `after` (UUID du dernier plan, facultatif). Réponse `200` avec `items` triés par `id` croissant et `nextAfter`, nul en fin de liste. Inclut les plans désactivés des sites autorisés, avec `active`. Le résumé omet la checklist. |
| `GET /preventive-plans/{planId}` | Réponse `200` avec le détail, checklist dans l’ordre de saisie. |
| `PUT /preventive-plans/{planId}` | `version`, `frequencyDays`, `anchorDate` et `checklist`. Remplace la règle et la checklist du plan actif dans une transaction. Réponse `200` avec le détail. L’équipement et le site sont immuables. |
| `POST /preventive-plans/{planId}/deactivate` | Corps `{ "version": … }`. Réponse `200` avec le détail. Une seconde commande portant la version courante d’un plan déjà désactivé restitue son état sans nouvelle écriture. |
| `GET /preventive-occurrences?workOrderId=…` | UUID d’OT obligatoire, `limit` (50 par défaut, de 1 à 100) et `after` (date de la dernière occurrence, facultative). Réponse `200` avec `items` en ordre de date croissant (`planId`, `dueDate`, `workOrderId`) et `nextAfter`, nul en fin de liste. Cette liste constitue le détail des dates couvertes par l’OT de rattrapage. Un OT visible sans occurrence renvoie une liste vide. |

Le résumé porte `id`, `equipmentId`, `siteId`, `frequencyDays`, `anchorDate`, `active`, `version`, `createdAt` et `updatedAt`. Le détail ajoute `checklist`, tableau ordonné de libellés. Les dates civiles utilisent `YYYY-MM-DD` entre `0001-01-01` et `9999-12-31`. La fréquence est un entier de 1 à 2 147 483 647 jours et la version un entier sur 64 bits positif ou nul. Les corps suivent `JsonRequests` et refusent les champs inconnus, les doublons de clés, les valeurs nulles, les libellés vides après normalisation et les caractères de contrôle. La checklist peut être vide. Elle accepte jusqu’à 100 libellés de 1 à 160 caractères. L’ordre du tableau est la position enregistrée.

Les routes exigent une session valide et `MAINTENANCE_MANAGER`. Un compte qui cumule ce rôle avec `ADMIN` reste limité à ses sites. Le site de création provient de l’équipement et l’auteur de la session. Les lectures contrôlent le rôle, les sites, l’objet et, si nécessaire, sa checklist ou ses occurrences dans le même instantané PostgreSQL. Les listes filtrent le périmètre avant tri et pagination. Les mutations verrouillent le plan existant, l’affectation au site et le rôle du responsable avant de comparer la version ou de modifier la checklist. Le verrou de site provient de `Accounts.hasLockedSite` après #188 et celui du rôle de `Accounts.requireLocked`. La création vérifie aussi l’équipement et son site dans la transaction, via une lecture exposée par `assets`. Si un retrait de droit validé devance le contrôle, la demande échoue. Si la mutation a déjà acquis les verrous, le retrait attend son commit.

| HTTP | Code et condition |
|---|---|
| `400` | `INVALID_REQUEST` pour un format, un corps, une date, un identifiant ou une pagination invalide. |
| `401` | `SESSION_REJECTED` pour une session absente, expirée ou invalide. |
| `403` | `PASSWORD_CHANGE_REQUIRED` si le changement est obligatoire, `ACCESS_DENIED` si le rôle manque. |
| `404` | `EQUIPMENT_NOT_FOUND` à la création, `PREVENTIVE_PLAN_NOT_FOUND` sur un plan, `WORK_ORDER_NOT_FOUND` sur la lecture des occurrences. La réponse est identique pour un identifiant inconnu et un objet hors site. |
| `409` | `VERSION_CONFLICT` si la version diffère, `PREVENTIVE_PLAN_INACTIVE` pour la modification d’un plan désactivé, `PREVENTIVE_PLAN_PENDING_DATES` si une modification du calendrier ferait perdre des dates de l’ancienne règle. Les trois refus sur un plan visible renvoient `currentVersion` et `active`. |

La version est vérifiée avant l’état et les échéances en attente. Une modification acceptée ou la première désactivation augmente `version` et actualise `updated_at`. La génération technique ne change ni l’un ni l’autre. Les messages d’erreur suivent `ProblemResponses` et le catalogue français. Aucune commande HTTP ne déclenche le job et la désactivation est la seule transition de l’état actif.

#### Calendrier, rattrapage et modifications

- La règle suit les dates civiles `anchorDate + n × frequencyDays` pour `n ≥ 0`. À la création, le serveur déduit le jour du site du même instant que celui enregistré dans `created_at`, obtenu via le `Clock` injecté. Le curseur `next_due_date` est la première date alignée à partir de ce jour inclus. Si l’ancrage est ce jour-là ou dans le futur, il est la première échéance. Un ancrage antérieur fixe seulement la phase. Le serveur calcule directement le premier indice aligné, même pour un ancrage au `0001-01-01`, sans parcourir les dates antérieures à la création.
- Le job échantillonne le `Clock` une fois au début de chaque passage et en déduit le jour courant dans `Africa/Casablanca`, fuseau IANA commun aux sites du pilote. Le jour du site dépend de la version des données de fuseau du runtime Java, conformément à la limite décrite dans ADR-045. Il prend les dates de la règle entre le curseur et aujourd’hui inclus, pour un plan actif, en écartant celles déjà couvertes. Le rattrapage couvre seulement les dates survenues pendant que le plan était actif. Le job traite les dates par ensemble avec des calculs intermédiaires sur 64 bits. À la création comme après génération ou modification, le curseur vaut `NULL` si la prochaine date alignée sort de l’intervalle représentable.
- Pour un nouvel OT, `due_at` correspond à la dernière minute de la plus ancienne journée locale couverte. Déterminer le premier instant valide du jour local suivant selon les règles IANA du site, retrancher une minute à cet instant et enregistrer le résultat en UTC. Un OT échu le 10 janvier s’affiche ainsi le 10 janvier à 23 h 59 dans le cas courant. L’affichage direct conserve la date d’échéance et la précision à la minute du formulaire web. Le backend actuel stocke et restitue `due_at`, et la lecture proposée dans #192 s’en sert pour le tri. PIL-03 considère un OT en retard lorsque `now > due_at`, y compris pour une échéance saisie manuellement. À égalité, l’OT est encore à l’heure.
- Lorsqu’il reste des dates à couvrir, réutiliser l’OT ouvert du plan. À G3, cela désigne `NEW`, `PLANNED`, `IN_PROGRESS` et `WAITING_PART`. L’état terminé en attente de clôture compte aussi comme ouvert dès qu’il devient accessible. Les états terminaux `CANCELLED` et `CLOSED` sont exclus. Un OT préventif manuel sur la même machine n’est pas un OT de ce plan. En l’absence d’OT ouvert, créer un seul OT, y compris lorsque plusieurs dates ont été manquées. Toutes les dates du lot pointent vers cet OT. Un rattachement ne change ni son échéance, ni son affectation, ni sa version. Une annulation ou une clôture conserve les occurrences et leurs liens. Une annulation ne déclenche aucun remplacement explicite dans ce périmètre. Seules les nouvelles dates non couvertes peuvent déclencher un autre OT.
- Aucune occurrence n’est générée après le commit de la désactivation, même si le job avait sélectionné le plan avant ce commit. Les occurrences et OT existants restent consultables, sans annulation automatique. Une modification de checklist seule garde la règle, le curseur et tout l’historique.
- Une modification de la fréquence ou de l’ancrage conserve définitivement les occurrences existantes. Sous le verrou du plan, si `next_due_date` est au plus égale au jour du site, l’ancien calendrier doit d’abord être traité jusqu’à aujourd’hui inclus et la modification reçoit `409 PREVENTIVE_PLAN_PENDING_DATES`. Le responsable peut réessayer après le passage du job. Sinon, la nouvelle règle prend comme curseur sa première date alignée à partir du lendemain local, jamais avant son nouvel ancrage. Si cette date est déjà couverte, le job garde le lien existant. Une désactivation reste permise avec des dates en attente.

#### Transactions et intégration avec les OT

1. Le job planifié démarre au lancement et se répète avec un délai fixe d’une heure. Il parcourt les candidats actifs et échus par pages, par `(next_due_date, id)`. Une transaction PostgreSQL `READ COMMITTED` par plan acquiert `FOR NO KEY UPDATE` sur le plan, puis relit l’état et le curseur. Une candidature périmée devient une opération sans écriture. Création, modification et désactivation écrivent plan et checklist atomiquement. Les mutations d’un plan existant prennent le même verrou. La planification du job ne garde aucune transaction globale.
2. Le service existant `workorders.WorkOrders` crée l’OT. Le module expose une façade interne étroite, proposée sous le nom `PreventiveWorkOrders`, déclarée dans les exports du test d’architecture. Elle utilise le même chemin d’insertion que la création manuelle, et exige la transaction ouverte par `preventive` pour la recherche verrouillée et la création. Le chemin manuel conserve ses contrôles de DI, de rôle et de site. Le chemin automatique utilise le plan préalablement autorisé et verrouillé, sans session synthétique ni dépendance aux droits actuels de son créateur. L’OT créé est `PREVENTIVE`, `NORMAL`, `NEW`, version 0, sans DI, sans assignation et sans date planifiée. L’OT automatique conserve le créateur du plan comme auteur d’origine de la règle dans `created_by`. Le lien `preventive_plan_id` identifie sans ambiguïté la génération automatique. La lecture des occurrences autorise d’abord l’OT avec la lecture existante de `WorkOrders`, dans le même instantané que les occurrences.
3. `workorders` cherche l’OT ouvert par `preventive_plan_id` et verrouille sa ligne avec `FOR NO KEY UPDATE` après celle du plan. Si une transition terminale a pris le verrou en premier, la recherche évalue son nouvel état après attente. Si le rattachement prend le verrou en premier, la transition attend le commit. Les transitions d’OT ne prennent pas le verrou du plan. L’index unique partiel interdit deux OT ouverts d’un même plan, même en présence d’un défaut applicatif. L’ordre des verrous et le fait de ne prendre qu’un plan par transaction évitent un cycle entre deux passages.
4. Après sélection ou création de l’OT, insérer les occurrences manquantes et avancer le curseur dans la même transaction. Les clés étrangères valident le plan, l’OT et la cohérence de leur équipement et de leur site. La clé `(plan_id, due_date)` est le dernier rempart contre un doublon. Un échec après la création de l’OT ou pendant l’écriture des occurrences annule l’ensemble. Après un commit dont le résultat a été perdu, la reprise retrouve le curseur et les occurrences déjà en base. Elle ne recrée rien. Une erreur d’un plan est journalisée par identifiant et cause technique utile, sans contenu libre, et les autres plans continuent. Le plan en échec reste candidat au passage suivant.
5. La génération n’écrit dans aucune table de synchronisation. Un OT créé suit ensuite le circuit existant. La planification par le responsable demeure le point d’entrée qui déclenche la projection d’affectation. Les lectures de planification et de techniciens de [#192](https://github.com/MohamedMBG/Siyana/pull/192), les rapports de [#188](https://github.com/MohamedMBG/Siyana/pull/188) et les temps de [#194](https://github.com/MohamedMBG/Siyana/pull/194) conservent leur contrat.

#### Vérifications à livrer

| Tranche | Tests à écrire |
|---|---|
| Plans | `PRE01_initialCursorUsesSiteCreationDay` et `PRE01_creationAndOrderedChecklistAndSiteScope` (ancrage, fréquence, checklist ordonnée, site, rôle, lectures et pagination), `PRE01_validationAndVersionedScheduleChanges` (validation, modification du calendrier, échéances en attente, checklist vide, version et désactivation). |
| Génération | `PRE04_calendarBoundaryAndCatchUp` (aucune génération anticipée, échéance UTC une minute avant le premier instant du jour local suivant, date locale affichée égale à la plus ancienne date du lot, exemple du 10 janvier à 23 h 59 et cas de changement de décalage à Casablanca, à l’heure avant et à l’instant `due_at` puis en retard après cet instant), `PRE04_oldAnchorCatchesUpOnlySinceCreation` (ancrage au `0001-01-01` avec un jour de fréquence, première exécution après interruption, un OT et seulement les dates du jour de création jusqu’au jour courant, reprise idempotente), `PRE04_idempotentAndConcurrentRuns` (deux passages et deux transactions concurrentes, un OT et une ligne par date, pas d’effet sur un OT manuel), `PRE04_reusesOpenOrderAndKeepsTerminalHistory` (rattachement, y compris à un OT terminé en attente de clôture lorsque cet état est disponible, transition terminale concurrente, pas de remplacement après annulation, nouvel OT pour une nouvelle date et liens historiques conservés), `PRE04_resumesAfterRollback` (échec injecté après insertion OT puis lors du lot, absence d’écriture partielle, reprise et progression des autres plans), `PRE04_respectsEditAndDeactivation` (relecture sous verrou, historique immuable, recalcul du curseur et refus de dates après désactivation), `PRE04_scopesOccurrenceReadAndEnforcesConstraints` (refus hors site et rôle, ordre des dates, rejet SQL d’une occurrence dupliquée ou liée à un OT d’un autre plan). |

Les tests d’intégration utilisent PostgreSQL, une horloge injectée et des barrières ou verrous déterministes pour la concurrence. Relier les tests à R15 et R35 dans le plan de test. Effectuer R15 calendrier à G3 et R35 à G4. R15 compteur et la vue PRE-05 restent à vérifier avec leurs livraisons.

#### Tranches d’implémentation

1. **Plans (PRE-01, #59)** — V17 pour les plans et leur checklist, contrat de gestion, accès par site, calcul du premier curseur, édition et désactivation. Prévoir environ 390 lignes modifiées hors migration, réparties entre service et routes (220), vérifications (125), contrat OpenAPI et traçabilité (45). Le critère de génération de #59 est couvert au raccordement de la tranche suivante.
2. **Génération (PRE-04, #60, achèvement de PRE-01)** — V18 pour le lien plan–OT et les occurrences, job, intégration `WorkOrders` et lecture des dates couvertes. Prévoir environ 400 lignes modifiées hors migration, réparties entre intégration, job et lecture (220), vérifications (135), contrat OpenAPI et traçabilité (45). Recompter avant ouverture des PR, y compris l’impact des adaptations héritées, et signaler un dépassement au découpage.

La tranche plans utilise `Accounts.hasLockedSite` livré par #188. V17 a été intégrée par #200. V18 est libre sur la base de la tranche génération (`f998765`).

#### Point ouvert pour EQ-05

L’archivage de la machine est hors périmètre de cette décision. EQ-05 doit trancher le devenir des plans actifs lorsqu’une machine est archivée, en particulier la suspension de la génération et la conservation de l’historique. L’état courant `OUT_OF_SERVICE` est distinct de l’archivage (ADR-036).

La liste d’occurrences matérialise le rattrapage sans dupliquer ses dates sur l’OT. Une colonne d’OT courant sur le plan, un OT par date manquée et un verrou global de job ajouteraient des écritures ou des blocages sans fournir de garantie supplémentaire. Réexaminer le lot par plan si un rattrapage mesuré à la volumétrie cible retarde le passage suivant, et les états ouverts à l’intégration des transitions de fin et de clôture.

### ADR-047 — Étiquette QR imprimable d’une machine (#49)

- Date : 2027-01-02
- Statut : acceptée
- Décideur : Mohamed BAGHDAD (développeur A), décision du 2027-01-02 prise seul selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests), pour la dépendance `uqr`. Aucune revue du développeur B n’est enregistrée.
- Exigences concernées : EQ-03, MOB-02, R34.
- Contexte : EQ-03 demande un QR imprimable depuis le web. [ADR-042](#adr-042--scan-des-qr-codes-et-recherche-par-code-dans-lapplication-mobile-63-186) fixe son contenu : l’UUID de la machine seul. Le back-office n’a aucun composant qui dessine un QR.
- Décision :
  1. La liste des équipements ouvre l’étiquette d’une machine : QR de 6 cm, code et nom. L’impression passe par le navigateur et ne garde que l’étiquette.
  2. Le QR est calculé dans le navigateur à partir de la liste déjà chargée, avec le niveau de correction Q, qui tolère environ 25 % de perte sur une étiquette salie, et la marge de 4 modules de la norme. Aucune route ni donnée n’est ajoutée.
  3. Ajouter `uqr` 0.1.3 aux dépendances d’exécution du back-office : licence MIT, aucune dépendance, 79 278 octets décompressés selon le registre npm. [uqr](https://www.npmjs.com/package/uqr/v/0.1.3)
- Alternatives écartées : `qrcode`, qui apporte trois dépendances ; `qrcode-generator`, sans dépendance mais sept fois plus volumineux ; un encodeur écrit dans le projet, à maintenir et à vérifier soi-même ; une image produite par le serveur, qui ajouterait une route et une dépendance au backend.
- Conséquences : les étiquettes s’impriment une par une. Une étiquette reste valable quand le code ou le nom change, mais le texte imprimé devient ancien.
- Condition de réexamen : avis de sécurité ou abandon de `uqr`, besoin d’imprimer plusieurs étiquettes à la fois, ou lecture difficile d’une étiquette papier lors de R34.

### ADR-048 — Épisodes de panne et remise en service (#56, #57)

V19 ajouterait une seule table, `failure_episodes`. Son `id` identifie la panne, `equipment_id` et `site_id` identifient sa machine et son site, et `started_at` représente le début d’arrêt validé. `validated_by` et `validated_at` indiquent qui l’a validé pour la première fois et quand. `restored_at` et `restored_by` indiquent quand la machine a été remise en service et qui l’a validé. `version` protège les corrections et la remise en service concurrentes. Deux colonnes facultatives, `intervention_requests.failure_episode_id` et `work_orders.failure_episode_id`, relient les DI et OT qui concernent la même panne. La trace existante conserve les heures corrigées et leurs motifs.

- Date : 2027-01-02
- Statut : proposée
- Décideur : décision attendue de Mohamed BAGHDAD (développeur A), selon [ADR-032](#adr-032--développement-en-solo-et-revue-des-pull-requests).
- Exigences concernées : PAN-01 ([#56](https://github.com/MohamedMBG/Siyana/issues/56)), PAN-02 ([#57](https://github.com/MohamedMBG/Siyana/issues/57)), INT-02, INT-03, SOC-02, SOC-05, NFR-SEC-01 et R33 (G3). PAN-04 est une extension.
- Contexte : le CDC validé (sections 3, 7 et 8) et ADR-003 lient la validation du début à l’acceptation motivée de la DI, permettent de corriger l’heure avec motif audité et autorisent plusieurs DI et OT pour un seul arrêt. La remise en service marque la fin de l’arrêt indépendamment de la clôture d’un OT (ADR-011). ADR-037 garde le signalement initial et la décision, et ADR-041 permet plusieurs OT correctifs depuis une même DI acceptée. Un arrêt indépendant exige une nouvelle DI selon ADR-003.

#### Décision proposée

1. **Épisode et date de début.** À l’acceptation d’une DI, le responsable confirme le début déclaré pour un nouvel épisode, choisit une autre heure avec un motif distinct, ou rattache la DI à un épisode identifié du même arrêt. Un rattachement conserve le début déjà validé. La DI garde son signalement `stopped_at` pour le suivi actuel. Le début effectif et corrigeable est `failure_episodes.started_at`. L’acceptation écrit l’épisode éventuel, le lien et la décision INT-02 dans une transaction. Elle conserve l’auteur de session, l’heure serveur, le motif d’acceptation et l’incrément de version de la DI. Le rejet n’écrit aucun épisode. L’acceptation ne crée aucun OT.
2. **Rapprochement.** Une DI rattachée désigne un seul épisode. Plusieurs DI d’un même arrêt pointent vers le même identifiant. Un OT créé depuis une DI acceptée reprend son `failure_episode_id` sous le verrou de la DI. Le client OT continue à envoyer `requestId` et l’équipement selon ADR-041. Une DI acceptée avant le déploiement ou sans épisode peut toujours donner un OT et les deux liens d’épisode restent vides. V19 laisse les données existantes intactes. La proposition se limite au rattachement d’un OT par sa DI, sans reliaison après acceptation, afin de garder les liens cohérents entre DI et OT.
3. **Corrections et remise en service.** Le responsable corrige le début effectif dans une commande dédiée qui exige la version lue et un motif. La correction conserve la première validation. Pour la remise en service, le responsable envoie l’instant métier constaté et la version. La première remise en service fixe `restored_at` et `restored_by`. Une clôture, annulation, affectation ou transition d’OT laisse ces champs intacts et la commande de remise en service fonctionne avec ou sans OT. L’intervalle physique est `[started_at, restored_at)` lorsqu’il est terminé. La panne demeure ouverte tant que `restored_at` est nul. Le temps humain et le temps de réparation active restent distincts de cet intervalle. Selon ADR-009, une attente de créneau ne crée aucun état d’OT ni session de réparation active.
4. **Audit.** Réutiliser `AuditTrail` (ADR-035) dans la transaction de la commande. À l’ouverture, `FAILURE_EPISODE_STARTED` trace la DI, son heure déclarée, le début validé et le motif de l’écart le cas échéant. `FAILURE_EPISODE_START_CORRECTED` trace l’ancienne et la nouvelle heure, le motif et la nouvelle version. `FAILURE_EPISODE_RESTORED` trace l’heure effective et la nouvelle version. L’auteur et l’horodatage serveur sont ceux de l’événement. `REQUEST_ACCEPTED` conserve ses champs actuels et ajoute l’identifiant d’épisode s’il existe. Les détails restent dans la trace métier, hors de la route d’audit d’administration et des journaux applicatifs. Aucun nouveau stockage d’audit n’est nécessaire.

#### Intégrité et transactions

- Le [dictionnaire](data-dictionary.md#modèle-proposé-des-épisodes-de-panne-v19) détaille les colonnes et index. En base, une FK composite maintient chaque épisode sur sa machine et son site. Une DI ne peut porter un lien que si elle est `ACCEPTED` et du même site et équipement. Le lien d’un OT requiert sa DI et correspond à l’épisode de cette DI par FK composite. V13 impose déjà le même équipement et site et le caractère correctif. Les FK n’imposent pas la copie d’un lien facultatif vide côté OT. Le service `WorkOrders` copie systématiquement la valeur lue, et un test couvre ce cas. La base impose également la paire d’informations de remise en service, une fin au plus tôt au début, et une version positive ou nulle.
- Autoriser la session et le rôle `MAINTENANCE_MANAGER` avant le traitement HTTP. Dans chaque mutation, vérifier à nouveau le rôle et l’affectation au site avec les verrous partagés d’`Accounts`. Les lectures d’épisodes, y compris le filtre équipement, appliquent les droits du responsable dans le même instantané que les données. Une DI, machine ou panne hors périmètre répond comme un identifiant inconnu. Le rôle `ADMIN` seul n’accorde aucun accès. Les lectures existantes des DI par leur auteur et les commandes OT du technicien conservent leurs droits actuels.
- En acceptation, verrouiller la DI visible par `FOR UPDATE`, relire son statut, puis tenir les droits du responsable. Pour une ouverture, sérialiser la recherche des candidats et l’insertion par un verrou `FOR NO KEY UPDATE` sur l’équipement via le module `assets`. Pour choisir un épisode existant, tenir sa ligne en partage et vérifier son périmètre après la DI. Si les deux verrous métier sont nécessaires, l’ordre est DI → équipement → épisode. Une correction ou une remise en service verrouille seulement l’épisode visible par `FOR NO KEY UPDATE` avant le contrôle de version. Elle n’acquiert aucun verrou sur une DI ou un OT. Les commandes de planification et de transition conservent leurs verrous actuels sur l’OT. La création depuis une DI garde sa lecture partagée `FOR KEY SHARE` et l’insère dans la même transaction. Aucun chemin ne verrouille une DI après l’OT. Ainsi une création concurrente voit une DI acceptée avec son lien, ou reçoit le refus habituel si elle intervient avant l’acceptation.
- En concurrence, deux décisions portant sur une même DI produisent au plus une acceptation ou un rejet. Le perdant reçoit `409 REQUEST_ALREADY_DECIDED`, y compris après une réponse d’acceptation perdue, et relit la DI. Deux acceptations abrégées simultanées de DI distinctes sur la même machine voient successivement l’état sous le verrou équipement. En cas d’ambiguïté, la deuxième laisse la DI en attente du choix du responsable. Sur l’épisode, version et verrou empêchent l’écrasement d’une correction ou d’une remise en service. Après un délai réseau, la relecture indique le résultat déjà validé. Une répétition ne crée aucun deuxième événement. Un rollback annule l’ensemble de la décision, des liens et de l’audit. La création manuelle d’OT garde sa sémantique actuelle, qui autorise plusieurs OT par DI. Un retour incertain se traite par relecture, sans réémission automatique d’un POST de création.

#### Contrat HTTP proposé

| Route sous `/api/v1` | Contrat |
|---|---|
| `POST /intervention-requests/{requestId}/accept` | `200` et la DI. `{reason}` reste accepté. `{reason, failureEpisodeId}` désigne un épisode existant. `{reason, startedAt}` confirme explicitement l’ouverture d’un nouvel épisode. `startReason` est requis dans cette variante si l’heure diffère de la déclaration. Les variantes sont exclusives. |
| `POST /intervention-requests/{requestId}/reject` et `POST /work-orders` | Corps et codes actuels. Dans la création d’un OT par `requestId`, le lien d’épisode est déduit par le serveur. Les lectures et réponses destinées au responsable peuvent ajouter `failureEpisodeId`, nul pour une DI ou un OT non rattaché. |
| `GET /failure-episodes?equipmentId=…` | `200` avec `items` et `nextAfter`. L’identifiant de machine est obligatoire. Tri croissant par identifiant et curseur facultatif `after`, taille `limit` de 1 à 100, 50 par défaut. Les épisodes ouverts et remis en service permettent de choisir le même arrêt, y compris pour une DI tardive selon l’arbitrage ci-dessous. |
| `GET /failure-episodes/{episodeId}` | `200` avec `id`, `equipmentId`, `siteId`, `startedAt`, `validatedAt`, `validatedBy`, `restoredAt`, `restoredBy` et `version`. |
| `PUT /failure-episodes/{episodeId}/start` | `{startedAt, reason, version}`, retour `200` avec l’épisode corrigé. |
| `POST /failure-episodes/{episodeId}/restore` | `{restoredAt, version}`, retour `200` avec l’épisode remis en service. Aucune commande de création indépendante de l’acceptation d’une DI. |

Dates UTC au format actuel de `JsonRequests.instant` et motifs selon les règles INT-02 (1 à 1 000 caractères après retrait des espaces de bordure). Erreurs stables `400 INVALID_REQUEST` pour les formes invalides ou une chronologie incohérente, `401 SESSION_REJECTED`, `403 ACCESS_DENIED` ou `PASSWORD_CHANGE_REQUIRED`, `404 REQUEST_NOT_FOUND`, `EQUIPMENT_NOT_FOUND` ou `FAILURE_EPISODE_NOT_FOUND` selon la ressource inconnue ou hors site. Un épisode visible d’une autre machine refuse le rattachement en `400 FAILURE_EPISODE_EQUIPMENT_MISMATCH`. Les conflits métier proposés sont `409 REQUEST_ALREADY_DECIDED`, `FAILURE_EPISODE_SELECTION_REQUIRED`, `VERSION_CONFLICT` (avec `currentVersion` pour une version périmée) et `FAILURE_EPISODE_ALREADY_RESTORED` si une version courante désigne déjà un épisode remis en service. Le contrôle de version précède le contrôle d’état.

L’écran fusionné `ManagerRequests` envoie aujourd’hui `{reason}` et sait relire la liste après un `409`. Pour une DI sans arrêt, le corps actuel accepte sans épisode. Pour une DI avec arrêt et sans candidat plausible, il valide l’heure déclarée et ouvre l’épisode. En présence d’un candidat plausible, le conflit dédié demande le choix de l’utilisateur. L’écran actuel ne propose pas ce choix. L’écran étendu affiche le début déclaré, les candidats et les commandes de confirmation et de choix, avec une explication dédiée du conflit. Les champs existants de la DI et de l’OT restent disponibles et les lecteurs actuels tolèrent les champs supplémentaires. Lors de la mise en œuvre, distinguer les types d’entrée d’acceptation et de rejet dans `WebOpenApi`, qui exige aujourd’hui des schémas identiques, et régénérer le client. Adapter aussi les validateurs pour le champ facultatif réservé au responsable. Prévoir le déploiement de l’écran étendu avec le parcours d’acceptation afin que les responsables puissent résoudre ce conflit.

#### Arbitrages attendus de Mohamed BAGHDAD

| Point à décider | Recommandation et conséquence |
|---|---|
| **A1. Acceptation abrégée et ambiguïté.** Garder toute acceptation ancienne inconditionnelle, demander toujours un choix, ou adopter un défaut conditionnel. | Garder le corps `{reason}` et ouvrir automatiquement seulement en l’absence d’un épisode plausible et si la déclaration est cohérente. Pour une DI avec arrêt, retenir comme candidats un épisode ouvert sur la machine ou un épisode dont l’intervalle croise `[stoppedAt, requestedAt]`. Ce filtre avertit et ne rapproche rien automatiquement. Un ancien écran reçoit `409` sur les cas ambigus, et l’écran étendu permet de les résoudre. |
| **A2a. Épisodes ouverts sur une machine.** Imposer une unicité ou permettre plusieurs épisodes explicitement reconnus comme indépendants. | Ne pas ajouter d’unicité d’épisode ouvert. Le responsable distingue les arrêts indépendants par leurs DI respectives. Deux DI du même arrêt doivent partager l’épisode. |
| **A2b. Déclaration tardive.** Peut-elle rejoindre un épisode remis en service ? | Autoriser le rapprochement explicite si le responsable confirme qu’il s’agit du même arrêt. Le rattachement ne réouvre ni ne décale l’arrêt. |
| **A2c. DI sans arrêt déclaré.** Peut-elle être reliée ou ouvrir un épisode ? | Autoriser le rattachement explicite au même arrêt attesté et réserver l’ouverture à une DI qui porte une heure d’arrêt déclarée. Le corps abrégé accepte une DI sans arrêt sans créer de panne. |
| **A3. OT sans DI et historique.** Lier directement un OT correctif à un épisode, relier rétroactivement une DI acceptée ou se limiter à l’héritage depuis une DI. | Limiter V19 à l’héritage de la DI et conserver les liens après acceptation. Les anciens OT et DI sont utilisables sans reconstitution automatique. Un nouvel arrêt indépendant suit une nouvelle DI, conformément à ADR-003. |
| **A4a. Valeur corrigée.** Modifier la déclaration d’origine ou le début validé. | Conserver la déclaration et corriger le début validé avec motif et version. L’heure vue par l’opérateur garde le sens du signalement initial. |
| **A4b. Bornes de temps.** Autoriser l’égalité et définir les dates à refuser. | Recommander `startedAt ≤ validatedAt`, `startedAt ≤ restoredAt` et `restoredAt ≤ heure serveur de validation`. Autoriser un arrêt de durée nulle pour des heures saisies à la minute. Si l’heure déclarée est après celle de soumission, demander une confirmation explicite plutôt que de créer par défaut. Une correction qui placerait le début après la fin est refusée. |
| **A4c. Correction après remise en service.** Bloquer le début dès la fin ou conserver la correction auditée. | Autoriser la correction du début après remise en service si la chronologie reste valide. La fin et les OT restent inchangés. |
| **A5a. Heure de la remise en service.** Prendre uniquement l’heure du serveur ou demander l’heure constatée. | Saisir l’heure réelle et garder l’heure d’enregistrement dans l’audit. Une saisie tardive conserve ainsi la durée effective. |
| **A5b. Révision de la remise en service.** Modifier ou rouvrir un épisode déjà remis en service. | Traiter la première remise en service comme définitive dans cette tranche. Toute correction de fin ou réouverture demande une décision distincte. |
| **A6a. Accès en lecture.** Ouvrir le détail aux rôles qui lisent une DI ou un OT, ou le réserver au responsable. | Réserver les nouvelles lectures et métadonnées d’épisode au responsable dans ses sites. La consultation des DI et OT conserve le même périmètre. |
| **A6b. Accès à la trace.** Livrer une vue d’historique ou conserver la trace pour une lecture métier ultérieure. | Vérifier l’audit transactionnel en base dans cette tranche. Reporter sa lecture par API, sans exposer les événements par l’audit d’administration. |

#### Tests et découpage

- `PAN01_acceptsAndGroupsRequests` : acceptation motivée, ouverture et rattachement de deux DI au même arrêt, heure déclarée préservée, validation horodatée, refus d’un autre site ou équipement, rejet sans effet et contrôle du rôle. Tester les formes historiques et le conflit de sélection.
- `PAN01_preservesWorkOrderLink` : plusieurs OT correctifs issus des deux DI portent le même épisode. Une DI historique acceptée et les OT au lien nul restent utilisables. Cas d’un OT sans DI, cohérence des FK et rejet des liens hors machine, hors site et incompatibles avec la DI. Vérifier la création concurrente à l’acceptation.
- `PAN01_serializesAcceptanceAndAuditsCorrections` : deux décisions concurrentes sur la même DI, deux ouvertures abrégées sur une machine, réponse perdue, version périmée, correction motivée et rollback de la décision ou de l’audit. Utiliser des verrous PostgreSQL ou des barrières, une horloge injectée et des données fictives.
- `PAN02_restoreEndsDowntimeIndependently` : remise en service avant ou sans OT, durée entre début et remise en service, refus chronologique et hors périmètre, absence d’effet des transitions d’OT et concurrence avec une correction. Confirmer le comportement sur la clôture réelle lorsque INT-07 livre cette commande. `PAN02_restoreRetryRecordsOneEvent` vérifie le refus de répétition, la conservation de la première date et la présence d’un seul événement.
- `PAN01_legacyDecisionAndEpisodeSelectionOnWeb` : garder le corps d’acceptation et de rejet historique, expliquer le conflit de sélection et permettre de choisir sans perdre le motif. Vérifier que le client régénéré distingue les deux entrées et accepte une réponse sans lien.
- **R33 (G3)** : saisir deux DI sur une machine pour le même arrêt, valider le début, rattacher la deuxième DI et créer plusieurs OT. Vérifier un identifiant d’épisode unique, puis remettre la machine en service et relever l’intervalle. Faire évoluer les OT et vérifier que l’intervalle reste stable. La clôture réelle requiert INT-07. La contribution des intervalles et sessions relève de PAN-04. Consigner les résultats partiels et compléter la recette intégrée lorsque ces commandes existent.

| PR | Tranche proposée, chacune autour de 400 lignes modifiées hors migration et code généré |
|---|---|
| 1 · PAN-01 | V19, liens facultatifs, propagation depuis une DI acceptée dans `WorkOrders`, tests FK et compatibilité historique. Déployer cette propagation avant de permettre à l’acceptation de créer des liens, pour qu’aucun OT nouveau ne perde l’épisode. |
| 2 · PAN-01 | Acceptation et rapprochement transactionnels, audit initial, validation et tests de concurrence. Mettre à jour le contrat d’acceptation et distinguer ses types d’entrée. |
| 3 · PAN-01 | Lectures du responsable et correction motivée, contrôle de version et tests de périmètre. Intégrer la sélection et la correction de l’écran dans une PR dédiée si elle dépasse la taille cible, avec tests web et livraison coordonnée de l’acceptation. |
| 4 · PAN-02 | Remise en service, audit, tests de reprise et procédure R33. Intégrer la commande de l’écran dans une PR dédiée si nécessaire. |

Pour l’implémentation, mettre à jour le contrat HTTP, le dictionnaire et la matrice de tests dans les tranches qui les affectent. V19 est disponible sur la base `f7649d4`. Vérifier ce numéro au démarrage du développement.

- Alternatives écartées dans le modèle proposé : compter les DI ou les OT comme des pannes, créer un épisode à la seule création d’un OT et déduire la remise en service d’une clôture. Un déclencheur de recopie des liens remplacerait une commande métier existante par une écriture implicite.
- Conséquences : PAN-03, PAN-04, les KPI, la synchronisation et le mobile restent hors périmètre. PAN-04 peut ajouter ses propres `downtime_intervals` et `repair_sessions`, liés aux identifiants d’épisode ou d’OT, sans modifier les tables V19. Les deux bornes de l’épisode restent le début validé et la remise en service. La future agrégation devra définir le traitement des épisodes sans lignes détaillées et dédupliquer les intervalles, sans additionner le même arrêt issu de deux sources. Les sessions actives restent distinctes des temps humains déjà stockés.
- Condition de réexamen : besoin confirmé de rattacher un OT directement, de corriger une fin d’arrêt ou de gérer plusieurs intervalles de production pour un même épisode.
