# Validation du cas fictif et décisions G1 restantes

**État au 8 décembre 2026 — accord sur le volet terrain confirmé par l’équipe projet.**

Le 8 décembre 2026, l’équipe Siyana a confirmé l’accord de l’encadrant sur la PME fictive de conditionnement, la dispense d’entretien métier (#4) et la dispense de diffusion du questionnaire (#5). Le questionnaire préparé reste dans le dossier. Aucun entretien autorisé ni aucune diffusion n’ont eu lieu. Aucune réponse ni observation d’atelier n’a été recueillie. [ADR-017](decisions.md#adr-017--pme-fictive-et-dispenses-de-terrain-133) · [Décision #133](https://github.com/MohamedMBG/Siyana/issues/133)

**Hypothèses du cas étudié**

| Étape | Hypothèse de travail | Point à vérifier si un terrain devient accessible |
|---|---|---|
| Signalement | Dans une PME fictive de conditionnement, l’opérateur note l’arrêt dans le cahier de quart et appelle le responsable maintenance. Celui-ci fixe la priorité et contacte le technicien. | Quel support fait foi, qui décide de la priorité et à quel moment ? |
| Intervention | Le technicien diagnostique la panne. Si une pièce est nécessaire, le magasinier la remet et consigne la sortie dans un tableur. | Qui remet la pièce et quand la quantité est-elle mise à jour ? |
| Reprise | La production confirme la remise en service. Le technicien retranscrit ses notes et le responsable classe le compte rendu. | Qui confirme la reprise et comment son heure se distingue-t-elle de celle du compte rendu ? |

Les ressaisies, retards de mise à jour du stock et confusions d’horodatage sont des difficultés **supposées**. Leur fréquence et leurs effets restent inconnus. Le modèle par rôle précise qui prend la main à chaque étape. [CDC, sections 5 et 6](cdc.md) · [BPMN de l’existant supposé](etude-existant.md#bpmn-de-lexistant-supposé)

**Éléments vérifiables à ce jour**

L’étude documentaire cite les fonctions décrites par Odoo Maintenance et openMAINT, avec leurs sources et leurs limites. L’équipe a également préparé un questionnaire par rôle, le processus cible et des maquettes. Ces travaux permettent d’examiner la cohérence du projet. La représentativité du scénario auprès d’une PME reste à établir. [Étude de l’existant](etude-existant.md) · [Questionnaire](questionnaire-terrain.md) · [BPMN cible](bpmn-cible.md) · [Maquettes](maquettes.md)

## Décisions distinctes à recueillir pour G1

- Relecture et validation du CDC par l’encadrant avant la création de `cdc-v1.0`. [Projet de CDC](cdc.md)
- Arbitrage du périmètre, de la capacité ou du calendrier. Le backlog reste estimé à 609 h pour un plafond actuel de 360 h. Le scénario de 24 semaines porterait ce plafond à 660 h et reste soumis à décision. [Estimation et ventilation proposées](estimation-backlog.md)
- Précisions de l’encadrant sur D-06 et confirmation du français comme langue de l’interface (D-08). [Registre des décisions](decisions.md)
