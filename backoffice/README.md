# Back-office React

Socle React, TypeScript et Vite pour le back-office Siyana. Le projet permet de se connecter et de consulter les équipements autorisés par le serveur. Le jeton d'accès reste en mémoire ; le renouvellement repose sur le cookie HttpOnly/Secure.

En développement, Vite transmet /api au backend local sur localhost:8080. Utiliser localhost dans le navigateur. En production, servir l'interface en HTTPS et acheminer /api vers le backend sous la même origine.

Le client refuse les redirections de l’API. Il vérifie le jeton et la liste des équipements avant de les utiliser. Une déconnexion réussie exige le statut HTTP 204.

## Démarrage et vérifications

Utiliser la version Node.js indiquée dans `.node-version` et npm fourni avec Node. Depuis `backoffice/` :

```sh
npm ci
npm run dev
```

Ouvrir l’adresse affichée par Vite. Pour reproduire les vérifications de la CI et servir le résultat de production :

```sh
npm run typecheck
npm run lint
npm test
npm run build
npm run preview
```

Placer le routage et la configuration dans `src/app/`, les pages et composants métier dans `src/features/` et les services partagés dans `src/shared/`.

[Retour au dépôt Siyana](../Readme.md)
