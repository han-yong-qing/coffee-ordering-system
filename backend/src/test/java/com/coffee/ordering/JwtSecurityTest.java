package com.coffee.ordering;

import com.coffee.ordering.entity.Account;
import com.coffee.ordering.security.JwtService;
import com.coffee.ordering.service.AuthService;
import com.coffee.ordering.mapper.AccountMapper;
import com.coffee.ordering.service.WechatClient;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.*;
import java.util.Date;

class JwtSecurityTest {
    private static final String SECRET="test-only-secret-at-least-32-bytes-long";
    @Test void signatureIssuerAndExpiryAreValidated() throws Exception {
        MockEnvironment env=new MockEnvironment();env.setActiveProfiles("dev");
        JwtService service=new JwtService(SECRET,7200,env);
        Account user=new Account();user.setId(2L);user.setRole("USER");
        String token=service.issue(user);
        assertThat(service.decode(token).getSubject()).isEqualTo("2");
        assertThatThrownBy(()->service.decode(token.substring(0,token.length()-8)+"XXXXXXXX")).isInstanceOf(JwtException.class);
        for(String issuer:new String[]{"coffee-ordering","wrong-issuer"}) {
            SignedJWT jwt=new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),new JWTClaimsSet.Builder()
                    .subject("2").issuer(issuer).expirationTime(new Date(System.currentTimeMillis()+
                            ("wrong-issuer".equals(issuer)?120000:-120000))).build());
            jwt.sign(new MACSigner(SECRET));
            assertThatThrownBy(()->service.decode(jwt.serialize())).isInstanceOf(JwtException.class);
        }
    }
    @Test void productionRequiresStrongSecretAndCannotUseDeveloperLogin() {
        MockEnvironment prod=new MockEnvironment();prod.setActiveProfiles("prod");
        assertThatThrownBy(()->new JwtService("",7200,prod)).isInstanceOf(IllegalStateException.class);
        JwtService jwt=new JwtService(SECRET,7200,prod);
        AuthService auth=new AuthService(mock(AccountMapper.class),new BCryptPasswordEncoder(),jwt,mock(WechatClient.class),true,prod);
        assertThat(auth.options().get("devLoginEnabled")).isFalse();
        assertThatThrownBy(auth::devLogin).isInstanceOf(com.coffee.ordering.common.BusinessException.class);
    }
    @Test void developmentEphemeralKeysInvalidateTokensAfterRestart() {
        MockEnvironment dev=new MockEnvironment();dev.setActiveProfiles("dev");
        Account user=new Account();user.setId(2L);user.setRole("USER");
        JwtService first=new JwtService("",7200,dev),second=new JwtService("",7200,dev);
        String token=first.issue(user);
        assertThatThrownBy(()->second.decode(token)).isInstanceOf(JwtException.class);
    }
}
