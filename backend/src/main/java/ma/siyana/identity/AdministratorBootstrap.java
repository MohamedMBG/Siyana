package ma.siyana.identity;

import java.util.UUID;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the first administrator of an empty installation from the deployment configuration
 * (ADR-034). Once any account exists, the configuration is ignored.
 */
@Component
class AdministratorBootstrap implements ApplicationRunner {
    /** Advisory lock key that serialises bootstraps of instances starting together. */
    static final long LOCK = 0x5359414e41424f4fL;

    private static final Logger LOG = LoggerFactory.getLogger(AdministratorBootstrap.class);
    private final String email;
    private final String password;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Passwords passwords;

    AdministratorBootstrap(
            @Value("${siyana.bootstrap.admin-email:}") String email,
            @Value("${siyana.bootstrap.admin-password:}") String password,
            DataSource dataSource,
            PlatformTransactionManager transactionManager,
            Passwords passwords) {
        this.email = email;
        this.password = password;
        this.jdbc = new JdbcTemplate(dataSource);
        this.transactions = new TransactionTemplate(transactionManager);
        this.passwords = passwords;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        Boolean created = transactions.execute(status -> bootstrap());
        if (Boolean.TRUE.equals(created)) {
            LOG.info("First administrator account created; its password must be changed");
        }
    }

    // Messages name the property, never its value.
    private boolean bootstrap() {
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(?)::text", String.class, LOCK);
        if (Boolean.TRUE.equals(
                jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM siyana.users)", Boolean.class))) {
            return false;
        }
        String normalized = SessionService.normalizedEmail(email);
        if (normalized == null) {
            throw new IllegalStateException("siyana.bootstrap.admin-email is not a valid email");
        }
        if (!Passwords.acceptable(password)) {
            throw new IllegalStateException(
                    "siyana.bootstrap.admin-password must have 12 to 72 characters and at most"
                            + " 72 UTF-8 bytes");
        }
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO siyana.users (id, email, password_hash, must_change_password)
                VALUES (?, ?, ?, true)
                """,
                id,
                normalized,
                passwords.hash(password));
        jdbc.update("INSERT INTO siyana.user_roles (user_id, role) VALUES (?, 'ADMIN')", id);
        return true;
    }
}
