package ma.siyana.identity;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Password hashing, policy and temporary passwords (ADR-034). */
@Component
class Passwords {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    String hash(String password) {
        return encoder.encode(password);
    }

    boolean matches(String password, String hash) {
        return encoder.matches(password, hash);
    }

    /** BCrypt ignores bytes beyond the 72nd, so longer passwords are refused. */
    static boolean acceptable(String password) {
        return password != null
                && !password.isBlank()
                && password.length() >= 12
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    /** 20 URL-safe characters carrying 120 random bits. */
    static String temporary() {
        byte[] bytes = new byte[15];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
