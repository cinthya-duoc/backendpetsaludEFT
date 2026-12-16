package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.entity.SeguimientoSalud;
import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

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
 * Prueba la coordinación de la tarea sin iniciar Spring. No espera intervalos reales ni utiliza una
 * base de datos.
 */
@ExtendWith(MockitoExtension.class)
class RecordatorioSeguimientoAutomaticoTest {

    @Mock private SeguimientoSaludRepository seguimientos;

    @Mock private RecordatorioSeguimientoService recordatorios;

    @Test
    void sinCandidatosNoIntentaGenerarAvisos() {
        when(seguimientos.buscarProximos(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        crearTarea(7).revisarSeguimientos();

        verifyNoInteractions(recordatorios);
    }

    @Test
    void procesaTodosLosCandidatosAunqueUnoYaTengaAviso() {
        when(seguimientos.buscarProximos(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(seguimiento(1L), seguimiento(2L)));

        when(recordatorios.generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.of(Notificacion.builder().id(10L).build()));

        // El segundo seguimiento ya podría tener un recordatorio.
        when(recordatorios.generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.empty());

        crearTarea(7).revisarSeguimientos();

        ArgumentCaptor<LocalDate> desde = ArgumentCaptor.forClass(LocalDate.class);

        ArgumentCaptor<LocalDate> hasta = ArgumentCaptor.forClass(LocalDate.class);

        verify(seguimientos).buscarProximos(desde.capture(), hasta.capture());

        assertEquals(desde.getValue().plusDays(7), hasta.getValue());

        // Utiliza la misma fecha en la consulta y en cada generación.
        verify(recordatorios).generarSiCorresponde(1L, desde.getValue(), 7);
        verify(recordatorios).generarSiCorresponde(2L, desde.getValue(), 7);

        verifyNoMoreInteractions(recordatorios);
    }

    @Test
    void continuaConElSiguienteSeguimientoSiUnoFalla() {
        when(seguimientos.buscarProximos(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(seguimiento(1L), seguimiento(2L)));

        when(recordatorios.generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7)))
                .thenThrow(new IllegalStateException("Fallo simulado del primer seguimiento"));

        when(recordatorios.generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7)))
                .thenReturn(Optional.of(Notificacion.builder().id(20L).build()));

        // El error individual se registra, pero no interrumpe el recorrido.
        assertDoesNotThrow(() -> crearTarea(7).revisarSeguimientos());

        var orden = inOrder(recordatorios);

        orden.verify(recordatorios).generarSiCorresponde(eq(1L), any(LocalDate.class), eq(7));
        orden.verify(recordatorios).generarSiCorresponde(eq(2L), any(LocalDate.class), eq(7));
    }

    @ParameterizedTest(name = "Anticipación válida: {0} días")
    @ValueSource(ints = {0, 7, 365})
    void utilizaLaVentanaConfigurada(int dias) {
        when(seguimientos.buscarProximos(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        crearTarea(dias).revisarSeguimientos();

        ArgumentCaptor<LocalDate> desde = ArgumentCaptor.forClass(LocalDate.class);

        ArgumentCaptor<LocalDate> hasta = ArgumentCaptor.forClass(LocalDate.class);

        verify(seguimientos).buscarProximos(desde.capture(), hasta.capture());

        assertEquals(desde.getValue().plusDays(dias), hasta.getValue());
    }

    @ParameterizedTest(name = "Rechaza anticipación de {0} días")
    @ValueSource(ints = {-1, 366})
    void rechazaConfiguracionesFueraDelRango(int dias) {
        assertThrows(IllegalArgumentException.class, () -> crearTarea(dias));

        verifyNoInteractions(seguimientos, recordatorios);
    }

    private RecordatorioSeguimientoAutomatico crearTarea(int dias) {
        return new RecordatorioSeguimientoAutomatico(seguimientos, recordatorios, dias);
    }

    private SeguimientoSalud seguimiento(Long id) {
        return SeguimientoSalud.builder().id(id).build();
    }
}
