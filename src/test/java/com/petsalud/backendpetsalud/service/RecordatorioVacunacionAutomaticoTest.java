package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Prueba la coordinación de la tarea sin iniciar Spring. No espera intervalos reales ni accede a
 * una base de datos.
 */
@ExtendWith(MockitoExtension.class)
class RecordatorioVacunacionAutomaticoTest {

    @Mock private RegistroVacunacionRepository vacunaciones;

    @Mock private RecordatorioVacunacionService recordatorios;

    @Test
    void sinCandidatasNoIntentaGenerarAvisos() {
        when(vacunaciones.buscarProximasDosis(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        crearTarea(7).revisarProximasDosis();

        verifyNoInteractions(recordatorios);
    }

    @Test
    void procesaTodasLasCandidatasAunqueUnaYaTengaAviso() {
        RegistroVacunacion primera = vacunacion(1L);
        RegistroVacunacion segunda = vacunacion(2L);

        when(vacunaciones.buscarProximasDosis(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(primera, segunda));

        when(recordatorios.generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.of(Notificacion.builder().id(10L).build()));

        // Un resultado vacío puede indicar que el aviso ya existe.
        when(recordatorios.generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.empty());

        crearTarea(7).revisarProximasDosis();

        ArgumentCaptor<LocalDate> desde = ArgumentCaptor.forClass(LocalDate.class);

        ArgumentCaptor<LocalDate> hasta = ArgumentCaptor.forClass(LocalDate.class);

        verify(vacunaciones).buscarProximasDosis(desde.capture(), hasta.capture());

        assertEquals(desde.getValue().plusDays(7), hasta.getValue());

        // Cada registro recibe la misma fecha utilizada en la consulta.
        verify(recordatorios).generarSiCorresponde(1L, desde.getValue(), 7);
        verify(recordatorios).generarSiCorresponde(2L, desde.getValue(), 7);
        verifyNoMoreInteractions(recordatorios);
    }

    @Test
    void continuaConLaSiguienteVacunacionSiUnaFalla() {
        when(vacunaciones.buscarProximasDosis(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(vacunacion(1L), vacunacion(2L)));

        when(recordatorios.generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7)))
                .thenThrow(new IllegalStateException("Fallo simulado del primer registro"));

        when(recordatorios.generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.of(Notificacion.builder().id(20L).build()));

        // El fallo individual se registra, pero no interrumpe el recorrido.
        assertDoesNotThrow(() -> crearTarea(7).revisarProximasDosis());

        var orden = inOrder(recordatorios);

        orden.verify(recordatorios).generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7));
        orden.verify(recordatorios).generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7));
    }

    @ParameterizedTest(name = "Anticipación válida: {0} días")
    @ValueSource(ints = {0, 7, 365})
    void utilizaLaVentanaConfigurada(int dias) {
        when(vacunaciones.buscarProximasDosis(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        crearTarea(dias).revisarProximasDosis();

        ArgumentCaptor<LocalDate> desde = ArgumentCaptor.forClass(LocalDate.class);

        ArgumentCaptor<LocalDate> hasta = ArgumentCaptor.forClass(LocalDate.class);

        verify(vacunaciones).buscarProximasDosis(desde.capture(), hasta.capture());

        assertEquals(desde.getValue().plusDays(dias), hasta.getValue());
    }

    @ParameterizedTest(name = "Rechaza anticipación de {0} días")
    @ValueSource(ints = {-1, 366})
    void rechazaConfiguracionesFueraDelRango(int dias) {
        assertThrows(IllegalArgumentException.class, () -> crearTarea(dias));

        verifyNoInteractions(vacunaciones, recordatorios);
    }

    private RecordatorioVacunacionAutomatico crearTarea(int dias) {
        return new RecordatorioVacunacionAutomatico(vacunaciones, recordatorios, dias);
    }

    private RegistroVacunacion vacunacion(Long id) {
        return RegistroVacunacion.builder().id(id).build();
    }
}
