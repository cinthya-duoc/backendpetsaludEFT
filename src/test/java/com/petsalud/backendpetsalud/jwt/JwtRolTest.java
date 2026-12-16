package com.petsalud.backendpetsalud.jwt;

import static org.junit.jupiter.api.Assertions.*;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.userdetails.User;

import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

/** Verifica el claim rol y su correspondencia con la cuenta del servidor. */
class JwtRolTest {
    private String clave() {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, (byte) 9);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private JwtUtil jwt() {
        return new JwtUtil(clave(), "petsalud-api", "petsalud-clientes", 900_000);
    }

    @ParameterizedTest(name = "Emite claim rol={0}")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO", "ADMIN"})
    void obtieneElRolDeLaCuentaAutenticada(String rol) {
        var cuenta =
                User.withUsername("usuario@example.test")
                        .password("hash-artificial")
                        .authorities(rol)
                        .build();
        var jwt = jwt();
        var claims = jwt.validate(jwt.getToken(cuenta));
        assertEquals(rol, claims.get("rol", String.class));
        assertTrue(jwt.matchesCurrentCredentials(claims, cuenta));
    }

    @Test
    void unCambioDeRolInvalidaElTokenAnteriorAunqueLaClaveNoCambie() {
        var antes =
                User.withUsername("usuario@example.test")
                        .password("mismo-hash")
                        .authorities("ADMIN")
                        .build();
        var ahora =
                User.withUsername("usuario@example.test")
                        .password("mismo-hash")
                        .authorities("CLIENTE")
                        .build();
        var jwt = jwt();
        var claims = jwt.validate(jwt.getToken(antes));
        assertFalse(jwt.matchesCurrentCredentials(claims, ahora));
    }

    @ParameterizedTest(name = "Rechaza rol ausente o desconocido: {0}")
    @NullAndEmptySource
    @ValueSource(strings = {"GERENTE", "EMPLEADO", "OTRO"})
    void rechazaUnClaimRolAusenteODesconocido(String rol) {
        var creador =
                Jwts.builder()
                        .id(UUID.randomUUID().toString())
                        .subject("usuario@example.test")
                        .issuer("petsalud-api")
                        .audience()
                        .add("petsalud-clientes")
                        .and()
                        .issuedAt(new Date(System.currentTimeMillis() - 1000))
                        .expiration(new Date(System.currentTimeMillis() + 60000))
                        .claim("credential_version", "version-artificial");
        if (rol != null) creador.claim("rol", rol);
        String token =
                creador.signWith(
                                Keys.hmacShaKeyFor(Base64.getDecoder().decode(clave())),
                                Jwts.SIG.HS256)
                        .compact();
        assertThrows(JwtException.class, () -> jwt().validate(token));
    }
}
