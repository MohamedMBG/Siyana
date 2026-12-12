package ma.siyana;

import static org.assertj.core.api.Assertions.assertThat;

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
            "--spring.datasource.password=" + password
        };

        try (var context =
                SpringApplication.run(SiyanaBackendApplication.class, startupArguments)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject(schemaExists, Boolean.class)).isTrue();
            assertThat(
                            jdbc.queryForObject(
                                    """
                                    select count(*)
                                    from public.flyway_schema_history
                                    where version = '1'
                                      and script = 'V1__create_application_schema.sql'
                                      and success
                                    """,
                                    Long.class))
                    .isEqualTo(1L);
        }

        try (var context =
                SpringApplication.run(SiyanaBackendApplication.class, startupArguments)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(
                            jdbc.queryForObject(
                                    "select to_regclass('siyana.flyway_schema_history') is null",
                                    Boolean.class))
                    .isTrue();
        }
    }
}
