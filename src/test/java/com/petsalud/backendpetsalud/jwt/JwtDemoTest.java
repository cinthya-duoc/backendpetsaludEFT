package com.petsalud.backendpetsalud.jwt;

import static org.junit.jupiter.api.Assertions.*;

import io.jsonwebtoken.JwtException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.userdetails.User;

import java.util.Arrays;
import java.util.Base64;

/** Comprueba la duracion demo y la conservacion del limite habitual. */
class JwtDemoTest {
    private String clave() {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, (byte) 7);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @ParameterizedTest(name = "JWT de una hora para {0}")
    @ValueSource(strings = {"ADMIN", "VETERINARIO", "CLIENTE"})
    void emiteYValidaUnaHoraParaLosTresRoles(String rol) {
        JwtUtil demo =
                new JwtUtil(clave(), "petsalud-api", "petsalud-clientes", 3_600_000, 3_600_000);
        var usuario =
                User.withUsername("demo@example.test")
                        .password("hash-de-prueba")
                        .authorities(rol)
                        .build();
        var claims = demo.validate(demo.getToken(usuario));
        assertEquals(rol, claims.get("rol", String.class));
        assertEquals(3_600_000L, claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
        assertTrue(demo.matchesCurrentCredentials(claims, usuario));
    }

    @Test
    void elModoHabitualNoPermiteEmitirUnaHora() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtUtil(clave(), "petsalud-api", "petsalud-clientes", 3_600_000));
    }

    @Test
    void elModoHabitualRechazaUnTokenDemoDeUnaHora() {
        JwtUtil demo =
                new JwtUtil(clave(), "petsalud-api", "petsalud-clientes", 3_600_000, 3_600_000);
        JwtUtil habitual = new JwtUtil(clave(), "petsalud-api", "petsalud-clientes", 900_000);
        var usuario =
                User.withUsername("demo@example.test")
                        .password("hash-de-prueba")
                        .authorities("ADMIN")
                        .build();
        assertThrows(JwtException.class, () -> habitual.validate(demo.getToken(usuario)));
    }

    @Test
    void inclusoElModoDemoRechazaMasDeUnaHora() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new JwtUtil(
                                clave(),
                                "petsalud-api",
                                "petsalud-clientes",
                                3_601_000,
                                3_600_000));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new JwtUtil(
                                clave(),
                                "petsalud-api",
                                "petsalud-clientes",
                                3_601_000,
                                3_601_000));
    }
}
