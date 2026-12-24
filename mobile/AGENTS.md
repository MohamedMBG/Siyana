# Mobile instructions

The root repository rules apply. ADR-020 records the local storage decision and ADR-026 the session token storage. The data dictionary describes the SQLite schema and the pending operation states.

Use Flutter 3.47.9 with its bundled Dart, JDK 21 and a complete Android SDK. From `mobile/`, run the same checks as CI:

```sh
flutter pub get --enforce-lockfile
dart format --output=none --set-exit-if-changed lib test
flutter analyze
flutter test --coverage
flutter build apk --debug
```

CI also requires at least 80 % line coverage on `lib/features/reports/report_store.dart`. Physical device recette steps are in [README.md](README.md#recette-physique).
