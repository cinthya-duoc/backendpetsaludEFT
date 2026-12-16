package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.CitaRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Pruebas unitarias del servicio de citas.
 *
 * <p>Los repositorios están simulados: comprobamos las reglas del servicio, pero no ejecutamos
 * transacciones ni bloqueos reales de la base de datos.
 *
 * <p>La concurrencia se comprobará después mediante integración con MySQL.
 */
@ExtendWith(MockitoExtension.class)
class CitaServiceImplTest {

    @Mock private CitaRepository citaRepository;

    @Mock private MascotaRepository mascotaRepository;

    @Mock private UsuarioRepository usuarioRepository;

    @InjectMocks private CitaServiceImpl citaService;

    @Test
    void agendaCitaConEstadoInicialYRelacionesCorrectas() {
        prepararMascotaYPropietario();

        Usuario veterinario = veterinarioValido();
        LocalDateTime fecha = fechaDePrueba();

        when(usuarioRepository.buscarParaBloquearAgenda(4L)).thenReturn(Optional.of(veterinario));

        // El repositorio no encuentra citas que ocupen ese horario.
        when(citaRepository.buscarCitasQueOcupanHorario(4L, fecha, null)).thenReturn(List.of());

        simularGuardado();

        Cita resultado = citaService.agendarCita(2L, 4L, fecha, "Control general");

        // Inspeccionamos los datos de la cita enviada a guardar.
        ArgumentCaptor<Cita> captor = ArgumentCaptor.forClass(Cita.class);
        verify(citaRepository).save(captor.capture());

        Cita guardada = captor.getValue();

        assertSame(guardada, resultado);
        assertEquals("Agendada", guardada.getEstado());
        assertEquals(fecha, guardada.getFechaHora());
        assertEquals("Control general", guardada.getMotivo());
        assertEquals(2L, guardada.getMascota().getId());
        assertEquals(3L, guardada.getMascota().getPropietario().getId());
        assertSame(veterinario, guardada.getVeterinario());
        assertEquals(Rol.VETERINARIO, guardada.getVeterinario().getRol());

        // El servicio debe pedir el bloqueo antes de comprobar y guardar.
        var orden = inOrder(usuarioRepository, citaRepository);
        orden.verify(usuarioRepository).buscarParaBloquearAgenda(4L);
        orden.verify(citaRepository).buscarCitasQueOcupanHorario(4L, fecha, null);
        orden.verify(citaRepository).save(any(Cita.class));
    }

