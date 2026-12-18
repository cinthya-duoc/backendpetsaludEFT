package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ServicioClinica;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ServicioClinicaRepository;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Pruebas de negocio del catálogo. No inicia Spring ni utiliza una base de datos. */
@ExtendWith(MockitoExtension.class)
class ServicioClinicaServiceTest {

    @Mock private ServicioClinicaRepository repositorio;

    private static ValidatorFactory validatorFactory;
    private ServicioClinicaService servicio;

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
        servicio = new ServicioClinicaService(repositorio, validatorFactory.getValidator());
    }

    @Test
    void registraServicioNormalizandoNombreYActivandolo() {
        ServicioClinica solicitud = solicitudValida();
        solicitud.setNombre("  Consulta general  ");
        solicitud.setActivo(false);

        when(repositorio.existsByNombreIgnoreCase("Consulta general")).thenReturn(false);
        when(repositorio.saveAndFlush(any(ServicioClinica.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        ServicioClinica guardado = servicio.registrar(solicitud);

        assertAll(
                () -> assertNotSame(solicitud, guardado),
                () -> assertEquals("Consulta general", guardado.getNombre()),
                () -> assertEquals(Boolean.TRUE, guardado.getActivo()),
                () -> assertEquals(new BigDecimal("15000.00"), guardado.getPrecio()),
                // No modifica el objeto recibido.
                () -> assertEquals("  Consulta general  ", solicitud.getNombre()),
                () -> assertEquals(Boolean.FALSE, solicitud.getActivo()));

        verify(repositorio).saveAndFlush(guardado);
    }

    @Test
    void rechazaNombreDuplicado() {
        when(repositorio.existsByNombreIgnoreCase("Consulta general")).thenReturn(true);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrar(solicitudValida()));

        assertEquals("Ya existe un servicio con ese nombre", error.getMessage());

        verify(repositorio, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "Rechaza nombre inválido: {0}")
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rechazaNombreAusenteOVacio(String nombre) {
        ServicioClinica solicitud = solicitudValida();
        solicitud.setNombre(nombre);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(solicitud));

        verifyNoInteractions(repositorio);
    }

    @ParameterizedTest(name = "Rechaza precio inválido: {0}")
    @ValueSource(strings = {"0.00", "-1.00", "15000.001", "10000000.00"})
    void rechazaPreciosFueraDeLasRestricciones(String precio) {
        ServicioClinica solicitud = solicitudValida();
        solicitud.setPrecio(new BigDecimal(precio));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(solicitud));

        verifyNoInteractions(repositorio);
    }

    @Test
    void rechazaPrecioAusente() {
        ServicioClinica solicitud = solicitudValida();
        solicitud.setPrecio(null);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(solicitud));

        verifyNoInteractions(repositorio);
    }

    @Test
    void rechazaSolicitudNula() {
        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(null));

        verifyNoInteractions(repositorio);
    }

    @Test
    void rechazaIdentificadorEnUnServicioNuevo() {
        ServicioClinica solicitud = solicitudValida();
        solicitud.setId(10L);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(solicitud));

        verifyNoInteractions(repositorio);
    }

    @Test
    void consultaUnServicioAunqueEsteInactivo() {
        ServicioClinica registro = solicitudValida();
        registro.setId(1L);
        registro.setActivo(false);

        when(repositorio.findById(1L)).thenReturn(Optional.of(registro));

        assertSame(registro, servicio.obtenerPorId(1L));
    }

    @Test
    void rechazaServicioInexistente() {
        when(repositorio.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPorId(99L));
    }

    @Test
    void listaLosServiciosActivosDevueltosPorElRepositorio() {
        List<ServicioClinica> esperado = List.of(solicitudValida());

        when(repositorio.findByActivoTrueOrderByNombreAscIdAsc()).thenReturn(esperado);

        assertSame(esperado, servicio.listarActivos());

        verify(repositorio).findByActivoTrueOrderByNombreAscIdAsc();
    }

    @Test
    void desactivaSinEliminarElServicio() {
        ServicioClinica registro = solicitudValida();
        registro.setId(1L);

        when(repositorio.findById(1L)).thenReturn(Optional.of(registro));
        when(repositorio.save(registro)).thenReturn(registro);

        ServicioClinica resultado = servicio.desactivar(1L);

        assertSame(registro, resultado);
        assertEquals(Boolean.FALSE, resultado.getActivo());

        verify(repositorio).save(registro);
        verify(repositorio, never()).delete(any(ServicioClinica.class));
        verify(repositorio, never()).deleteById(anyLong());
    }

    @Test
    void permiteRepetirLaDesactivacion() {
        ServicioClinica registro = solicitudValida();
        registro.setId(1L);
        registro.setActivo(false);

        when(repositorio.findById(1L)).thenReturn(Optional.of(registro));
        when(repositorio.save(registro)).thenReturn(registro);

        assertEquals(Boolean.FALSE, servicio.desactivar(1L).getActivo());
    }

    @ParameterizedTest(name = "Rechaza identificador inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresInvalidos(Long id) {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> servicio.obtenerPorId(id)),
                () -> assertThrows(IllegalArgumentException.class, () -> servicio.desactivar(id)));

        verifyNoInteractions(repositorio);
    }

    // Solicitud válida común para las pruebas.
    private ServicioClinica solicitudValida() {
        return ServicioClinica.builder()
                .nombre("Consulta general")
                .descripcion("Atencion veterinaria general")
                .precio(new BigDecimal("15000.00"))
                .activo(true)
                .build();
    }
}
