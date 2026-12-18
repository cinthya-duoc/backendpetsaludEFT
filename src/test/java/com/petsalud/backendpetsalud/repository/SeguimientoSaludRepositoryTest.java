package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Pruebas de persistencia y consultas mediante H2. Cada prueba se revierte automáticamente al
 * finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class SeguimientoSaludRepositoryTest {

    @Autowired private SeguimientoSaludRepository repositorio;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private Usuario veterinario;
    private Mascota luna;
    private ExpedienteMedico expedienteLuna;
    private ExpedienteMedico otroExpedienteLuna;
    private ExpedienteMedico expedienteToby;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.seguimientos@ejemplo.cl", Rol.CLIENTE);
        veterinario = guardarUsuario("veterinario.seguimientos@ejemplo.cl", Rol.VETERINARIO);

        luna = guardarMascota("Luna");
        Mascota toby = guardarMascota("Toby");

        expedienteLuna = guardarExpediente(luna);
        otroExpedienteLuna = guardarExpediente(luna);
        expedienteToby = guardarExpediente(toby);
    }

    @Test
    void guardaYRecuperaElSeguimientoConSusRelaciones() {
        SeguimientoSalud guardado =
                guardarSeguimiento(
                        expedienteLuna,
                        TipoSeguimientoSalud.DESPARASITACION,
                        LocalDate.of(2027, 1, 10));

        Long seguimientoId = guardado.getId();
        Long expedienteId = expedienteLuna.getId();
        Long mascotaId = luna.getId();

        limpiarCache();

        SeguimientoSalud recuperado = repositorio.findById(seguimientoId).orElseThrow();

        assertAll(
                () -> assertEquals(expedienteId, recuperado.getExpediente().getId()),
                () -> assertEquals(mascotaId, recuperado.getExpediente().getMascota().getId()),
                () -> assertEquals(TipoSeguimientoSalud.DESPARASITACION, recuperado.getTipo()),
                () -> assertEquals(LocalDate.of(2027, 1, 10), recuperado.getFechaProgramada()),
                () -> assertEquals("Seguimiento preventivo", recuperado.getMotivo()),
                () -> assertNotNull(recuperado.getFechaCreacion()));
    }

    @Test
    void consultaSoloElExpedienteSolicitadoEnOrdenAscendente() {
        SeguimientoSalud posterior =
                guardarSeguimiento(
                        expedienteLuna,
                        TipoSeguimientoSalud.CONTROL_MEDICO,
                        LocalDate.of(2027, 1, 20));

        SeguimientoSalud anterior =
                guardarSeguimiento(
                        expedienteLuna,
                        TipoSeguimientoSalud.DESPARASITACION,
                        LocalDate.of(2027, 1, 10));

        // No debe incluir otro expediente de la misma mascota.
        guardarSeguimiento(
                otroExpedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, LocalDate.of(2027, 1, 5));

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_IdOrderByFechaProgramadaAscIdAsc(
                        expedienteLuna.getId());

        assertEquals(
                List.of(anterior.getId(), posterior.getId()),
                resultado.stream().map(SeguimientoSalud::getId).toList());
    }

    @Test
    void reuneLosExpedientesDeLaMascotaSinIncluirOtra() {
        SeguimientoSalud primero =
                guardarSeguimiento(
                        expedienteLuna,
                        TipoSeguimientoSalud.CONTROL_MEDICO,
                        LocalDate.of(2027, 1, 10));

        SeguimientoSalud segundo =
                guardarSeguimiento(
                        otroExpedienteLuna,
                        TipoSeguimientoSalud.DESPARASITACION,
                        LocalDate.of(2027, 1, 20));

        guardarSeguimiento(
                expedienteToby, TipoSeguimientoSalud.CONTROL_MEDICO, LocalDate.of(2027, 1, 5));

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(luna.getId());

        assertEquals(
                List.of(primero.getId(), segundo.getId()),
                resultado.stream().map(SeguimientoSalud::getId).toList());
    }

    @Test
    void resuelveEmpatesDeFechaPorIdAscendente() {
        LocalDate fecha = LocalDate.of(2027, 1, 10);

        SeguimientoSalud primero =
                guardarSeguimiento(expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, fecha);

        SeguimientoSalud segundo =
                guardarSeguimiento(expedienteLuna, TipoSeguimientoSalud.DESPARASITACION, fecha);

        limpiarCache();

        List<Long> esperado = List.of(primero.getId(), segundo.getId());

        assertAll(
                () ->
                        assertEquals(
                                esperado,
                                repositorio
                                        .findByExpediente_IdOrderByFechaProgramadaAscIdAsc(
                                                expedienteLuna.getId())
                                        .stream()
                                        .map(SeguimientoSalud::getId)
                                        .toList()),
                () ->
                        assertEquals(
                                esperado,
                                repositorio
                                        .findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(
                                                luna.getId())
                                        .stream()
                                        .map(SeguimientoSalud::getId)
                                        .toList()),
                () ->
                        assertEquals(
                                esperado,
                                repositorio.buscarProximos(fecha, fecha).stream()
                                        .map(SeguimientoSalud::getId)
                                        .toList()));
    }

    @Test
    void proximosIncluyeAmbosLimitesYExcluyeFechasExternas() {
        LocalDate desde = LocalDate.of(2027, 1, 10);
        LocalDate hasta = LocalDate.of(2027, 1, 20);

        guardarSeguimiento(expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, desde.minusDays(1));

        SeguimientoSalud inicio =
                guardarSeguimiento(expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, desde);

        SeguimientoSalud fin =
                guardarSeguimiento(expedienteToby, TipoSeguimientoSalud.DESPARASITACION, hasta);

        guardarSeguimiento(expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, hasta.plusDays(1));

        limpiarCache();

        var resultado = repositorio.buscarProximos(desde, hasta);

        assertEquals(
                List.of(inicio.getId(), fin.getId()),
                resultado.stream().map(SeguimientoSalud::getId).toList());
    }

    @Test
    void conservaYConsultaSeguimientosVencidos() {
        LocalDate fechaPasada = LocalDate.now().minusDays(10);

        SeguimientoSalud guardado =
                guardarSeguimiento(
                        expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, fechaPasada);

        Long id = guardado.getId();
        limpiarCache();

        /*
         * La fecha pasada se rechaza al registrar mediante el servicio.
         * La entidad permite conservar el historial cuando vence.
         */
        assertEquals(fechaPasada, repositorio.findById(id).orElseThrow().getFechaProgramada());
    }

    @Test
    void devuelveListaVaciaCuandoNoHaySeguimientosEnElPeriodo() {
        guardarSeguimiento(
                expedienteLuna, TipoSeguimientoSalud.CONTROL_MEDICO, LocalDate.of(2027, 2, 1));

        limpiarCache();

        assertTrue(
                repositorio
                        .buscarProximos(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31))
                        .isEmpty());
    }

    @Test
    void consultaConBloqueoRecuperaElSeguimiento() {
        SeguimientoSalud guardado =
                guardarSeguimiento(
                        expedienteLuna,
                        TipoSeguimientoSalud.CONTROL_MEDICO,
                        LocalDate.of(2027, 1, 10));

        Long id = guardado.getId();
        limpiarCache();

        /*
         * @DataJpaTest proporciona la transacción requerida.
         * Esto comprueba la consulta, no la concurrencia entre
         * varias transacciones simultáneas.
         */
        SeguimientoSalud recuperado = repositorio.buscarParaRecordatorio(id).orElseThrow();

        assertEquals(id, recuperado.getId());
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

    private Mascota guardarMascota(String nombre) {
        return entityManager.persist(
                Mascota.builder()
                        .nombre(nombre)
                        .especie("Canino")
                        .propietario(propietario)
                        .build());
    }

    private ExpedienteMedico guardarExpediente(Mascota mascota) {
        return entityManager.persist(
                ExpedienteMedico.builder()
                        .mascota(mascota)
                        .veterinario(veterinario)
                        .fecha(LocalDateTime.of(2020, 1, 1, 10, 0))
                        .descripcion("Control general")
                        .diagnostico("Paciente estable")
                        .tratamiento("Mantener controles")
                        .build());
    }

    private SeguimientoSalud guardarSeguimiento(
            ExpedienteMedico expediente, TipoSeguimientoSalud tipo, LocalDate fecha) {
        return repositorio.saveAndFlush(
                SeguimientoSalud.builder()
                        .expediente(expediente)
                        .tipo(tipo)
                        .fechaProgramada(fecha)
                        .motivo("Seguimiento preventivo")
                        .fechaCreacion(LocalDateTime.of(2020, 1, 1, 10, 0))
                        .build());
    }

    private void limpiarCache() {
        // Fuerza escrituras y evita depender de objetos en memoria.
        entityManager.flush();
        entityManager.clear();
    }
}
