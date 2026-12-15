package ma.siyana.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class AccessTokensTest {
    @Test
    void NFRSEC02_requiresSignatureIssuerAudienceAndValidDates() {
        byte[] key = randomKey();
        var now = Instant.parse("2026-12-14T12:00:00Z");
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var tokens = new AccessTokens(Base64.getEncoder().encodeToString(key), clock);
        UUID user = UUID.randomUUID();
        assertThat(tokens.subject(tokens.issue(user))).isEqualTo(user);

        var valid =
                JwtClaimsSet.builder()
                        .issuer("urn:siyana:identity")
                        .audience(List.of("siyana-api"))
                        .subject(user.toString())
                        .notBefore(now)
                        .expiresAt(now.plusSeconds(600))
                        .build();
        assertThat(tokens.subject(sign(key, valid))).isEqualTo(user);
        for (var invalid :
                List.of(
                        sign(randomKey(), valid),
                        sign(key, JwtClaimsSet.from(valid).issuer("urn:siyana:other").build()),
                        sign(key, JwtClaimsSet.from(valid).audience(List.of("other-api")).build()),
                        sign(key, JwtClaimsSet.from(valid).expiresAt(now).build()),
                        sign(
                                key,
                                JwtClaimsSet.from(valid).notBefore(now.plusSeconds(60)).build()))) {
            assertThatThrownBy(() -> tokens.subject(invalid))
                    .isInstanceOf(SessionService.Rejected.class);
        }
    }

    @Test
    void NFRSEC02_refusesToStartWithoutSigningKey() {
        assertThatThrownBy(() -> new AccessTokens("", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("siyana.auth.signing-key");
    }

    private static String sign(byte[] key, JwtClaimsSet claims) {
        var signer = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(key, "HmacSHA256")).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return signer.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static byte[] randomKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
