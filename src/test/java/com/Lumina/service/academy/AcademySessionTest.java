package com.Lumina.service.academy;
import com.Lumina.service.JwtService;
import com.Lumina.entity.identity.User;
import com.Lumina.configuration.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
class AcademySessionTest {
    @Test void credentialVersionRevokesOldTokensWithoutRejectingImmediateNewLogin(){
        var jwt=new JwtService();ReflectionTestUtils.setField(jwt,"secretKey",java.util.Base64.getEncoder().encodeToString(new byte[32]));ReflectionTestUtils.setField(jwt,"expirationTime",3600000L);
        var user=User.builder().email("qa@example.test").fullName("QA").build();var principal=new UserPrincipal(user);
        String old=jwt.generateToken(principal);assertTrue(jwt.isTokenValid(old,principal));user.setCredentialsVersion(1);
        assertFalse(jwt.isTokenValid(old,principal));assertTrue(jwt.isTokenValid(jwt.generateToken(principal),principal));
    }
}
