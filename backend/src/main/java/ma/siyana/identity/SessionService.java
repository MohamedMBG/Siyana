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
    private static final Pattern BEARER =
            Pattern.compile("Bearer +(\\S+)", Pattern.CASE_INSENSITIVE);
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

    record Tokens(String accessToken, String refreshToken, UUID accountId) {}

    record Account(UUID id, String passwordHash, boolean enabled) {}

    record Session(UUID id, UUID user) {}

    public static final class Rejected extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    static final class InvalidRequest extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    public Tokens login(
            String email, String password, String client, String address, String replaced) {
        String normalized =
                email == null || email.length() > 254 ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254
                || !EMAIL.matcher(normalized).matches()
                || password == null
                || password.isBlank()
                || password.length() > 72
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequest();
        }
        attempts.reserveAddress(hash("address\n" + address));
        String bucket = hash(normalized + "\n" + address);
        attempts.reserveAccount(bucket);
        Account account =
                jdbc
                        .query(
                                "SELECT id, password_hash, enabled FROM siyana.users WHERE email = ?",
                                (row, index) ->
                                        new Account(
                                                row.getObject(1, UUID.class),
                                                row.getString(2),
                                                row.getBoolean(3)),
                                normalized)
                        .stream()
                        .findFirst()
                        .orElse(null);
        // BCrypt runs outside any transaction so that slow checks hold no lock or connection.
        boolean matches =
                passwords.matches(
                        password, account == null ? missingPasswordHash : account.passwordHash());
        if (!matches || account == null || !account.enabled()) {
            throw new Rejected();
        }
        Tokens tokens =
                transactions.execute(status -> openSession(account.id(), client, bucket, replaced));
        if (tokens == null) {
            throw new Rejected();
        }
        return tokens;
    }

    private Tokens openSession(UUID user, String client, String bucket, String replaced) {
        UUID session = UUID.randomUUID();
        int opened =
                jdbc.update(
                        """
                        INSERT INTO siyana.refresh_sessions (id, user_id, client, refresh_until)
                        SELECT ?, id, ?, now() + interval '7 days' FROM siyana.users
                        WHERE id = ? AND enabled
                        """,
                        session,
                        client,
                        user);
        if (opened == 0) {
            return null;
        }
        // The new cookie overwrites the replaced one, whose session would stay valid but unheld.
        if (wellFormed(replaced)) {
            revoke(hash(replaced), client);
        }
        attempts.clearAccount(bucket);
        return issue(session, user, null);
    }

    @Transactional
    public Tokens refresh(String refreshToken, String client) {
        String presented = checkedHash(refreshToken);
        Session session =
                jdbc
                        .query(
                                """
                                SELECT s.id, s.user_id FROM siyana.refresh_sessions AS s
                                JOIN siyana.session_refresh_tokens AS t ON t.session_id = s.id
                                JOIN siyana.users AS u ON u.id = s.user_id AND u.enabled
                                WHERE t.token_hash = ?
                                AND ((t.token_hash = s.renewed_from
                                AND s.renewed_at > now() - interval '2 minutes')
                                OR t.presented_hash IS NOT DISTINCT FROM s.renewed_from)
                                AND s.client = ? AND NOT s.revoked
                                AND s.refresh_until > now() FOR UPDATE OF s
                                """,
                                (row, index) ->
                                        new Session(
                                                row.getObject(1, UUID.class),
                                                row.getObject(2, UUID.class)),
                                presented,
                                client)
                        .stream()
                        .findFirst()
                        .orElseThrow(Rejected::new);
        // Every pair issued for the last renewed token stays valid until one of them renews, so
        // retried or concurrent refreshes leave the client usable whichever response it keeps.
        // That token itself is replayable for two minutes after its first use (ADR-025); a
        // replay does not restart the window.
        jdbc.update(
                """
                UPDATE siyana.refresh_sessions SET
                renewed_at = CASE WHEN renewed_from IS NOT DISTINCT FROM ? THEN renewed_at
                                  ELSE now() END,
                renewed_from = ?
                WHERE id = ?
                """,
                presented,
                presented,
                session.id());
        return issue(session.id(), session.user(), presented);
    }

    public void logout(String refreshToken, String client) {
        revoke(checkedHash(refreshToken), client);
    }

    private void revoke(String tokenHash, String client) {
        jdbc.update(
                """
                UPDATE siyana.refresh_sessions SET revoked = true
                WHERE id = (SELECT session_id FROM siyana.session_refresh_tokens WHERE token_hash = ?)
                AND client = ? AND NOT revoked AND refresh_until > now()
                """,
                tokenHash,
                client);
    }

    /** Resolves the account of an {@code Authorization: Bearer} header value. */
    public UUID authorize(String authorization) {
        if (authorization != null) {
            var bearer = BEARER.matcher(authorization);
            if (bearer.matches()) return authenticate(bearer.group(1));
        }
        throw new Rejected();
    }

    public UUID authenticate(String accessToken) {
        UUID subject = accessTokens.subject(accessToken);
        return jdbc
                .query(
                        """
                        SELECT u.id FROM siyana.session_refresh_tokens AS t
                        JOIN siyana.refresh_sessions AS s ON s.id = t.session_id
                        JOIN siyana.users AS u ON u.id = s.user_id
                        WHERE t.access_hash = ? AND u.id = ? AND NOT s.revoked AND u.enabled
                        AND t.presented_hash IS NOT DISTINCT FROM s.renewed_from
                        AND s.refresh_until > now()
                        """,
                        (row, index) -> row.getObject(1, UUID.class),
                        hash(accessToken),
                        subject)
                .stream()
                .findFirst()
                .orElseThrow(Rejected::new);
    }

    private Tokens issue(UUID session, UUID user, String presented) {
        Tokens tokens = new Tokens(accessTokens.issue(user), token(), user);
        jdbc.update(
                """
                INSERT INTO siyana.session_refresh_tokens
                (token_hash, session_id, access_hash, presented_hash) VALUES (?, ?, ?, ?)
                """,
                hash(tokens.refreshToken()),
                session,
                hash(tokens.accessToken()),
                presented);
        return tokens;
    }

    private static String token() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean wellFormed(String token) {
        return token != null && token.length() == 43;
    }

    private static String checkedHash(String value) {
        if (!wellFormed(value)) {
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
