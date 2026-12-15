package com.coffee.ordering.security;

import com.coffee.ordering.entity.Account;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;

@Service
public class JwtService {
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final long lifetime;

    public JwtService(@Value("${app.jwt.secret:}") String secret,
                      @Value("${app.jwt.expiration-seconds:7200}") long lifetime, Environment environment) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            if (!secret.isBlank() || !environment.acceptsProfiles(Profiles.of("dev")) || environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("JWT_SECRET 必须配置至少 32 字节随机密钥");
            }
            // 开发模式未配置时使用进程级随机密钥，重启后旧令牌失效。
            key = new byte[32];
            new SecureRandom().nextBytes(key);
        }
        if (lifetime < 60 || lifetime > 86400) throw new IllegalStateException("JWT 有效期应为 60～86400 秒");
        this.lifetime = lifetime;
        SecretKeySpec signingKey = new SecretKeySpec(key, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(signingKey));
        decoder = NimbusJwtDecoder.withSecretKey(signingKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("coffee-ordering"));
    }

    public String issue(Account account) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("coffee-ordering")
                .subject(account.getId().toString()).issuedAt(now).expiresAt(now.plusSeconds(lifetime))
                .claim("role", account.getRole()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    public Jwt decode(String token) { return decoder.decode(token); }
    public long lifetime() { return lifetime; }
}
