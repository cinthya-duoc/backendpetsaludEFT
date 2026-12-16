package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.CitaRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Comprueba reservas concurrentes utilizando MySQL real.
 *
 * <p>Cada llamada al servicio se ejecuta en un hilo diferente y abre su propia transacción.
 *
 * <p>Una transacción controlada mantiene sin confirmar la primera reserva mientras otra solicitud
 * intenta ocupar el mismo horario.
 */
@DataJpaTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.sql.init.mode=never",
            "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect",
            "spring.datasource.hikari.maximum-pool-size=4"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(CitaServiceImpl.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CitaConcurrenciaMysqlIT {

    @DynamicPropertySource
    static void configurarMysql(DynamicPropertyRegistry registry) {
        String url = System.getenv("MYSQL_IT_URL");
        String usuario = System.getenv("MYSQL_IT_USER");
        String password = System.getenv("MYSQL_IT_PASSWORD");

        /*
         * Protección contra la ejecución accidental en la base principal.
         * La prueba solo acepta la base aislada acordada.
         */
        if (url == null
                || !url.matches(
                        "jdbc:mysql://localhost:3306/" + "petsalud_it_feedback_s6(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "MYSQL_IT_URL debe apuntar a " + "petsalud_it_feedback_s6 en localhost");
        }

        if (usuario == null || usuario.isBlank() || password == null) {
            throw new IllegalStateException("Configura MYSQL_IT_USER y MYSQL_IT_PASSWORD");
        }

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> usuario);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired private CitaServiceImpl servicio;

    @Autowired private CitaRepository citas;

    @Autowired private MascotaRepository mascotas;

    @Autowired private UsuarioRepository usuarios;

    @Autowired private PlatformTransactionManager transactionManager;

    @Autowired private JdbcTemplate jdbc;

    private Long mascotaId;
    private Long veterinarioId;
    private LocalDateTime fecha;

    @BeforeEach
    void prepararDatos() {
        // Limpieza exclusiva de la base aislada, respetando las relaciones.
        citas.deleteAll();
        mascotas.deleteAll();
        usuarios.deleteAll();

        Usuario propietario =
                usuarios.saveAndFlush(
                        nuevoUsuario("cliente.concurrencia@example.test", Rol.CLIENTE));

        Usuario veterinario =
                usuarios.saveAndFlush(
                        nuevoUsuario("veterinario.concurrencia@example.test", Rol.VETERINARIO));

        Mascota mascota =
                mascotas.saveAndFlush(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        mascotaId = mascota.getId();
        veterinarioId = veterinario.getId();

        fecha =
                LocalDateTime.now()
                        .plusDays(30)
                        .withHour(10)
                        .withMinute(0)
                        .withSecond(0)
                        .withNano(0);
    }

    @Test
    void dosReservasSimultaneasSoloGuardanUnaCita() throws Exception {
        /*
         * La primera solicitud obtiene el bloqueo.
         * La segunda intenta reservar mientras ese bloqueo sigue activo.
         */
        Resultado segunda =
                ejecutarConSolapamiento(
                        () ->
                                servicio.agendarCita(
                                        mascotaId, veterinarioId, fecha, "Primera solicitud"),
                        () ->
                                servicio.agendarCita(
                                        mascotaId, veterinarioId, fecha, "Segunda solicitud"));

        assertConflictoDeHorario(segunda);

        // Consultamos MySQL después de terminar ambas transacciones.
        assertEquals(1L, contarCitas());
        assertEquals(1L, contarCitasActivas());

        assertEquals(
                "Primera solicitud",
                jdbc.queryForObject(
                        "SELECT motivo FROM citas WHERE veterinario_id = ?",
                        String.class,
                        veterinarioId));
    }

    @Test
    void unaReservaNuevaImpideReactivarLaCanceladaDelMismoHorario() throws Exception {

        Cita cancelada =
                citas.saveAndFlush(
                        Cita.builder()
                                .mascota(mascotas.findById(mascotaId).orElseThrow())
                                .veterinario(usuarios.findById(veterinarioId).orElseThrow())
                                .fechaHora(fecha)
                                .motivo("Reserva cancelada")
                                .estado("Cancelada")
                                .build());

        Long canceladaId = cancelada.getId();

        /*
         * Mientras la nueva reserva mantiene bloqueada la agenda,
         * otra solicitud intenta reactivar la cancelada.
         */
        Resultado reactivacion =
                ejecutarConSolapamiento(
                        () ->
                                servicio.agendarCita(
                                        mascotaId, veterinarioId, fecha, "Nueva reserva"),
                        () -> servicio.actualizarEstadoCita(canceladaId, "Agendada"));

        assertConflictoDeHorario(reactivacion);

        // Quedan dos registros históricos, pero solo una cita activa.
        assertEquals(2L, contarCitas());
        assertEquals(1L, contarCitasActivas());

        // El intento fallido no debe modificar la cita cancelada.
        assertEquals(
                "Cancelada",
                jdbc.queryForObject(
                        "SELECT estado FROM citas WHERE id = ?", String.class, canceladaId));
    }

    /**
     * Mantiene la primera transacción abierta y comprueba que la segunda no consiga terminar
     * mientras el bloqueo del veterinario esté activo.
     */
    private Resultado ejecutarConSolapamiento(
            Supplier<Cita> primeraAccion, Supplier<Cita> segundaAccion) throws Exception {

        CountDownLatch primeraReservaSinConfirmar = new CountDownLatch(1);
        CountDownLatch segundaSolicitudIniciada = new CountDownLatch(1);
        CountDownLatch permitirConfirmarPrimera = new CountDownLatch(1);

        ExecutorService ejecutor = Executors.newFixedThreadPool(2);

        try {
            Future<Resultado> primera =
                    ejecutor.submit(
                            () -> {
                                TransactionTemplate transaccion =
                                        new TransactionTemplate(transactionManager);
                                transaccion.setTimeout(20);

                                // El servicio participa en esta transacción real de MySQL.
                                // Conservamos su bloqueo hasta permitir el commit.
                                Long citaId =
                                        transaccion.execute(
                                                estado -> {
                                                    Cita cita = primeraAccion.get();
                                                    primeraReservaSinConfirmar.countDown();
                                                    try {
                                                        if (!permitirConfirmarPrimera.await(
                                                                10, TimeUnit.SECONDS)) {
                                                            throw new IllegalStateException(
                                                                    "No se autorizó el commit de la"
                                                                            + " primera reserva");
                                                        }
                                                    } catch (InterruptedException error) {
                                                        Thread.currentThread().interrupt();
                                                        throw new IllegalStateException(
                                                                "Primera transacción interrumpida",
                                                                error);
                                                    }
                                                    return cita.getId();
                                                });
                                return new Resultado(citaId, null);
                            });

            if (!primeraReservaSinConfirmar.await(10, TimeUnit.SECONDS)) {
                // Si falló el servicio, get muestra la causa real del error.
                // Evita ocultarla detrás de una espera agotada.
                primera.get(1, TimeUnit.SECONDS);
                fail("La primera reserva no llegó al punto de coordinación");
            }

            Future<Resultado> segunda =
                    ejecutor.submit(
                            () -> {
                                segundaSolicitudIniciada.countDown();
                                return ejecutarAccion(segundaAccion);
                            });

            assertTrue(
                    segundaSolicitudIniciada.await(10, TimeUnit.SECONDS),
                    "La segunda solicitud debe comenzar");

            try {
                // La primera transacción aún conserva el bloqueo y no hizo commit.
                assertThrows(
                        TimeoutException.class,
                        () -> segunda.get(500, TimeUnit.MILLISECONDS),
                        "La segunda solicitud debe esperar la primera transacción");
            } finally {
                permitirConfirmarPrimera.countDown();
            }

            Resultado resultadoPrimera = primera.get(15, TimeUnit.SECONDS);
            Resultado resultadoSegunda = segunda.get(15, TimeUnit.SECONDS);

            assertNotNull(resultadoPrimera.citaId());
            assertNull(resultadoPrimera.error());
            return resultadoSegunda;

        } finally {
            permitirConfirmarPrimera.countDown();
            ejecutor.shutdownNow();
            assertTrue(
                    ejecutor.awaitTermination(10, TimeUnit.SECONDS),
                    "Los hilos de prueba deben finalizar");
        }
    }

    private Resultado ejecutarAccion(Supplier<Cita> accion) {
        try {
            /*
             * Al retornar el servicio, su transacción ya ha terminado.
             * Conservamos solo el ID para no acceder a relaciones lazy.
             */
            Cita cita = accion.get();
            return new Resultado(cita.getId(), null);
        } catch (RuntimeException error) {
            return new Resultado(null, error);
        }
    }

    private void assertConflictoDeHorario(Resultado resultado) {
        assertNull(resultado.citaId());

        /*
         * No aceptamos como éxito del test cualquier error de MySQL.
         * Debe rechazarse por la regla de disponibilidad del servicio.
         */
        IllegalArgumentException error =
                assertInstanceOf(IllegalArgumentException.class, resultado.error());

        assertEquals("El veterinario ya tiene una cita en ese horario", error.getMessage());
    }

    // Cada caso usa un veterinario propio y solo crea citas para el mismo horario.
    // Contamos todas sus citas para evitar diferencias de conversión horaria JDBC/JPA.
    private long contarCitas() {
        return jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM citas
                WHERE veterinario_id = ?
                """,
                Long.class,
                veterinarioId);
    }

    private long contarCitasActivas() {
        return jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM citas
                WHERE veterinario_id = ?
                  AND (estado IS NULL OR estado <> 'Cancelada')
                """,
                Long.class,
                veterinarioId);
    }

    private Usuario nuevoUsuario(String email, Rol rol) {
        return Usuario.builder()
                .nombre("Usuario")
                .apellido("Prueba")
                .email(email)
                .password("Prueba1234")
                .direccion("Avenida Central 123")
                .rol(rol)
                .build();
    }

    private record Resultado(Long citaId, RuntimeException error) {}
}
