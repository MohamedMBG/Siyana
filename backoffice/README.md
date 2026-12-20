# Back-office React

Socle React, TypeScript et Vite pour le back-office Siyana. Le projet affiche une page de démarrage en français, sans données fictives ni connexion au serveur. Authentification et parc relèvent des tickets suivants du sprint.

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

Placer le routage et la configuration dans `src/app/`, les pages et composants métier dans `src/features/` et les services partagés dans `src/shared/`.

[Retour au dépôt Siyana](../Readme.md)