    @Test
    void rechazaCitaCuandoElHorarioEstaOcupado() {
        prepararMascotaYPropietario();

        Usuario veterinario = veterinarioValido();
        LocalDateTime fecha = fechaDePrueba();

        Cita existente = citaValida("Agendada");

        when(usuarioRepository.buscarParaBloquearAgenda(4L)).thenReturn(Optional.of(veterinario));
        when(citaRepository.buscarCitasQueOcupanHorario(4L, fecha, null))
                .thenReturn(List.of(existente));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fecha, "Control general"));

        assertEquals("El veterinario ya tiene una cita en ese horario", error.getMessage());

        // Una reserva rechazada no debe llegar al guardado.
        verify(citaRepository, never()).save(any(Cita.class));
    }

    @Test
    void agendaCuandoLaConsultaNoEncuentraConflictos() {
        prepararMascotaYPropietario();

        LocalDateTime fecha = fechaDePrueba();

        when(usuarioRepository.buscarParaBloquearAgenda(4L))
                .thenReturn(Optional.of(veterinarioValido()));

        /*
         * La consulta real excluye citas canceladas y otros horarios.
         * Aquí simulamos solamente su resultado: no hay conflictos.
         *
         * El filtrado de esa consulta necesita una prueba de repositorio;
         * no queda demostrado mediante este mock.
         */
        when(citaRepository.buscarCitasQueOcupanHorario(4L, fecha, null)).thenReturn(List.of());

        simularGuardado();

        Cita resultado = citaService.agendarCita(2L, 4L, fecha, "Control general");

        assertEquals("Agendada", resultado.getEstado());
        assertEquals(fecha, resultado.getFechaHora());
        verify(citaRepository).save(any(Cita.class));
    }

    @Test
    void rechazaCitaCuandoLaMascotaNoExiste() {
        when(mascotaRepository.findById(99L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(99L, 4L, fechaDePrueba(), "Control general"));

        assertEquals("Mascota no encontrada", error.getMessage());
        verifyNoInteractions(usuarioRepository, citaRepository);
    }

    @Test
    void rechazaCitaCuandoLaMascotaNoTienePropietario() {
        Mascota mascota = Mascota.builder().id(2L).nombre("Luna").build();

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fechaDePrueba(), "Control general"));

        assertEquals("La mascota debe tener un propietario registrado", error.getMessage());

        verifyNoInteractions(usuarioRepository, citaRepository);
    }

    @Test
    void rechazaCitaCuandoElPropietarioNoTieneIdentificador() {
        Mascota mascota = mascotaConPropietario(new Usuario());

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fechaDePrueba(), "Control general"));

        assertEquals("La mascota debe tener un propietario registrado", error.getMessage());

        verifyNoInteractions(usuarioRepository, citaRepository);
    }

    @Test
    void rechazaCitaCuandoElPropietarioNoExiste() {
        Usuario propietario = Usuario.builder().id(99L).rol(Rol.CLIENTE).build();

        when(mascotaRepository.findById(2L))
                .thenReturn(Optional.of(mascotaConPropietario(propietario)));
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fechaDePrueba(), "Control general"));

        assertEquals("Propietario no encontrado", error.getMessage());

        // La validación se detiene antes de bloquear la agenda.
        verify(usuarioRepository, never()).buscarParaBloquearAgenda(any());
        verifyNoInteractions(citaRepository);
    }

    @Test
    void rechazaCitaCuandoElVeterinarioNoExiste() {
        prepararMascotaYPropietario();

        when(usuarioRepository.buscarParaBloquearAgenda(99L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 99L, fechaDePrueba(), "Control general"));

        assertEquals("Veterinario no encontrado", error.getMessage());
        verifyNoInteractions(citaRepository);
    }

    @Test
    void rechazaCitaCuandoLaCuentaAsignadaNoEsVeterinario() {
        prepararMascotaYPropietario();

        Usuario cliente = Usuario.builder().id(4L).rol(Rol.CLIENTE).build();

        when(usuarioRepository.buscarParaBloquearAgenda(4L)).thenReturn(Optional.of(cliente));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fechaDePrueba(), "Control general"));

        assertEquals("El usuario asignado debe tener rol VETERINARIO", error.getMessage());

        verifyNoInteractions(citaRepository);
    }

    @ParameterizedTest(name = "Rechaza fecha inválida: {0}")
    @MethodSource("fechasInvalidas")
    void rechazaFechaNulaOPasadaAntesDeConsultarRepositorios(LocalDateTime fecha) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.agendarCita(2L, 4L, fecha, "Control general"));

        assertEquals(
                "La fecha de la cita es obligatoria y no puede estar en el pasado",
                error.getMessage());

        verifyNoInteractions(mascotaRepository, usuarioRepository, citaRepository);
    }

    @Test
    void rechazaUnEstadoNoPermitidoSinConsultarRepositorios() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.actualizarEstadoCita(1L, "Desconocida"));

        assertEquals("Estado de cita no permitido", error.getMessage());

        verifyNoInteractions(citaRepository, usuarioRepository, mascotaRepository);
    }

    @Test
    void rechazaElCambioCuandoLaCitaNoExiste() {
        when(citaRepository.buscarVeterinarioIdPorCitaId(99L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.actualizarEstadoCita(99L, "Completada"));

        assertEquals("Cita no encontrada", error.getMessage());
        verifyNoInteractions(usuarioRepository);
        verify(citaRepository, never()).save(any(Cita.class));
    }

    @Test
    void rechazaElCambioCuandoNoSeEncuentraAlVeterinario() {
        when(citaRepository.buscarVeterinarioIdPorCitaId(1L)).thenReturn(Optional.of(4L));
        when(usuarioRepository.buscarParaBloquearAgenda(4L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.actualizarEstadoCita(1L, "Completada"));

        assertEquals("Veterinario no encontrado", error.getMessage());
        verify(citaRepository, never()).buscarParaRegistrarServicio(any());
        verify(citaRepository, never()).save(any(Cita.class));
    }

    @Test
    void rechazaElCambioSiLaCitaDesapareceAntesDeBloquearla() {
        when(citaRepository.buscarVeterinarioIdPorCitaId(1L)).thenReturn(Optional.of(4L));
        when(usuarioRepository.buscarParaBloquearAgenda(4L))
                .thenReturn(Optional.of(veterinarioValido()));

        // Puede haberse eliminado entre la consulta inicial y el bloqueo.
        when(citaRepository.buscarParaRegistrarServicio(1L)).thenReturn(Optional.empty());

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.actualizarEstadoCita(1L, "Completada"));

        assertEquals("Cita no encontrada", error.getMessage());
        verify(citaRepository, never()).save(any(Cita.class));
    }

    @ParameterizedTest(name = "Permite actualizar al estado {0}")
    @ValueSource(strings = {"Agendada", "Cancelada", "Completada"})
    void permiteActualizarConLosEstadosDefinidos(String estado) {
        Cita existente = citaValida("Agendada");

        prepararCambioDeEstado(existente);

        // Cancelar libera el horario y no necesita buscar conflictos.
        if (!"Cancelada".equals(estado)) {
            when(citaRepository.buscarCitasQueOcupanHorario(4L, existente.getFechaHora(), 1L))
                    .thenReturn(List.of());
        }

        simularGuardado();

        Cita resultado = citaService.actualizarEstadoCita(1L, estado);

        assertSame(existente, resultado);
        assertEquals(estado, resultado.getEstado());
        verify(citaRepository).save(existente);

        if ("Cancelada".equals(estado)) {
            verify(citaRepository, never()).buscarCitasQueOcupanHorario(any(), any(), any());
        }
    }

    @ParameterizedTest(name = "Reactiva una cita cancelada como {0}")
    @ValueSource(strings = {"Agendada", "Completada"})
    void permiteReactivarUnaCitaSiElHorarioContinuaLibre(String estado) {
        Cita cancelada = citaValida("Cancelada");

        prepararCambioDeEstado(cancelada);

        // Se excluye el ID de la propia cita al comprobar el horario.
        when(citaRepository.buscarCitasQueOcupanHorario(4L, cancelada.getFechaHora(), 1L))
                .thenReturn(List.of());

        simularGuardado();

        Cita resultado = citaService.actualizarEstadoCita(1L, estado);

        assertEquals(estado, resultado.getEstado());

        // La agenda debe bloquearse antes de leer y modificar la cita.
        var orden = inOrder(usuarioRepository, citaRepository);
        orden.verify(usuarioRepository).buscarParaBloquearAgenda(4L);
        orden.verify(citaRepository).buscarParaRegistrarServicio(1L);
        orden.verify(citaRepository).buscarCitasQueOcupanHorario(4L, cancelada.getFechaHora(), 1L);
        orden.verify(citaRepository).save(cancelada);
    }

    @ParameterizedTest(name = "Rechaza reactivar como {0} si hay conflicto")
    @ValueSource(strings = {"Agendada", "Completada"})
    void rechazaReactivarSiOtraCitaOcupaElHorario(String estado) {
        Cita cancelada = citaValida("Cancelada");

        Cita otraCita =
                Cita.builder()
                        .id(2L)
                        .veterinario(veterinarioValido())
                        .fechaHora(cancelada.getFechaHora())
                        .estado("Agendada")
                        .build();

        prepararCambioDeEstado(cancelada);

        when(citaRepository.buscarCitasQueOcupanHorario(4L, cancelada.getFechaHora(), 1L))
                .thenReturn(List.of(otraCita));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> citaService.actualizarEstadoCita(1L, estado));

        assertEquals("El veterinario ya tiene una cita en ese horario", error.getMessage());

        // El rechazo conserva el estado anterior y no guarda cambios.
        assertEquals("Cancelada", cancelada.getEstado());
        verify(citaRepository, never()).save(any(Cita.class));
    }

    @Test
    void obtieneUnaCitaExistente() {
        Cita cita = citaValida("Agendada");

        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));

        assertSame(cita, citaService.obtenerCitaPorId(1L).orElseThrow());
    }

    @Test
    void devuelveOptionalVacioCuandoLaCitaNoExiste() {
        when(citaRepository.findById(99L)).thenReturn(Optional.empty());

        assertTrue(citaService.obtenerCitaPorId(99L).isEmpty());
    }

    @Test
    void consultaLasCitasDeLaMascotaSolicitada() {
        List<Cita> citas = List.of(citaValida("Agendada"));

        when(citaRepository.findByMascotaId(2L)).thenReturn(citas);

        assertSame(citas, citaService.listarCitasPorMascota(2L));
        verify(citaRepository).findByMascotaId(2L);
    }

    @Test
    void consultaLasCitasDelVeterinarioSolicitado() {
        List<Cita> citas = List.of(citaValida("Agendada"));

        when(citaRepository.findByVeterinarioId(4L)).thenReturn(citas);

        assertSame(citas, citaService.listarCitasPorVeterinario(4L));
        verify(citaRepository).findByVeterinarioId(4L);
    }

    @Test
    void consultaLasCitasDelIntervaloSolicitado() {
        LocalDateTime inicio = fechaDePrueba();
        LocalDateTime fin = inicio.plusDays(1);

        when(citaRepository.findByFechaHoraBetween(inicio, fin)).thenReturn(List.of());

        assertTrue(citaService.listarCitasEntreFechas(inicio, fin).isEmpty());
        verify(citaRepository).findByFechaHoraBetween(inicio, fin);
    }

    @Test
    void listaTodasLasCitas() {
        List<Cita> citas = List.of(citaValida("Agendada"));

        when(citaRepository.findAll()).thenReturn(citas);

        assertSame(citas, citaService.listarTodasLasCitas());
        verify(citaRepository).findAll();
    }

    @Test
    void delegaLaEliminacionDeLaCitaAlRepositorio() {
        when(citaRepository.existsById(10L)).thenReturn(true);

        citaService.cancelarCita(10L);

        // Este método elimina; el cambio a Cancelada usa actualizarEstadoCita.
        verify(citaRepository).deleteById(10L);
        verifyNoInteractions(mascotaRepository, usuarioRepository);
    }

    @Test
    void rechazaEliminarUnaCitaInexistente() {
        when(citaRepository.existsById(99L)).thenReturn(false);

        assertThrows(
                com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException.class,
                () -> citaService.cancelarCita(99L));

        verify(citaRepository, never()).deleteById(any());
    }

    // Métodos auxiliares: preparan únicamente lo que utiliza cada escenario.

    private void prepararMascotaYPropietario() {
        Usuario propietario = propietarioValido();

        when(mascotaRepository.findById(2L))
                .thenReturn(Optional.of(mascotaConPropietario(propietario)));
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(propietario));
    }

    private void prepararCambioDeEstado(Cita cita) {
        when(citaRepository.buscarVeterinarioIdPorCitaId(cita.getId())).thenReturn(Optional.of(4L));
        when(usuarioRepository.buscarParaBloquearAgenda(4L))
                .thenReturn(Optional.of(veterinarioValido()));
        when(citaRepository.buscarParaRegistrarServicio(cita.getId()))
                .thenReturn(Optional.of(cita));
    }

    private void simularGuardado() {
        // Devuelve la misma cita que el servicio envía al repositorio.
        when(citaRepository.save(any(Cita.class))).thenAnswer(llamada -> llamada.getArgument(0));
    }

    private Usuario propietarioValido() {
        return Usuario.builder()
                .id(3L)
                .nombre("Ana")
                .email("cliente@example.test")
                .rol(Rol.CLIENTE)
                .build();
    }

    private Usuario veterinarioValido() {
        return Usuario.builder()
                .id(4L)
                .nombre("Pedro")
                .email("veterinario@example.test")
                .rol(Rol.VETERINARIO)
                .build();
    }

    private Mascota mascotaConPropietario(Usuario propietario) {
        return Mascota.builder()
                .id(2L)
                .nombre("Luna")
                .especie("Perro")
                .propietario(propietario)
                .build();
    }

    private Cita citaValida(String estado) {
        return Cita.builder()
                .id(1L)
                .mascota(mascotaConPropietario(propietarioValido()))
                .veterinario(veterinarioValido())
                .fechaHora(fechaDePrueba())
                .motivo("Control general")
                .estado(estado)
                .build();
    }

    private LocalDateTime fechaDePrueba() {
        // Fecha futura relativa para que las pruebas no caduquen en enero.
        return LocalDateTime.now()
                .plusDays(30)
                .withHour(10)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);
    }

    static Stream<LocalDateTime> fechasInvalidas() {
        return Stream.of((LocalDateTime) null, LocalDateTime.now().minusDays(1));
    }
}
