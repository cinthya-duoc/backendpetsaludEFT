package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Comprueba la relación entre notificación y vacunación en H2. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class NotificacionVacunacionRepositoryTest {

    @Autowired private NotificacionRepository notificaciones;

    @Autowired private RegistroVacunacionRepository vacunaciones;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private RegistroVacunacion vacunacion;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.avisos@ejemplo.cl", Rol.CLIENTE);

        Usuario veterinario = guardarUsuario("veterinario.avisos@ejemplo.cl", Rol.VETERINARIO);

        Mascota mascota =
                entityManager.persist(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        ExpedienteMedico expediente =
                entityManager.persist(
                        ExpedienteMedico.builder()
                                .mascota(mascota)
                                .veterinario(veterinario)
                                .fecha(LocalDateTime.of(2020, 1, 1, 10, 0))
                                .descripcion("Control general")
                                .diagnostico("Paciente estable")
                                .tratamiento("Mantener controles")
                                .build());

        vacunacion =
                vacunaciones.saveAndFlush(
                        RegistroVacunacion.builder()
                                .expediente(expediente)
                                .vacuna("Antirrabica")
                                .fechaAplicacion(LocalDate.of(2020, 1, 1))
                                .proximaDosis(LocalDate.of(2021, 1, 1))
                                .build());
    }

    @Test
    void guardaElAvisoConSuVacunacionYDestinatario() {
        Notificacion guardada = notificaciones.saveAndFlush(nuevoAviso(vacunacion));

        Long avisoId = guardada.getId();
        Long vacunacionId = vacunacion.getId();
        Long propietarioId = propietario.getId();

        entityManager.clear();

        Notificacion recuperada = notificaciones.findById(avisoId).orElseThrow();

        assertAll(
                () -> assertEquals(vacunacionId, recuperada.getVacunacion().getId()),
                () -> assertEquals(propietarioId, recuperada.getUsuario().getId()),
                () -> assertEquals("Recordatorio", recuperada.getTipo()),
                () -> assertEquals(Boolean.FALSE, recuperada.getLeida()),
                () -> assertTrue(notificaciones.existsByVacunacion_Id(vacunacionId)));
    }

    @Test
    void vacunacionSinAvisoNoApareceComoNotificada() {
        Long vacunacionId = vacunacion.getId();
        entityManager.clear();

        assertFalse(notificaciones.existsByVacunacion_Id(vacunacionId));
    }

    @Test
    void laBaseRechazaDosAvisosParaLaMismaVacunacion() {
        notificaciones.saveAndFlush(nuevoAviso(vacunacion));

        Notificacion duplicada = nuevoAviso(vacunacion);

        /*
         * Se guarda directamente por repositorio.
         * La restricción única debe actuar aunque no se consulte
         * previamente si existe un recordatorio.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> notificaciones.saveAndFlush(duplicada));
    }

    @Test
    void permiteVariosAvisosManualesSinVacunacion() {
        Notificacion primera = notificaciones.saveAndFlush(nuevoAviso(null));

        Notificacion segunda = notificaciones.saveAndFlush(nuevoAviso(null));

        Long primeraId = primera.getId();
        Long segundaId = segunda.getId();

        entityManager.clear();

        assertNotEquals(primeraId, segundaId);

        assertNull(notificaciones.findById(primeraId).orElseThrow().getVacunacion());

        assertNull(notificaciones.findById(segundaId).orElseThrow().getVacunacion());
    }

    @Test
    void eliminarAvisoNoEliminaLaVacunacion() {
        Notificacion aviso = notificaciones.saveAndFlush(nuevoAviso(vacunacion));

        Long vacunacionId = vacunacion.getId();

        notificaciones.delete(aviso);
        notificaciones.flush();
        entityManager.clear();

        // No existe cascada de eliminación hacia el registro clínico.
        assertTrue(vacunaciones.existsById(vacunacionId));
        assertFalse(notificaciones.existsByVacunacion_Id(vacunacionId));
    }

    @Test
    void consultaConBloqueoRecuperaLaVacunacion() {
        Long vacunacionId = vacunacion.getId();
        entityManager.clear();

        /*
         * @DataJpaTest mantiene una transacción activa.
         * Comprueba la ejecución de la consulta, no la concurrencia
         * entre varias transacciones simultáneas.
         */
        RegistroVacunacion recuperada =
                vacunaciones.buscarParaRecordatorio(vacunacionId).orElseThrow();

        assertEquals(vacunacionId, recuperada.getId());
        assertEquals("Antirrabica", recuperada.getVacuna());
    }

    private Usuario guardarUsuario(String email, Rol rol) {
        return entityManager.persist(
                Usuario.builder()
                        .nombre("Usuario")
                        .apellido("Prueba")
                        .email(email)
                        .password("Prueba1234")
                        .direccion("Avenida Central 123")
                        .rol(rol)
                        .build());
    }

    // Construye un aviso automático o manual según la relación recibida.
    private Notificacion nuevoAviso(RegistroVacunacion vacunacionAsociada) {
        return Notificacion.builder()
                .usuario(propietario)
                .vacunacion(vacunacionAsociada)
                .tipo("Recordatorio")
                .mensaje("Recordatorio de proxima dosis")
                .fecha(LocalDateTime.now())
                .leida(false)
                .build();
    }
}
