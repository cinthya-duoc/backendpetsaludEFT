package com.petsalud.backendpetsalud.jwt;

import static org.junit.jupiter.api.Assertions.*;

import io.jsonwebtoken.JwtException;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Base64;

class JwtUtilTest {

    // Claves artificiales de 256 bits, destinadas únicamente a estas pruebas.
    private String claveDePrueba(int valor) {
        byte[] bytes = new byte[32];
        java.util.Arrays.fill(bytes, (byte) valor);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private JwtUtil validadorConClave(int valor) {
        return new JwtUtil(claveDePrueba(valor), "petsalud-api", "petsalud-clientes", 900_000);
    }

    private UserDetails usuarioConPassword(String password) {
        return User.withUsername("empleado@example.test")
                .password(password)
                .authorities("VETERINARIO")
                .build();
    }

    @Test
    void aceptaUnTokenFirmadoConLaClaveCorrecta() {
        JwtUtil jwtUtil = validadorConClave(1);
        UserDetails usuario = usuarioConPassword("hash-de-prueba");

        String token = jwtUtil.getToken(usuario);
        var claims = jwtUtil.validate(token);

        assertAll(
                () -> assertEquals(usuario.getUsername(), claims.getSubject()),
                () -> assertEquals("petsalud-api", claims.getIssuer()),
                () -> assertTrue(claims.getAudience().contains("petsalud-clientes")),
                () -> assertNotNull(claims.getId()),
                () -> assertEquals(36, claims.getId().length()),
                () -> assertTrue(jwtUtil.matchesCurrentCredentials(claims, usuario)));
    }

    @Test
    void rechazaUnTokenFirmadoConOtraClave() {
        JwtUtil emisor = validadorConClave(1);
        JwtUtil receptor = validadorConClave(2);

        String token = emisor.getToken(usuarioConPassword("hash-de-prueba"));

        // La firma debe rechazarse aunque el token tenga estructura válida.
        assertThrows(JwtException.class, () -> receptor.validate(token));
    }

    @Test
    void detectaUnCambioDePasswordEnLaCuenta() {
        JwtUtil jwtUtil = validadorConClave(1);
        UserDetails original = usuarioConPassword("hash-anterior");

        String token = jwtUtil.getToken(original);
        var claims = jwtUtil.validate(token);

        UserDetails actualizado = usuarioConPassword("hash-nuevo");

        // La firma sigue siendo válida, pero las credenciales ya no coinciden.
        assertFalse(jwtUtil.matchesCurrentCredentials(claims, actualizado));
    }

    @Test
    void rechazaUnTokenVencido() {
        JwtUtil jwtUtil = validadorConClave(1);
        java.time.Instant ahora = java.time.Instant.now();

        // Venció hace un minuto: no necesitamos esperar ni usar pausas.
        String token =
                crearToken(
                        "petsalud-api",
                        "petsalud-clientes",
                        ahora.minusSeconds(120),
                        ahora.minusSeconds(60));

        assertThrows(io.jsonwebtoken.ExpiredJwtException.class, () -> jwtUtil.validate(token));
    }

    @Test
    void rechazaUnTokenConOtroEmisor() {
        JwtUtil jwtUtil = validadorConClave(1);
        java.time.Instant ahora = java.time.Instant.now();

        String token =
                crearToken(
                        "otro-emisor",
                        "petsalud-clientes",
                        ahora.minusSeconds(1),
                        ahora.plusSeconds(300));

        assertThrows(io.jsonwebtoken.IncorrectClaimException.class, () -> jwtUtil.validate(token));
    }

    @Test
    void rechazaUnTokenConOtraAudiencia() {
        JwtUtil jwtUtil = validadorConClave(1);
        java.time.Instant ahora = java.time.Instant.now();

        String token =
                crearToken(
                        "petsalud-api",
                        "otra-audiencia",
                        ahora.minusSeconds(1),
                        ahora.plusSeconds(300));

        assertThrows(io.jsonwebtoken.IncorrectClaimException.class, () -> jwtUtil.validate(token));
    }

    // Construye tokens firmados para variar las condiciones de cada escenario.
    private String crearToken(
            String emisor,
            String audiencia,
            java.time.Instant emision,
            java.time.Instant vencimiento) {

        var clave =
                io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                        Base64.getDecoder().decode(claveDePrueba(1)));

        return io.jsonwebtoken.Jwts.builder()
                .id(java.util.UUID.randomUUID().toString())
                .subject("empleado@example.test")
                .issuer(emisor)
                .audience()
                .add(audiencia)
                .and()
                .issuedAt(java.util.Date.from(emision))
                .expiration(java.util.Date.from(vencimiento))
                .claim("credential_version", "version-de-prueba")
                .signWith(clave, io.jsonwebtoken.Jwts.SIG.HS256)
                .compact();
    }
}
