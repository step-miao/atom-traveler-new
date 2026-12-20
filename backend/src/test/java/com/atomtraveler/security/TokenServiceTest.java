package com.atomtraveler.security;

import com.atomtraveler.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenServiceTest {

    private TokenService newService() {
        AppProperties properties = new AppProperties();
        properties.getSecurity().setTokenSecret("unit-test-secret-value");
        properties.getSecurity().setTokenTtlHours(12);
        return new TokenService(properties, new ObjectMapper());
    }

    @Test
    void issuesAndVerifiesTokenClaims() {
        TokenService service = newService();
        TokenService.IssuedToken issued = service.issue(7L, "user1", 3);

        TokenService.Claims claims = service.parse(issued.token());
        assertEquals(7L, claims.userId());
        assertEquals("user1", claims.username());
        assertEquals(3, claims.tokenVersion());
        assertEquals(issued.sessionId(), claims.sessionId());
        assertTrue(claims.expiresAt() > claims.issuedAt());
        assertNotNull(issued.token());
        assertTrue(issued.token().split("\\.").length == 3);
        assertTrue(!issued.token().contains("password"));
    }

    @Test
    void rejectsTamperedOrMalformedToken() {
        TokenService service = newService();
        TokenService.IssuedToken issued = service.issue(1L, "Step_miao", 0);
        String tampered = issued.token().substring(0, issued.token().length() - 2) + "xx";
        assertThrows(TokenService.InvalidTokenException.class, () -> service.parse(tampered));
        assertThrows(TokenService.InvalidTokenException.class, () -> service.parse("not-a-token"));
        assertThrows(TokenService.InvalidTokenException.class, () -> service.parse(null));
    }
}
