package ma.siyana;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class SiyanaBackendApplicationTest {

    @Test
    void SOC04_appliesInitialMigrationOnEmptyPostgreSqlAndRestarts() {
        String url = "jdbc:postgresql://127.0.0.1:54329/siyana";
        String username = "siyana";
        String password = "siyana-test";
        var beforeStartup = new JdbcTemplate(new DriverManagerDataSource(url, username, password));
        String schemaExists = "select exists (select 1 from pg_namespace where nspname = 'siyana')";
        String successfulV1InstalledOn =
                """
                select installed_on
                from public.flyway_schema_history
                where version = '1'
                  and script = 'V1__create_application_schema.sql'
                  and success
                """;

        assertThat(beforeStartup.queryForObject(schemaExists, Boolean.class)).isFalse();
        assertThat(
                        beforeStartup.queryForObject(
                                "select to_regclass('public.flyway_schema_history') is null",
                                Boolean.class))
                .isTrue();

        String[] startupArguments = {
            "--server.address=127.0.0.1",
            "--server.port=0",
            "--spring.datasource.url=" + url,
            "--spring.datasource.username=" + username,
            "--spring.datasource.password=" + password,
            "--siyana.auth.signing-key=" + signingKey()
        };

        LocalDateTime installedOn;
        try (var context =
                SpringApplication.run(SiyanaBackendApplication.class, startupArguments)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject(schemaExists, Boolean.class)).isTrue();
            installedOn = jdbc.queryForObject(successfulV1InstalledOn, LocalDateTime.class);
            assertThat(installedOn).isNotNull();
        }

        try (var context =
                SpringApplication.run(SiyanaBackendApplication.class, startupArguments)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject(schemaExists, Boolean.class)).isTrue();
            assertThat(jdbc.queryForObject(successfulV1InstalledOn, LocalDateTime.class))
                    .isEqualTo(installedOn);
            assertThat(
                            jdbc.queryForObject(
                                    "select to_regclass('siyana.flyway_schema_history') is null",
                                    Boolean.class))
                    .isTrue();
        }
    }

    private static String signingKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
