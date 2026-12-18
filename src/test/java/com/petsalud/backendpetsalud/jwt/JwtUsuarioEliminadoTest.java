package com.petsalud.backendpetsalud.jwt;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;
import com.petsalud.backendpetsalud.security.UsuarioDetailsService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Regresión del feedback de Semana 2: una cuenta eliminada pierde acceso aunque su JWT siga
 * correctamente firmado y no haya vencido. Usa persistencia H2, filtro JWT y seguridad reales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JwtUsuarioEliminadoTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private UsuarioDetailsService cuentas;
    @Autowired private JwtUtil jwt;
    @Autowired private PasswordEncoder encoder;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void prepararRevocaciones() {
        // Esta tabla JDBC no es una entidad JPA: se prepara solo en la base H2 del perfil test.
        jdbc.execute(
                """
                CREATE TABLE IF NOT EXISTS jwt_revocations (
                    jti VARCHAR(36) PRIMARY KEY,
                    expires_at BIGINT NOT NULL
                )
                """);
    }

    @ParameterizedTest(name = "JWT de {0}: acceso antes de eliminar y 401 después")
    @EnumSource(Rol.class)
    void rechazaElMismoTokenDespuesDeEliminarLaCuenta(Rol rol) throws Exception {
        Usuario cuenta =
                usuarios.saveAndFlush(
                        Usuario.builder()
                                .email("eliminado-" + UUID.randomUUID() + "@example.test")
                                .password(encoder.encode("ClaveArtificial123"))
                                .nombre("Usuario")
                                .apellido("Prueba")
                                .direccion("Direccion de prueba")
                                .rol(rol)
                                .build());
        String token = jwt.getToken(cuentas.loadUserByUsername(cuenta.getEmail()));
        String ruta = "/api/usuarios/" + cuenta.getId();

        // Primero demuestra que el token pertenece a una cuenta existente y permite el acceso.
        mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(cuenta.getId()))
                .andExpect(jsonPath("$.password").doesNotExist());

        // Elimina realmente la cuenta y evita que la caché JPA oculte la consulta posterior.
        usuarios.delete(cuenta);
        usuarios.flush();
        entityManager.clear();
        assertTrue(usuarios.findByEmail(cuenta.getEmail()).isEmpty());

        // La firma y la expiración siguen siendo válidas; el rechazo se debe a la cuenta ausente.
        var claims = jwt.validate(token);
        assertEquals(cuenta.getEmail(), claims.getSubject());
        assertTrue(claims.getExpiration().toInstant().isAfter(Instant.now()));
        assertFalse(
                jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM jwt_revocations WHERE jti = ?)",
                        Boolean.class,
                        claims.getId()));

        mockMvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("El usuario del token ya no existe"))
                .andExpect(jsonPath("$.path").value(ruta))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        // Cada caso se revierte al terminar: no modifica MySQL ni deja cuentas de prueba.
    }
}
