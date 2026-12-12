# Backend instructions

The root repository rules apply. Spring Boot starts from the `ma.siyana` package. Keep domain code under the module packages documented in [README.md](README.md). ADR-018 records the versions.

Run the backend build and tests from `backend/` with a fresh PostgreSQL 17.12 test database. Follow the [test database setup](README.md#vérifications-locales) before each run.

- Linux and macOS: `./mvnw --batch-mode --no-transfer-progress clean verify`
- Windows: `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify`

Place Flyway migrations in `src/main/resources/db/migration/`. Hibernate validates the schema at startup. Flyway owns schema changes.
