package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Pruebas de negocio con repositorios simulados. El validador Jakarta es real. */
@ExtendWith(MockitoExtension.class)
class ServicioRealizadoServiceTest {

    @Mock private ServicioRealizadoRepository realizados;

    @Mock private CitaRepository citas;

    @Mock private ServicioClinicaRepository catalogo;

    private static ValidatorFactory validatorFactory;
    private ServicioRealizadoService servicio;

    @Mock private AsignacionPuntosServicioService asignacionPuntos;

    @BeforeAll
    static void prepararValidador() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrarValidador() {
        validatorFactory.close();
    }

    @BeforeEach
    void prepararServicio() {
        servicio =
                new ServicioRealizadoService(
                        realizados,
                        citas,
                        catalogo,
                        validatorFactory.getValidator(),
                        asignacionPuntos);
    }

    @Test
    void registraAtencionConPrecioTitularYFechaDeLaCita() {
        Cita cita = citaValida();
        ServicioClinica disponible = servicioValido();

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(cita));
        when(catalogo.findById(1L)).thenReturn(Optional.of(disponible));
        when(realizados.existsByCita_IdAndServicio_Id(5L, 1L)).thenReturn(false);
        when(realizados.saveAndFlush(any(ServicioRealizado.class)))
                .thenAnswer(
                        invocacion -> {
                            ServicioRealizado guardado = invocacion.getArgument(0);
                            guardado.setId(10L);
                            return guardado;
                        });

        LocalDateTime antes = LocalDateTime.now();
        ServicioRealizado resultado = servicio.registrar(5L, 1L);
        LocalDateTime despues = LocalDateTime.now();

        assertAll(
                () -> assertSame(cita, resultado.getCita()),
                () -> assertSame(disponible, resultado.getServicio()),
                () -> assertSame(cita.getMascota().getPropietario(), resultado.getUsuario()),
                () -> assertEquals(new BigDecimal("15000.00"), resultado.getImporteAplicado()),
                () -> assertEquals(cita.getFechaHora(), resultado.getFechaAtencion()),
                () -> assertFalse(resultado.getFechaRegistro().isBefore(antes)),
                () -> assertFalse(resultado.getFechaRegistro().isAfter(despues)),
                // Registrar la atención no cambia el estado de la cita.
                () -> assertEquals("Completada", cita.getEstado()));

        verify(realizados).saveAndFlush(resultado);
        verify(citas, never()).save(any(Cita.class));

        // Los puntos se asignan a la atención que acaba de guardarse.
        verify(asignacionPuntos).asignarPorServicio(10L);
    }

    @ParameterizedTest(name = "Rechaza cita en estado {0}")
    @ValueSource(strings = {"Agendada", "Cancelada"})
    void rechazaCitasNoCompletadas(String estado) {
        Cita cita = citaValida();
        cita.setEstado(estado);

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(cita));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verifyNoInteractions(catalogo, realizados);
    }

    @Test
    void rechazaCitaConFechaFuturaAunqueEsteCompletada() {
        Cita cita = citaValida();
        cita.setFechaHora(LocalDateTime.now().plusDays(1));

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(cita));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verifyNoInteractions(catalogo, realizados);
    }

    @Test
    void rechazaCitaSinFecha() {
        Cita cita = citaValida();
        cita.setFechaHora(null);

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(cita));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verifyNoInteractions(catalogo, realizados);
    }

    @Test
    void rechazaCitaInexistente() {
        when(citas.buscarParaRegistrarServicio(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.registrar(99L, 1L));

        verifyNoInteractions(catalogo, realizados);
    }

    @Test
    void rechazaCitaSinPropietarioIdentificado() {
        Cita cita = citaValida();
        cita.getMascota().setPropietario(null);

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(cita));

        assertThrows(IllegalStateException.class, () -> servicio.registrar(5L, 1L));

        verifyNoInteractions(catalogo, realizados);
    }

    @Test
    void rechazaServicioInexistente() {
        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(citaValida()));
        when(catalogo.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.registrar(5L, 99L));

        verifyNoInteractions(realizados);
    }

    @Test
    void rechazaServicioInactivo() {
        ServicioClinica registro = servicioValido();
        registro.setActivo(false);

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(citaValida()));
        when(catalogo.findById(1L)).thenReturn(Optional.of(registro));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verifyNoInteractions(realizados);
    }

    @Test
    void rechazaServicioYaRegistradoParaLaCita() {
        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(citaValida()));
        when(catalogo.findById(1L)).thenReturn(Optional.of(servicioValido()));
        when(realizados.existsByCita_IdAndServicio_Id(5L, 1L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verify(realizados, never()).saveAndFlush(any());
    }

    @Test
    void rechazaPrecioInvalidoDelCatalogo() {
        ServicioClinica registro = servicioValido();
        registro.setPrecio(new BigDecimal("-1.00"));

        when(citas.buscarParaRegistrarServicio(5L)).thenReturn(Optional.of(citaValida()));
        when(catalogo.findById(1L)).thenReturn(Optional.of(registro));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(5L, 1L));

        verify(realizados, never()).saveAndFlush(any());
    }

    @Test
    void consultaUnServicioRealizadoExistente() {
        ServicioRealizado registro = ServicioRealizado.builder().id(10L).build();

        when(realizados.findById(10L)).thenReturn(Optional.of(registro));

        assertSame(registro, servicio.obtenerPorId(10L));
    }

    @Test
    void rechazaServicioRealizadoInexistente() {
        when(realizados.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPorId(99L));
    }

    @Test
    void citaExistenteSinAtencionesDevuelveListaVacia() {
        when(citas.existsById(5L)).thenReturn(true);
        when(realizados.findByCita_IdOrderByIdAsc(5L)).thenReturn(List.of());

        assertTrue(servicio.listarPorCita(5L).isEmpty());

        verify(realizados).findByCita_IdOrderByIdAsc(5L);
    }

    @Test
    void listadoRechazaCitaInexistente() {
        when(citas.existsById(99L)).thenReturn(false);

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarPorCita(99L));

        verifyNoInteractions(realizados);
    }

    @Test
    void rechazaIdentificadoresInvalidosAntesDeConsultar() {
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class, () -> servicio.registrar(null, 1L)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class, () -> servicio.registrar(5L, 0L)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class, () -> servicio.obtenerPorId(-1L)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.listarPorCita(null)));

        verifyNoInteractions(citas, catalogo, realizados);
    }

    // Cita completada con una atención pasada y propietario identificado.
    private Cita citaValida() {
        Usuario propietario = Usuario.builder().id(3L).build();

        Mascota mascota = Mascota.builder().id(9L).propietario(propietario).build();

        return Cita.builder()
                .id(5L)
                .mascota(mascota)
                .estado("Completada")
                .fechaHora(LocalDateTime.now().minusDays(1))
                .build();
    }

    private ServicioClinica servicioValido() {
        return ServicioClinica.builder()
                .id(1L)
                .nombre("Consulta general")
                .precio(new BigDecimal("15000.00"))
                .activo(true)
                .build();
    }
}
