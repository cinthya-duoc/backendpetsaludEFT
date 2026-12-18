package com.petsalud.backendpetsalud.security.monitor;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

/**
 * Login HTTP, BCrypt, contador JDBC y transacciones reales sobre MySQL aislado. Sin transacción
 * exterior: comprueba que cada fallo persiste aun cuando el login lanza una excepción. Nunca admite
 * letrasypapeles_db. Ejecutar explícitamente como las demás clases terminadas en IT.
 */
@SpringBootTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
            "spring.sql.init.mode=never"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class LoginIntentosMysqlIT {
    private static final String EMAIL = "bloqueo@example.test";
    private static final String CORRECTA = "ClaveArtificialCorrecta123";
    private static final String ERRONEA = "ClaveArtificialErronea123";
    private static final String IP = "127.0.0.1";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JwtUtil jwt;

    @DynamicPropertySource
    static void configurarMysql(DynamicPropertyRegistry registry) {
        String url = System.getenv("MYSQL_IT_URL");
        String usuario = System.getenv("MYSQL_IT_USER");
        String password = System.getenv("MYSQL_IT_PASSWORD");
        if (url == null
                || !url.matches("jdbc:mysql://localhost:3306/petsalud_it_feedback_s6(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "MYSQL_IT_URL debe apuntar a petsalud_it_feedback_s6 en localhost");
        }
        if (usuario == null || usuario.isBlank() || password == null) {
            throw new IllegalStateException("Configura MYSQL_IT_USER y MYSQL_IT_PASSWORD");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> usuario);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @BeforeEach
    void prepararCuentaAislada() {
        // Reutiliza el script de la aplicación para verificar su tabla real, no una imitación H2.
        new ResourceDatabasePopulator(new ClassPathResource("db/login-attempts.sql"))
                .execute(jdbc.getDataSource());
        jdbc.update("DELETE FROM auth_login_attempts");
        usuarios.saveAndFlush(
                Usuario.builder()
                        .email(EMAIL)
                        .password(encoder.encode(CORRECTA))
                        .nombre("Usuario")
                        .apellido("Prueba")
                        .direccion("Direccion de prueba")
                        .rol(Rol.CLIENTE)
                        .build());
    }

    @AfterEach
    void limpiarDatosDeLaBaseAislada() {
        jdbc.update("DELETE FROM auth_login_attempts");
        usuarios.findByEmail(EMAIL).ifPresent(usuarios::delete);
    }

    @Test
    void quintoFalloPersisteElBloqueoYSiguienteLoginCorrectoRecibe429(CapturedOutput salida)
            throws Exception {
        fallarCincoVeces();
        assertTrue(
                jdbc.queryForObject(
                        """
SELECT expires_at_ms > CAST(UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000 AS UNSIGNED)
FROM auth_login_attempts
""",
                        Boolean.class));

        login(CORRECTA, IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Demasiados intentos fallidos. Intente nuevamente en 15"
                                                + " minutos."))
                .andExpect(jsonPath("$.token").doesNotExist());
        assertEquals(5, numeroFallos());
        for (int intento = 1; intento <= 5; intento++) {
            assertTrue(salida.getOut().contains("intentos=" + intento + "/5"));
        }
        assertTrue(salida.getOut().contains("CUENTA_BLOQUEADA"));
        assertTrue(salida.getOut().contains("minutos=15"));
        assertTrue(salida.getOut().contains("LOGIN_RECHAZADO_POR_BLOQUEO"));
        assertTrue(salida.getOut().contains("bl***@example.test"));
        assertFalse(salida.getOut().contains(CORRECTA));
        assertFalse(salida.getOut().contains(ERRONEA));
        assertFalse(salida.getOut().contains(EMAIL));
    }

    @Test
    void loginCorrectoTrasCuatroFallosBorraElContador() throws Exception {
        for (int i = 1; i <= 4; i++) fallo(i);
        comprobarLoginCorrecto(IP);
        assertEquals(0, numeroContadores());
        // Un fallo posterior inicia una secuencia nueva.
        fallo(1);
    }

    @Test
    void permiteLoginCuandoElBloqueoYaVencio() throws Exception {
        fallarCincoVeces();
        // Adelanta el escenario en la base de pruebas; no espera quince minutos reales.
        jdbc.update(
                """
UPDATE auth_login_attempts
SET expires_at_ms = CAST(UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000 AS UNSIGNED) - 1
""");
        comprobarLoginCorrecto(IP);
        assertEquals(0, numeroContadores());
    }

    @Test
    void unFalloTrasUnaVentanaVencidaReiniciaElConteo() throws Exception {
        fallarCincoVeces();
        jdbc.update(
                """
                UPDATE auth_login_attempts
                SET failures = JSON_ARRAY(1, 2, 3, 4, 5), expires_at_ms = 1
                """);
        fallo(1);
    }

    @Test
    void elBloqueoSeAplicaALaCombinacionDeCuentaEIp() throws Exception {
        fallarCincoVeces();
        comprobarLoginCorrecto("127.0.0.2");
        // El éxito desde otra IP no elimina ni evita el bloqueo de la combinación original.
        assertEquals(1, numeroContadores());
        assertEquals(5, numeroFallos());
        login(CORRECTA, IP).andExpect(status().isTooManyRequests());
    }

    private void fallarCincoVeces() throws Exception {
        for (int i = 1; i <= 5; i++) fallo(i);
    }

    private void fallo(int esperados) throws Exception {
        login(ERRONEA, IP)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Email o contraseña incorrectos"))
                .andExpect(jsonPath("$.token").doesNotExist());
        // Lee la escritura confirmada después de completar la solicitud HTTP fallida.
        assertEquals(esperados, numeroFallos());
    }

    private void comprobarLoginCorrecto(String ip) throws Exception {
        var respuesta =
                login(CORRECTA, ip)
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.token").isNotEmpty())
                        .andReturn();
        String token =
                json.readTree(respuesta.getResponse().getContentAsString()).get("token").asText();
        assertEquals(EMAIL, jwt.validate(token).getSubject());
    }

    private ResultActions login(String password, String ip) throws Exception {
        return mvc.perform(
                post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                json.writeValueAsString(
                                        Map.of("email", EMAIL, "password", password)))
                        .with(
                                request -> {
                                    request.setRemoteAddr(ip);
                                    return request;
                                }));
    }

    private int numeroFallos() {
        return jdbc.queryForObject(
                "SELECT JSON_LENGTH(failures) FROM auth_login_attempts", Integer.class);
    }

    private int numeroContadores() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM auth_login_attempts", Integer.class);
    }
}
