package ma.siyana.identity;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
final class AccessTokens {
    private static final String ISSUER = "urn:siyana:identity";
    private static final String AUDIENCE = "siyana-api";
    private static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final JwsHeader HEADER = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final Clock clock;

    AccessTokens(@Value("${siyana.auth.signing-key:}") String configuredKey, Clock clock) {
        this.clock = clock;
        var key = new SecretKeySpec(signingKey(configuredKey), "HmacSHA256");
        encoder = NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
        decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        timestamps,
                        new JwtClaimValidator<Instant>(
                                JwtClaimNames.EXP,
                                expiry -> expiry != null && clock.instant().isBefore(expiry)),
                        new JwtClaimValidator<String>(JwtClaimNames.ISS, ISSUER::equals),
                        new JwtClaimValidator<List<String>>(
                                JwtClaimNames.AUD,
                                audience -> List.of(AUDIENCE).equals(audience))));
    }

    String issue(UUID user) {
        var now = clock.instant();
        var claims =
                JwtClaimsSet.builder()
                        .issuer(ISSUER)
                        .audience(List.of(AUDIENCE))
                        .subject(user.toString())
                        .id(UUID.randomUUID().toString())
                        .issuedAt(now)
                        .notBefore(now)
                        .expiresAt(now.plus(LIFETIME))
                        .build();
        return encoder.encode(JwtEncoderParameters.from(HEADER, claims)).getTokenValue();
    }

    UUID subject(String token) {
        if (token == null || token.length() > 2048) {
            throw new SessionService.Rejected();
        }
        try {
            String subject = decoder.decode(token).getSubject();
            if (subject == null) {
                throw new SessionService.Rejected();
            }
            return UUID.fromString(subject);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new SessionService.Rejected();
        }
    }

    private static byte[] signingKey(String configuredKey) {
        if (configuredKey.isEmpty()) {
            byte[] key = new byte[32];
            RANDOM.nextBytes(key);
            return key;
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(configuredKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid session signing key encoding");
        }
        if (key.length < 32) {
            throw new IllegalArgumentException("Session signing key requires at least 32 bytes");
        }
        return key;
    }
}
