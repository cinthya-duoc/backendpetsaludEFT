package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.repository.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Integración con MySQL real.
 *
 * <p>No existe una transacción exterior de prueba: el servicio debe confirmar o revertir su propia
 * operación.
 */
@DataJpaTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.sql.init.mode=never",
            "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
    ServicioRealizadoService.class,
    AsignacionPuntosServicioService.class,
    CalculadoraPuntos.class,
    ServicioRealizadoMysqlIT.Configuracion.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ServicioRealizadoMysqlIT {

    @TestConfiguration
    static class Configuracion {

        @Bean
        LocalValidatorFactoryBean validator() {
            return new LocalValidatorFactoryBean();
        }
    }

    @DynamicPropertySource
    static void configurarMysql(DynamicPropertyRegistry registry) {
        String url = System.getenv("MYSQL_IT_URL");
        String usuario = System.getenv("MYSQL_IT_USER");
        String password = System.getenv("MYSQL_IT_PASSWORD");

        // Impide recrear accidentalmente la base habitual.
        if (url == null
                || !url.matches(
                        "jdbc:mysql://localhost:3306/" + "petsalud_it_feedback_s6(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "Usa exclusivamente la base aislada " + "petsalud_it_feedback_s6 en localhost");
        }

        if (usuario == null || usuario.isBlank() || password == null) {
            throw new IllegalStateException("Configura MYSQL_IT_USER y MYSQL_IT_PASSWORD");
        }

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> usuario);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired private ServicioRealizadoService servicio;

    @Autowired private UsuarioRepository usuarios;

    @Autowired private MascotaRepository mascotas;

    @Autowired private CitaRepository citas;

    @Autowired private ServicioClinicaRepository catalogo;

    @SpyBean private RecompensaRepository recompensas;

    @Autowired private EntityManager entityManager;

    @Autowired private JdbcTemplate jdbc;

    private Usuario propietario;
    private Cita cita;
    private ServicioClinica consulta;

    @BeforeEach
    void prepararDatos() {
        /*
         * Limpieza exclusiva de esta base aislada.
         * Primero elimina los registros dependientes.
         */
        jdbc.update("DELETE FROM recompensas");
        jdbc.update("DELETE FROM servicios_realizados");
        jdbc.update("DELETE FROM citas");
        jdbc.update("DELETE FROM servicios_clinica");
        jdbc.update("DELETE FROM mascotas");
        jdbc.update("DELETE FROM usuarios");

        propietario = guardarUsuario("cliente.integracion@ejemplo.cl", Rol.CLIENTE);

        Usuario veterinario = guardarUsuario("veterinario.integracion@ejemplo.cl", Rol.VETERINARIO);

        Mascota mascota =
                mascotas.saveAndFlush(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        cita =
                citas.saveAndFlush(
                        Cita.builder()
                                .mascota(mascota)
                                .veterinario(veterinario)
                                .fechaHora(LocalDateTime.now().minusDays(1))
                                .estado("Completada")
                                .motivo("Consulta general")
                                .build());

        consulta =
                catalogo.saveAndFlush(
                        ServicioClinica.builder()
                                .nombre("Consulta general")
                                .descripcion("Servicio de integracion")
                                .precio(new BigDecimal("15000.00"))
                                .activo(true)
                                .build());
    }

    @Test
    void confirmaAtencionYPuntosDelTitular() {
        ServicioRealizado resultado = servicio.registrar(cita.getId(), consulta.getId());

        assertNotNull(resultado.getId());

        // Consultas posteriores al retorno del servicio: datos confirmados.
        assertAll(
                () -> assertEquals(1, cantidadAtenciones()),
                () -> assertEquals(1, cantidadRecompensas()),
                () ->
                        assertEquals(
                                propietario.getId(),
                                jdbc.queryForObject(
                                        "SELECT usuario_id FROM servicios_realizados "
                                                + "WHERE id = ?",
                                        Long.class,
                                        resultado.getId())),
                () ->
                        assertEquals(
                                15,
                                jdbc.queryForObject(
                                        "SELECT puntos FROM recompensas "
                                                + "WHERE servicio_realizado_id = ?",
                                        Integer.class,
                                        resultado.getId())),
                () ->
                        assertEquals(
                                propietario.getId(),
                                jdbc.queryForObject(
                                        "SELECT usuario_id FROM recompensas "
                                                + "WHERE servicio_realizado_id = ?",
                                        Long.class,
                                        resultado.getId())));

        BigDecimal importe =
                jdbc.queryForObject(
                        "SELECT importe_aplicado FROM servicios_realizados " + "WHERE id = ?",
                        BigDecimal.class,
                        resultado.getId());

        assertEquals(0, new BigDecimal("15000.00").compareTo(importe));
    }

    @Test
    void falloDePuntosRevierteLaAtencionPeroConservaLaCita() {
        /*
         * Restricción temporal que rechazará los puntos positivos.
         * Solo se aplica en la base aislada de integración.
         */
        jdbc.execute(
                """
                ALTER TABLE recompensas
                ADD CONSTRAINT rechazar_puntos_servicio_it
                CHECK (puntos < 0)
                """);

        try {
            doAnswer(
                            invocacion -> {
                                /*
                                 * Comprueba que la atención llegó a MySQL antes del fallo.
                                 * Todavía forma parte de una transacción sin confirmar.
                                 */
                                entityManager.flush();
                                assertEquals(1, cantidadAtenciones());

                                Recompensa recompensa = invocacion.getArgument(0);
                                entityManager.persist(recompensa);
                                entityManager.flush();

                                return recompensa;
                            })
                    .when(recompensas)
                    .saveAndFlush(any(Recompensa.class));

            RuntimeException error =
                    assertThrows(
                            RuntimeException.class,
                            () -> servicio.registrar(cita.getId(), consulta.getId()));

            Throwable causa = error;
            while (causa.getCause() != null) {
                causa = causa.getCause();
            }

            assertTrue(
                    String.valueOf(causa.getMessage()).contains("rechazar_puntos_servicio_it"),
                    "El fallo debe proceder de la restricción de MySQL");

            /*
             * Fuera del servicio, nuevas consultas comprueban el rollback.
             * La cita y el catálogo existían antes y deben conservarse.
             */
            assertAll(
                    () -> assertEquals(0, cantidadAtenciones()),
                    () -> assertEquals(0, cantidadRecompensas()),
                    () -> assertTrue(citas.existsById(cita.getId())),
                    () -> assertTrue(catalogo.existsById(consulta.getId())),
                    () ->
                            assertEquals(
                                    "Completada",
                                    citas.findById(cita.getId()).orElseThrow().getEstado()));
        } finally {
            jdbc.execute(
                    """
                    ALTER TABLE recompensas
                    DROP CHECK rechazar_puntos_servicio_it
                    """);
        }
    }

    private Usuario guardarUsuario(String email, Rol rol) {
        return usuarios.saveAndFlush(
                Usuario.builder()
                        .nombre("Usuario")
                        .apellido("Prueba")
                        .email(email)
                        .password("Prueba1234")
                        .direccion("Avenida Central 123")
                        .rol(rol)
                        .build());
    }

    private int cantidadAtenciones() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM servicios_realizados", Integer.class);
    }

    private int cantidadRecompensas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM recompensas", Integer.class);
    }
}
