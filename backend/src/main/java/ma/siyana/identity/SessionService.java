package ma.siyana.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SessionService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String EMAIL_ATOM = "[\\p{L}\\p{M}\\p{N}!#$%&'*+/=?^_`{|}~+-]+";
    private static final String DOMAIN_LABEL =
            "[\\p{L}\\p{N}](?:[\\p{L}\\p{M}\\p{N}-]{0,61}[\\p{L}\\p{M}\\p{N}])?";
    private static final Pattern EMAIL =
            Pattern.compile(
                    EMAIL_ATOM
                            + "(?:\\."
                            + EMAIL_ATOM
                            + ")*@"
                            + DOMAIN_LABEL
                            + "(?:\\."
                            + DOMAIN_LABEL
                            + ")+");
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String missingPasswordHash = passwords.encode(token());
    private final JdbcTemplate jdbc;
    private final AccessTokens accessTokens;
    private final LoginAttemptLimits attempts;
    private final TransactionTemplate transactions;

    SessionService(
            DataSource dataSource,
            AccessTokens accessTokens,
            LoginAttemptLimits attempts,
            PlatformTransactionManager transactionManager) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.accessTokens = accessTokens;
        this.attempts = attempts;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    record Tokens(String accessToken, String refreshToken) {}

    record Account(UUID id, String passwordHash, boolean enabled) {}

    record Session(UUID id, UUID user) {}

    public static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class InvalidLogin extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public Tokens login(String email, String password, String client, String address) {
        String normalized =
                email == null || email.length() > 254 ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254
                || !EMAIL.matcher(normalized).matches()
                || password == null
                || password.isBlank()
                || password.length() > 72
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidLogin();
        }
        attempts.reserveAddress(hash("address\n" + address));
        Tokens tokens =
                transactions.execute(status ->
                        verifyLogin(normalized, password, client, normalized + "\n" + address));
        if (tokens == null) {
            throw new Rejected();
        }
        return tokens;
    }

    private Tokens verifyLogin(String email, String password, String client, String accountKey) {
        String bucket = hash(accountKey);
        attempts.reserveAccount(bucket);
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
                                email)
                        .stream()
                        .findFirst()
                        .orElse(null);
        boolean matches =
                passwords.matches(
                        password, account == null ? missingPasswordHash : account.passwordHash());
        if (!matches || account == null || !account.enabled()) {
            return null;
        }
        attempts.clearAccount(bucket);
        UUID session = UUID.randomUUID();
        Tokens tokens = issue(account.id());
        String refreshHash = hash(tokens.refreshToken());
        jdbc.update(
                """
                INSERT INTO siyana.refresh_sessions
                (id, user_id, client, access_hash, refresh_hash, refresh_until)
                VALUES (?, ?, ?, ?, ?, now() + interval '7 days')
                """,
                session,
                account.id(),
                client,
                hash(tokens.accessToken()),
                refreshHash);
        rememberRefreshToken(session, refreshHash);
        return tokens;
    }

    @Transactional
    public Tokens refresh(String refreshToken, String client) {
        String presented = checkedHash(refreshToken);
        Session session =
                jdbc
                        .query(
                                """
                                SELECT s.id, s.user_id FROM siyana.refresh_sessions AS s
                                JOIN siyana.users AS u ON u.id = s.user_id AND u.enabled
                                WHERE (s.refresh_hash = ? OR s.previous_refresh_hash = ?)
                                AND s.client = ? AND NOT s.revoked
                                AND s.refresh_until > now() FOR UPDATE OF s
                                """,
                                (row, index) ->
                                        new Session(
                                                row.getObject(1, UUID.class),
                                                row.getObject(2, UUID.class)),
                                presented,
                                presented,
                                client)
                        .stream()
                        .findFirst()
                        .orElseThrow(Rejected::new);
        Tokens tokens = issue(session.user());
        String refreshHash = hash(tokens.refreshToken());
        // The presented token stays valid until its successor is used: a lost response can retry.
        jdbc.update(
                """
                UPDATE siyana.refresh_sessions
                SET access_hash = ?, refresh_hash = ?, previous_refresh_hash = ? WHERE id = ?
                """,
                hash(tokens.accessToken()),
                refreshHash,
                presented,
                session.id());
        rememberRefreshToken(session.id(), refreshHash);
        return tokens;
    }

    public void logout(String refreshToken, String client) {
        jdbc.update(
                """
                UPDATE siyana.refresh_sessions SET revoked = true
                WHERE id = (SELECT session_id FROM siyana.session_refresh_tokens WHERE token_hash = ?)
                AND client = ? AND NOT revoked AND refresh_until > now()
                """,
                checkedHash(refreshToken),
                client);
    }

    public UUID authenticate(String accessToken) {
        UUID subject = accessTokens.subject(accessToken);
        return jdbc
                .query(
                        """
                        SELECT u.id FROM siyana.refresh_sessions AS s
                        JOIN siyana.users AS u ON u.id = s.user_id
                        WHERE s.access_hash = ? AND u.id = ? AND NOT s.revoked AND u.enabled
                        AND s.refresh_until > now()
                        """,
                        (row, index) -> row.getObject(1, UUID.class),
                        hash(accessToken),
                        subject)
                .stream()
                .findFirst()
                .orElseThrow(Rejected::new);
    }

    private void rememberRefreshToken(UUID session, String tokenHash) {
        jdbc.update(
                "INSERT INTO siyana.session_refresh_tokens (session_id, token_hash) VALUES (?, ?)",
                session,
                tokenHash);
    }

    private Tokens issue(UUID user) {
        return new Tokens(accessTokens.issue(user), token());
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
