# Back-office React

Back-office React, TypeScript et Vite pour se connecter, consulter les équipements autorisés par le serveur, soumettre une demande d’intervention (DI) et suivre ses DI (INT-01). Le responsable maintenance y décide les DI de ses sites (INT-02), crée un OT depuis une DI acceptée ou sans DI (INT-03), puis l’ouvre, l’affecte et le planifie (INT-04), l’annule avant exécution ou l’interrompt après démarrage avec un motif (INT-05, ADR-002). Il y crée, modifie et désactive aussi les plans préventifs calendrier (PRE-01, ADR-046). Tant que le mot de passe du compte est temporaire, la session ouverte affiche seulement le formulaire de changement du mot de passe, sans autre appel à l’API ; un refus `403 PASSWORD_CHANGE_REQUIRED` y ramène aussi. Après le changement, la même session continue vers les équipements, sans nouvelle connexion. Le jeton d’accès reste en mémoire. Le renouvellement utilise le cookie de session HttpOnly et Secure.

La liste des équipements du back-office et la vue « Demandes d’intervention » utilisent les machines des sites du compte (GET /api/v1/machines), distinctes des équipements de synchronisation mobile. Depuis la liste, « QR code » ouvre l’étiquette d’une machine, avec son code et son nom, et « Imprimer » n’imprime que cette étiquette (EQ-03). Le QR contient l’UUID de la machine seul, que l’application mobile reconnaît (ADR-042). Le formulaire exige l’équipement, le symptôme sur une ligne de 1 à 1 000 caractères, la gravité et la présence d’un arrêt, avec son heure en cas d’arrêt, et refuse une DI incomplète avant tout envoi. Les heures sont saisies et affichées dans le fuseau du site (`Africa/Casablanca`) et envoyées en UTC. La liste « Mes demandes » montre pour chaque DI son état, l’identifiant du responsable qui l’a décidée et le motif. Un refus du serveur est expliqué d’après son code : saisie refusée, équipement hors périmètre ou rôle sans accès aux DI. La photo facultative d’INT-01 n’est pas proposée tant que le serveur ne la prend pas en charge (ADR-037).

En développement, [démarrer le backend](../backend/README.md) sur le port 8080. Vite lui transmet les requêtes `/api`. Utiliser `localhost` dans le navigateur. En production, servir l’interface en HTTPS et acheminer `/api` vers le backend sous la même origine. Configurer alors les en-têtes transférés de confiance décrits dans [l’API de session](../backend/session-api.md) : sans eux, le backend voit l’adresse du proxy et la limite de tentatives de connexion par adresse s’applique à tous les utilisateurs à la fois.

Le client refuse les redirections et valide les réponses de session, d’équipements, de machines et de DI. Lors d’un renouvellement, il compare l’identifiant de compte (`accountId`) de la session renouvelée à celui de la session ouverte. Il fait de même avant la déconnexion, qui révoque la session du cookie. Les onglets exécutent leurs requêtes de session une à la fois grâce à l’API Web Locks du navigateur : une connexion dans un autre onglet ne peut pas s’intercaler entre cette vérification et la déconnexion, ni un renouvellement entre le renouvellement d’un onglet et le rechargement de sa liste. Chaque requête vers l’API échoue après 15 secondes sans réponse complète, ce qui libère le verrou pour les autres onglets. Si un autre compte s’est connecté dans le navigateur entre-temps, il efface la session locale sans révoquer la session de l’autre compte et demande une nouvelle connexion. La déconnexion ferme la session du navigateur : les autres onglets ouverts sur le même compte affichent l’écran de connexion à leur prochain échange avec l’API. Il efface la session locale après confirmation de la déconnexion par l’API.

## Démarrage et vérifications

Utiliser la version Node.js indiquée dans `.node-version` et npm fourni avec Node. Depuis `backoffice/` :

```sh
npm ci
npm run dev
```

Ouvrir l’adresse affichée par Vite. Pour reproduire les vérifications de la CI et servir le résultat de production :

```sh
npm audit --audit-level=info
npm run typecheck
npm run lint
npm test
npm run build
npm run preview
```

## Interface

Les composants communs (icônes, statuts, messages, onglets, tableaux, motif obligatoire, bouton d’envoi et champs de mot de passe) sont dans `src/shared/ui.tsx`. Les couleurs et les mises en page sont dans `src/app/index.css`. Un statut est toujours écrit en toutes lettres, la couleur ne fait que l’appuyer. Sous 64 rem de large, chaque ligne de tableau devient une carte ; sous 48 rem, la navigation passe dans un menu. La police Noto Sans est servie par l’application, réduite aux caractères latins, sous [licence OFL](src/assets/OFL.txt).

Hors ligne, un bandeau l’annonce et les boutons d’envoi sont indisponibles ; la saisie reste modifiable. Quand le serveur refuse une décision ou une commande parce que la DI ou l’OT a changé entre-temps, l’écran explique le refus et recharge l’état actuel, sans renvoyer l’action.

### Ajouter un écran

Chaque écran a son dossier dans `src/features/` et exporte un composant qui reçoit `SectionProps` (`src/shared/section.ts`). Le crochet `useTasks` du même fichier exécute ses requêtes une à la fois et fournit le chargement, l’erreur et la confirmation à afficher avec `Feedback`. Une entrée dans `src/app/sections.ts` l’ajoute à la navigation : identifiant, icône, libellé de `src/app/fr.ts`, composant et, si un rôle est exigé, `access`. La session ne contient pas les rôles : `access` est une lecture que le serveur réserve au rôle de l’écran, exécutée après la connexion. Un refus `403 ACCESS_DENIED` retire l’entrée ; le serveur contrôle de nouveau chaque requête. `src/app/index.css` contient les seuls styles communs ; un style propre à un écran va dans un fichier CSS de son dossier, importé par son composant.

## Contrat OpenAPI

Après une modification des opérations de session, de lecture des équipements et des machines, de soumission, de suivi et de décision des DI, ou de création, de lecture, de planification, d’annulation et d’interruption des OT ou de gestion des plans préventifs dans le [contrat OpenAPI](../docs/openapi-v0.yml) ou les fichiers qu’il référence, régénérer `src/shared/openapi.ts` depuis la racine du dépôt avec le JDK 21 et les dépendances Maven du backend.

Sous Linux et macOS :

```sh
./backend/mvnw --batch-mode --no-transfer-progress --file backend/pom.xml dependency:build-classpath -Dmdep.outputFile=target/web-openapi.classpath
java --class-path "$(cat backend/target/web-openapi.classpath)" backoffice/tools/WebOpenApi.java
```

Sous Windows avec PowerShell :

```powershell
.\backend\mvnw.cmd --batch-mode --no-transfer-progress --file backend/pom.xml dependency:build-classpath "-Dmdep.outputFile=target/web-openapi.classpath"
java --class-path (Get-Content -Raw backend/target/web-openapi.classpath).Trim() backoffice/tools/WebOpenApi.java
```

Placer le routage et la configuration dans `src/app/`, les pages et composants métier dans `src/features/` et les services partagés dans `src/shared/`.

[Retour au dépôt Siyana](../Readme.md)
