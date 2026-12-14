package ma.siyana.identity;

import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class LoginAttemptLimits {
    static final int WINDOW_SECONDS = 60;
    private static final int ACCOUNT_LIMIT = 5;
    private static final int GLOBAL_LIMIT = 120;
    private static final String GLOBAL_BUCKET = "global";
    private final JdbcTemplate jdbc;

    LoginAttemptLimits(DataSource dataSource) {
        jdbc = new JdbcTemplate(dataSource);
    }

    @Transactional
    public void reserveGlobal() {
        reserve(GLOBAL_BUCKET, GLOBAL_LIMIT);
        jdbc.update(
                """
                DELETE FROM siyana.login_attempts WHERE bucket IN (
                    SELECT bucket FROM siyana.login_attempts
                    WHERE expires_at <= statement_timestamp() AND bucket <> ?
                    FOR UPDATE SKIP LOCKED
                )
                """,
                GLOBAL_BUCKET);
    }

    void reserveAccount(String bucket) {
        reserve(bucket, ACCOUNT_LIMIT);
    }

    void clearAccount(String bucket) {
        jdbc.update("DELETE FROM siyana.login_attempts WHERE bucket = ?", bucket);
    }

    private void reserve(String bucket, int limit) {
        int count =
                jdbc.update(
                        """
                        INSERT INTO siyana.login_attempts AS a (bucket, attempts, expires_at)
                        VALUES (?, 1, statement_timestamp() + make_interval(secs => ?))
                        ON CONFLICT (bucket) DO UPDATE SET
                            attempts = CASE WHEN a.expires_at <= statement_timestamp()
                                            THEN 1 ELSE a.attempts + 1 END,
                            expires_at = CASE WHEN a.expires_at <= statement_timestamp()
                                              THEN EXCLUDED.expires_at ELSE a.expires_at END
                        WHERE a.expires_at <= statement_timestamp() OR a.attempts < ?
                        """,
                        bucket,
                        WINDOW_SECONDS,
                        limit);
        if (count == 0) {
            throw new Throttled();
        }
    }

    static final class Throttled extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
