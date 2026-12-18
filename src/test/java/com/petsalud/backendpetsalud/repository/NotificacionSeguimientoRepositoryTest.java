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
 * Comprueba la relación entre notificación y seguimiento en H2. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class NotificacionSeguimientoRepositoryTest {

    @Autowired private NotificacionRepository notificaciones;

    @Autowired private SeguimientoSaludRepository seguimientos;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private SeguimientoSalud seguimiento;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.aviso.salud@ejemplo.cl", Rol.CLIENTE);

        Usuario veterinario = guardarUsuario("veterinario.aviso.salud@ejemplo.cl", Rol.VETERINARIO);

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

        seguimiento =
                seguimientos.saveAndFlush(
                        SeguimientoSalud.builder()
                                .expediente(expediente)
                                .tipo(TipoSeguimientoSalud.CONTROL_MEDICO)
                                .fechaProgramada(LocalDate.of(2027, 1, 10))
                                .motivo("Control preventivo")
                                .fechaCreacion(LocalDateTime.of(2020, 1, 1, 10, 0))
                                .build());
    }

    @Test
    void guardaElAvisoConSuSeguimientoYDestinatario() {
        Notificacion guardada = notificaciones.saveAndFlush(nuevoAviso(seguimiento));

        Long avisoId = guardada.getId();
        Long seguimientoId = seguimiento.getId();
        Long propietarioId = propietario.getId();

        // Comprueba una lectura real desde la base.
        entityManager.clear();

        Notificacion recuperada = notificaciones.findById(avisoId).orElseThrow();

        assertAll(
                () -> assertEquals(seguimientoId, recuperada.getSeguimiento().getId()),
                () -> assertEquals(propietarioId, recuperada.getUsuario().getId()),
                () -> assertEquals("Recordatorio", recuperada.getTipo()),
                () -> assertEquals(Boolean.FALSE, recuperada.getLeida()),
                () -> assertNull(recuperada.getVacunacion()),
                () -> assertTrue(notificaciones.existsBySeguimiento_Id(seguimientoId)));
    }

    @Test
    void seguimientoSinAvisoNoApareceComoNotificado() {
        Long seguimientoId = seguimiento.getId();
        entityManager.clear();

        assertFalse(notificaciones.existsBySeguimiento_Id(seguimientoId));
    }

    @Test
    void laBaseRechazaDosAvisosParaElMismoSeguimiento() {
        notificaciones.saveAndFlush(nuevoAviso(seguimiento));

        Notificacion duplicada = nuevoAviso(seguimiento);

        /*
         * Guardamos directamente por repositorio.
         * La restricción única debe actuar sin depender
         * de la comprobación previa del servicio.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> notificaciones.saveAndFlush(duplicada));
    }

    @Test
    void permiteVariosAvisosManualesSinSeguimiento() {
        Notificacion primera = notificaciones.saveAndFlush(nuevoAviso(null));

        Notificacion segunda = notificaciones.saveAndFlush(nuevoAviso(null));

        Long primeraId = primera.getId();
        Long segundaId = segunda.getId();

        entityManager.clear();

        assertNotEquals(primeraId, segundaId);

        assertAll(
                () -> assertNull(notificaciones.findById(primeraId).orElseThrow().getSeguimiento()),
                () ->
                        assertNull(
                                notificaciones.findById(segundaId).orElseThrow().getSeguimiento()));
    }

    @Test
    void eliminarAvisoNoEliminaElSeguimiento() {
        Notificacion aviso = notificaciones.saveAndFlush(nuevoAviso(seguimiento));

        Long avisoId = aviso.getId();
        Long seguimientoId = seguimiento.getId();

        notificaciones.delete(aviso);
        notificaciones.flush();
        entityManager.clear();

        // La relación no tiene cascada de eliminación hacia el seguimiento.
        assertAll(
                () -> assertFalse(notificaciones.existsById(avisoId)),
                () -> assertTrue(seguimientos.existsById(seguimientoId)),
                () -> assertFalse(notificaciones.existsBySeguimiento_Id(seguimientoId)));
    }

    @Test
    void consultaConBloqueoRecuperaElSeguimiento() {
        Long seguimientoId = seguimiento.getId();
        entityManager.clear();

        /*
         * @DataJpaTest proporciona una transacción activa.
         * Verifica la consulta, no la concurrencia entre
         * varias transacciones simultáneas.
         */
        SeguimientoSalud recuperado =
                seguimientos.buscarParaRecordatorio(seguimientoId).orElseThrow();

        assertEquals(seguimientoId, recuperado.getId());
        assertEquals(TipoSeguimientoSalud.CONTROL_MEDICO, recuperado.getTipo());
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
    private Notificacion nuevoAviso(SeguimientoSalud seguimientoAsociado) {
        return Notificacion.builder()
                .usuario(propietario)
                .seguimiento(seguimientoAsociado)
                .tipo("Recordatorio")
                .mensaje("Recordatorio de seguimiento de salud")
                .fecha(LocalDateTime.now())
                .leida(false)
                .build();
    }
}
