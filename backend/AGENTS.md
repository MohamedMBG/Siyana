# Backend instructions

The root repository rules apply. Spring Boot starts from the `ma.siyana` package. Keep domain code under the module packages documented in [README.md](README.md). ADR-018 records the versions.

Run the backend build and tests from `backend/` with a fresh PostgreSQL 17.12 test database. Follow the [test database setup](README.md#vérifications-locales) before each run.

- Linux and macOS (requires `unzip` on `PATH`): `./mvnw --batch-mode --no-transfer-progress clean verify`
- Windows: `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify`

The build fails on a format difference, a compiler warning or a SpotBugs finding. Fix formatting with `./mvnw spotless:apply`. CI also scans the resolved dependencies; the [local commands](README.md#vérifications-locales) are in the backend guide. ADR-019 records these gates and the ones that start with the first domain module.

Place Flyway migrations in `src/main/resources/db/migration/`. Hibernate validates the schema at startup. Flyway owns schema changes.
