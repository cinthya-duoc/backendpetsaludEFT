package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.ResultadoLaboratorio;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.ResultadoLaboratorioRepository;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas de negocio sin iniciar Spring ni utilizar una base. Las restricciones Jakarta se
 * comprueban con un validador real.
 */
@ExtendWith(MockitoExtension.class)
class ResultadoLaboratorioServiceTest {

    @Mock private ResultadoLaboratorioRepository resultados;

    @Mock private ExpedienteMedicoRepository expedientes;

    @Mock private MascotaRepository mascotas;

    private static ValidatorFactory validatorFactory;
    private ResultadoLaboratorioService servicio;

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
                new ResultadoLaboratorioService(
                        resultados, expedientes, mascotas, validatorFactory.getValidator());
    }

    @Test
    void registraResultadoConElExpedienteIndicado() {
        ResultadoLaboratorio solicitud = solicitudValida();

        ExpedienteMedico expedienteDelCuerpo = new ExpedienteMedico();
        expedienteDelCuerpo.setId(99L);
        solicitud.setExpediente(expedienteDelCuerpo);

        ExpedienteMedico expedienteReal = new ExpedienteMedico();
        expedienteReal.setId(2L);

        when(expedientes.findById(2L)).thenReturn(Optional.of(expedienteReal));
        when(resultados.save(any(ResultadoLaboratorio.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        ResultadoLaboratorio guardado = servicio.registrar(2L, solicitud);

        assertAll(
                () -> assertNotSame(solicitud, guardado),
                () -> assertSame(expedienteReal, guardado.getExpediente()),
                () -> assertEquals("Hemograma", guardado.getExamen()),
                () -> assertEquals("Laboratorio Central", guardado.getLaboratorio()),
                () -> assertEquals(solicitud.getFechaMuestra(), guardado.getFechaMuestra()),
                () -> assertEquals(solicitud.getFechaResultado(), guardado.getFechaResultado()),
                () -> assertEquals(solicitud.getResultado(), guardado.getResultado()),
                // El objeto original no debe modificarse.
                () -> assertSame(expedienteDelCuerpo, solicitud.getExpediente()));

        verify(resultados).save(guardado);
    }

    @Test
    void permiteResultadoElMismoDiaDeLaMuestra() {
        ResultadoLaboratorio solicitud = solicitudValida();
        solicitud.setFechaResultado(solicitud.getFechaMuestra());

        when(expedientes.findById(2L)).thenReturn(Optional.of(new ExpedienteMedico()));
        when(resultados.save(any(ResultadoLaboratorio.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        ResultadoLaboratorio guardado = servicio.registrar(2L, solicitud);

        assertEquals(guardado.getFechaMuestra(), guardado.getFechaResultado());
    }

    @Test
    void rechazaResultadoAnteriorALaMuestra() {
        ResultadoLaboratorio solicitud = solicitudValida();
        solicitud.setFechaResultado(solicitud.getFechaMuestra().minusDays(1));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        assertEquals(
                "La fecha del resultado no puede ser anterior " + "a la toma de muestra",
                error.getMessage());

        verificarSinConsultas();
    }

    @ParameterizedTest(name = "Rechaza fecha futura en {0}")
    @ValueSource(strings = {"fechaMuestra", "fechaResultado"})
    void rechazaFechasFuturas(String campo) {
        ResultadoLaboratorio solicitud = solicitudValida();

        if (campo.equals("fechaMuestra")) {
            solicitud.setFechaMuestra(LocalDate.now().plusDays(1));
        } else {
            solicitud.setFechaResultado(LocalDate.now().plusDays(1));
        }

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @ParameterizedTest(name = "Rechaza fecha ausente: {0}")
    @ValueSource(strings = {"fechaMuestra", "fechaResultado"})
    void rechazaFechasAusentes(String campo) {
        ResultadoLaboratorio solicitud = solicitudValida();

        if (campo.equals("fechaMuestra")) {
            solicitud.setFechaMuestra(null);
        } else {
            solicitud.setFechaResultado(null);
        }

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @ParameterizedTest(name = "Rechaza campo obligatorio vacío: {0}")
    @ValueSource(strings = {"examen", "laboratorio", "resultado"})
    void rechazaCamposObligatoriosVacios(String campo) {
        ResultadoLaboratorio solicitud = solicitudValida();

        switch (campo) {
            case "examen" -> solicitud.setExamen(" ");
            case "laboratorio" -> solicitud.setLaboratorio(" ");
            case "resultado" -> solicitud.setResultado(" ");
            default -> throw new IllegalArgumentException("Campo desconocido");
        }

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaSolicitudNula() {
        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, null));

        verificarSinConsultas();
    }

    @Test
    void rechazaIdentificadorEnUnNuevoResultado() {
        ResultadoLaboratorio solicitud = solicitudValida();
        solicitud.setId(10L);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaExpedienteInexistente() {
        when(expedientes.findById(99L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.registrar(99L, solicitudValida()));

        verifyNoInteractions(resultados, mascotas);
    }

    @Test
    void consultaResultadoExistente() {
        ResultadoLaboratorio registro = solicitudValida();
        registro.setId(10L);

        when(resultados.findById(10L)).thenReturn(Optional.of(registro));

        assertSame(registro, servicio.obtenerPorId(10L));
    }

    @Test
    void rechazaResultadoInexistente() {
        when(resultados.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPorId(99L));
    }

    @Test
    void mascotaExistenteSinResultadosDevuelveListaVacia() {
        when(mascotas.existsById(9L)).thenReturn(true);
        when(resultados.findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(9L))
                .thenReturn(List.of());

        assertTrue(servicio.listarPorMascota(9L).isEmpty());

        verify(resultados).findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(9L);
    }

    @Test
    void rechazaMascotaInexistenteSinConsultarResultados() {
        when(mascotas.existsById(99L)).thenReturn(false);

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarPorMascota(99L));

        verifyNoInteractions(resultados);
    }

    @Test
    void rechazaIdentificadoresInvalidosAntesDeConsultar() {
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.registrar(null, solicitudValida())),
                () -> assertThrows(IllegalArgumentException.class, () -> servicio.obtenerPorId(0L)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.listarPorMascota(-1L)));

        verificarSinConsultas();
    }

    // Datos válidos comunes. Las fechas son relativas al día de ejecución.
    private ResultadoLaboratorio solicitudValida() {
        return ResultadoLaboratorio.builder()
                .examen("Hemograma")
                .laboratorio("Laboratorio Central")
                .fechaMuestra(LocalDate.now().minusDays(2))
                .fechaResultado(LocalDate.now().minusDays(1))
                .resultado("Valores dentro de los rangos informados")
                .observaciones("Revisado por el veterinario")
                .build();
    }

    private void verificarSinConsultas() {
        verifyNoInteractions(resultados, expedientes, mascotas);
    }
}
