package ma.siyana.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String missingPasswordHash = passwords.encode(token());
    private final JdbcTemplate jdbc;

    public SessionService(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    record Tokens(String accessToken, String refreshToken) {}

    record Account(UUID id, String passwordHash, boolean enabled) {}

    public static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    @Transactional
    public Tokens login(String email, String password, String client) {
        if (email == null
                || email.isBlank()
                || email.length() > 254
                || password == null
                || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new Rejected();
        }
        Account account =
                jdbc
                        .query(
                                """
                                SELECT id, password_hash, enabled FROM siyana.users
                                WHERE email = ? FOR UPDATE
                                """,
                                (row, index) ->
                                        new Account(
                                                row.getObject(1, UUID.class),
                                                row.getString(2),
                                                row.getBoolean(3)),
                                email.strip().toLowerCase(Locale.ROOT))
                        .stream()
                        .findFirst()
                        .orElse(null);
        boolean matches =
                passwords.matches(
                        password, account == null ? missingPasswordHash : account.passwordHash());
        if (!matches || account == null || !account.enabled()) {
            throw new Rejected();
        }
        Tokens tokens = issue();
        jdbc.update(
                """
                INSERT INTO siyana.refresh_sessions
                (id, user_id, client, access_hash, refresh_hash, access_until, refresh_until)
                VALUES (?, ?, ?, ?, ?, now() + interval '10 minutes', now() + interval '7 days')
                """,
                UUID.randomUUID(),
                account.id(),
                client,
                hash(tokens.accessToken()),
                hash(tokens.refreshToken()));
        return tokens;
    }

    @Transactional
    public Tokens refresh(String refreshToken, String client) {
        Tokens tokens = issue();
        int count =
                jdbc.update(
                        """
                        UPDATE siyana.refresh_sessions AS s
                        SET access_hash = ?, refresh_hash = ?, access_until = now() + interval '10 minutes'
                        FROM siyana.users AS u WHERE u.id = s.user_id AND u.enabled
                        AND s.refresh_hash = ? AND s.client = ? AND NOT s.revoked AND s.refresh_until > now()
                        """,
                        hash(tokens.accessToken()),
                        hash(tokens.refreshToken()),
                        checkedHash(refreshToken),
                        client);
        if (count != 1) {
            throw new Rejected();
        }
        return tokens;
    }

    public void logout(String refreshToken, String client) {
        jdbc.update(
                "UPDATE siyana.refresh_sessions SET revoked = true WHERE refresh_hash = ? AND client = ?",
                checkedHash(refreshToken),
                client);
    }

    public UUID authenticate(String accessToken) {
        return jdbc
                .query(
                        """
                        SELECT u.id FROM siyana.refresh_sessions AS s
                        JOIN siyana.users AS u ON u.id = s.user_id
                        WHERE s.access_hash = ? AND NOT s.revoked AND u.enabled
                        AND s.access_until > now() AND s.refresh_until > now()
                        """,
                        (row, index) -> row.getObject(1, UUID.class),
                        checkedHash(accessToken))
                .stream()
                .findFirst()
                .orElseThrow(Rejected::new);
    }

    private static Tokens issue() {
        return new Tokens(token(), token());
    }

    private static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String checkedHash(String value) {
        if (value == null || value.length() != 43) {
            throw new Rejected();
        }
        return hash(value);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
