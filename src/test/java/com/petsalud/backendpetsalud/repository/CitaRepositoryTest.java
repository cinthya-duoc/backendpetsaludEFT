package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Comprueba las consultas reales del repositorio utilizando H2. @DataJpaTest inicia una transacción
 * para cada prueba y revierte sus cambios al terminar.
 *
 * <p>Estas pruebas verifican persistencia y filtrado. La exclusión entre solicitudes simultáneas se
 * comprobará posteriormente con MySQL.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class CitaRepositoryTest {

    @Autowired private CitaRepository citaRepository;

    @Autowired private UsuarioRepository usuarioRepository;

    @Autowired private TestEntityManager entityManager;

    private Usuario veterinario;
    private Usuario otroVeterinario;
    private Mascota mascota;
    private LocalDateTime fecha;

    @BeforeEach
    void prepararDatos() {
        // Cada prueba comienza con sus propias entidades relacionadas.
        Usuario propietario = guardarUsuario("cliente.citas@example.test", Rol.CLIENTE);

        veterinario = guardarUsuario("veterinario.citas@example.test", Rol.VETERINARIO);

        otroVeterinario = guardarUsuario("otro.veterinario@example.test", Rol.VETERINARIO);

        mascota =
                entityManager.persist(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        // La consulta compara fechas, sin exigir que sean futuras.
        fecha = LocalDateTime.of(2030, 6, 15, 10, 0);

        entityManager.flush();
    }

    @Test
    void guardaYRecuperaLaCitaConSusRelaciones() {
        Cita guardada = guardarCita(veterinario, fecha, "Agendada");

        Long citaId = guardada.getId();
        Long mascotaId = mascota.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        Cita recuperada = citaRepository.findById(citaId).orElseThrow();

        // Comprobamos datos recuperados desde la base, no solo en memoria.
        assertAll(
                () -> assertEquals(fecha, recuperada.getFechaHora()),
                () -> assertEquals("Agendada", recuperada.getEstado()),
                () -> assertEquals("Control general", recuperada.getMotivo()),
                () -> assertEquals(mascotaId, recuperada.getMascota().getId()),
                () -> assertEquals(veterinarioId, recuperada.getVeterinario().getId()));
    }

    @ParameterizedTest(name = "El estado {0} ocupa el horario")
    @ValueSource(strings = {"Agendada", "Completada"})
    @NullSource
    void encuentraLosEstadosQueOcupanElHorario(String estado) {
        Cita guardada = guardarCita(veterinario, fecha, estado);
        Long citaId = guardada.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        var resultado = citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, null);

        /*
         * El estado null también bloquea el horario por precaución.
         * Solo Cancelada libera expresamente una reserva.
         */
        assertEquals(List.of(citaId), resultado.stream().map(Cita::getId).toList());
    }

    @Test
    void unaCitaCanceladaNoOcupaElHorario() {
        guardarCita(veterinario, fecha, "Cancelada");
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        var resultado = citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, null);

        assertTrue(resultado.isEmpty());
    }

    @Test
    void unaCitaDeOtroHorarioNoProduceConflicto() {
        guardarCita(veterinario, fecha.plusHours(1), "Agendada");
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        assertTrue(
                citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, null).isEmpty());
    }

    @Test
    void unaCitaDeOtroVeterinarioNoProduceConflicto() {
        guardarCita(otroVeterinario, fecha, "Agendada");
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        assertTrue(
                citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, null).isEmpty());
    }

    @Test
    void devuelveListaVaciaCuandoLaAgendaNoTieneCitas() {
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        assertTrue(
                citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, null).isEmpty());
    }

    @Test
    void excluyeLaPropiaCitaAlComprobarSuHorario() {
        Cita guardada = guardarCita(veterinario, fecha, "Agendada");

        Long citaId = guardada.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        /*
         * Al actualizar una cita, su propia reserva no debe
         * interpretarse como un conflicto con otra cita.
         */
        assertTrue(
                citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, citaId).isEmpty());
    }

    @Test
    void excluirLaPropiaCitaNoOcultaOtraReservaDelMismoHorario() {
        Cita propia = guardarCita(veterinario, fecha, "Cancelada");
        Cita otra = guardarCita(veterinario, fecha, "Agendada");

        Long propiaId = propia.getId();
        Long otraId = otra.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        // Reactivar la cancelada debe detectar la nueva reserva.
        var resultado = citaRepository.buscarCitasQueOcupanHorario(veterinarioId, fecha, propiaId);

        assertEquals(List.of(otraId), resultado.stream().map(Cita::getId).toList());
    }

    @Test
    void obtieneElIdentificadorDelVeterinarioDeLaCita() {
        Cita guardada = guardarCita(veterinario, fecha, "Agendada");

        Long citaId = guardada.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        assertEquals(
                veterinarioId, citaRepository.buscarVeterinarioIdPorCitaId(citaId).orElseThrow());
    }

    @Test
    void devuelveOptionalVacioSiLaCitaNoExiste() {
        assertTrue(citaRepository.buscarVeterinarioIdPorCitaId(-1L).isEmpty());

        assertTrue(citaRepository.buscarParaRegistrarServicio(-1L).isEmpty());
    }

    @Test
    void recuperaLaCitaMedianteLaConsultaConBloqueo() {
        Cita guardada = guardarCita(veterinario, fecha, "Agendada");
        Long citaId = guardada.getId();

        limpiarCache();

        /*
         * La transacción de @DataJpaTest permite ejecutar la consulta
         * con PESSIMISTIC_WRITE. No hay una segunda transacción
         * compitiendo en esta prueba.
         */
        Cita recuperada = citaRepository.buscarParaRegistrarServicio(citaId).orElseThrow();

        assertEquals(citaId, recuperada.getId());
        assertEquals("Agendada", recuperada.getEstado());
    }

    @Test
    void puedeBloquearAlVeterinarioAunqueSuAgendaEsteVacia() {
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        /*
         * Esta es la razón para bloquear la fila del veterinario:
         * no necesitamos que exista previamente una cita.
         */
        Usuario recuperado =
                usuarioRepository.buscarParaBloquearAgenda(veterinarioId).orElseThrow();

        assertEquals(veterinarioId, recuperado.getId());
        assertEquals(Rol.VETERINARIO, recuperado.getRol());

        assertTrue(citaRepository.findByVeterinarioId(veterinarioId).isEmpty());
    }

    @Test
    void devuelveOptionalVacioAlBloquearUnUsuarioInexistente() {
        assertTrue(usuarioRepository.buscarParaBloquearAgenda(-1L).isEmpty());
    }

    // Datos válidos para que las validaciones JPA no oculten
    // el comportamiento de las consultas que queremos comprobar.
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

    private Cita guardarCita(Usuario profesional, LocalDateTime fechaHora, String estado) {
        return entityManager.persist(
                Cita.builder()
                        .mascota(mascota)
                        .veterinario(profesional)
                        .fechaHora(fechaHora)
                        .estado(estado)
                        .motivo("Control general")
                        .build());
    }

    private void limpiarCache() {
        // Fuerza el SQL y elimina las entidades de la caché de JPA.
        entityManager.flush();
        entityManager.clear();
    }
}
