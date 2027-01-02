# Back-office instructions

The root repository rules apply. ADR-028 records the toolchain and dependency versions. Keep routing and configuration in `src/app/`, business pages and components in `src/features/` and shared services in `src/shared/`, as described in [README.md](README.md).

Use the Node.js version in `.node-version` and the npm bundled with it. From `backoffice/`, run the same checks as CI:

```sh
npm ci
npm audit --audit-level=info
npm run typecheck
npm run lint
npm test
npm run build
```

`src/shared/openapi.ts` is generated from `docs/openapi-v0.yml`. Regenerate it with the [OpenAPI commands](README.md#contrat-openapi) after a change to the session, equipment, machine, intervention request, work order or preventive plan operations it uses; never edit it by hand.
