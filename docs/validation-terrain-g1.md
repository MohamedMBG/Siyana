# Demande de validation du cas fictif de Siyana

**Projet de courrier du 8 décembre 2026, à transmettre à l’encadrant. Décision en attente.**

**Objet — Sprint 1 de Siyana : utilisation d’une PME fictive pour l’étude de l’existant**

Bonjour,

Dans le cadre du PFA Siyana à l’EMSI Rabat, nous préparons un système de gestion de maintenance pour PME industrielles. Le 8 décembre 2026, notre équipe a approuvé la PME fictive de conditionnement comme référence, ainsi que les dispenses d’entretien métier et de diffusion du questionnaire. Aucun entretien autorisé ni aucune diffusion n’ont eu lieu. Aucune réponse ni observation d’atelier n’a été recueillie. Nous sollicitons votre accord sur le cas fictif et sur les deux dispenses pour le sprint 1. [Décision de l’équipe](decisions.md#adr-017--pme-fictive-et-dispenses-de-terrain-133)

**Hypothèses du cas étudié**

| Étape | Hypothèse de travail | Point à vérifier si un terrain devient accessible |
|---|---|---|
| Signalement | Dans une PME fictive de conditionnement, l’opérateur note l’arrêt dans le cahier de quart et appelle le responsable maintenance. Celui-ci fixe la priorité et contacte le technicien. | Quel support fait foi, qui décide de la priorité et à quel moment ? |
| Intervention | Le technicien diagnostique la panne. Si une pièce est nécessaire, le magasinier la remet et consigne la sortie dans un tableur. | Qui remet la pièce et quand la quantité est-elle mise à jour ? |
| Reprise | La production confirme la remise en service. Le technicien retranscrit ses notes et le responsable classe le compte rendu. | Qui confirme la reprise et comment son heure se distingue-t-elle de celle du compte rendu ? |

Les ressaisies, retards de mise à jour du stock et confusions d’horodatage sont des difficultés **supposées**. Leur fréquence et leurs effets restent inconnus. Le modèle par rôle précise qui prend la main à chaque étape. [CDC, sections 5 et 6](cdc.md) · [BPMN de l’existant supposé](etude-existant.md#bpmn-de-lexistant-supposé)

**Éléments vérifiables à ce jour**

L’étude documentaire cite les fonctions décrites par Odoo Maintenance et openMAINT, avec leurs sources et leurs limites. L’équipe a également préparé un questionnaire par rôle, le processus cible et des maquettes. Ces travaux permettent d’examiner la cohérence du projet. La représentativité du scénario auprès d’une PME reste à établir. [Étude de l’existant](etude-existant.md) · [Questionnaire](questionnaire-terrain.md) · [BPMN cible](bpmn-cible.md) · [Maquettes](maquettes.md)

**Décision sollicitée**

1. Pour le ticket #4, acceptez-vous de dispenser le sprint 1 de l’entretien métier sur la base du processus fictif documenté ?
2. Pour le ticket #5, acceptez-vous de dispenser le sprint 1 de la diffusion du questionnaire et de conserver le questionnaire préparé dans le dossier ?

Merci de préciser, pour chaque dispense, votre décision, sa date et les éventuelles conditions. Le journal du sprint consignera ces décisions.

Pour la porte G1, nous sollicitons aussi votre relecture du CDC avant sa version `cdc-v1.0` et votre arbitrage sur la prolongation proposée, qui porte le plafond de 360 h à 660 h pour 609 h de travail estimé. Merci également de nous préciser la politique de l’établissement sur l’usage des outils génératifs (D-06) et de confirmer le français comme langue de l’interface (D-08). [Estimation et ventilation proposées](estimation-backlog.md) · [Registre des décisions](decisions.md)

Merci pour votre retour,

L’équipe Siyana
