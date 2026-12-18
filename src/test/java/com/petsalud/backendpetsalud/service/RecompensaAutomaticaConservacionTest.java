package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.repository.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

/** Conserva el registro que impide volver a asignar los mismos puntos. */
@ExtendWith(MockitoExtension.class)
class RecompensaAutomaticaConservacionTest {
    @Mock private RecompensaRepository repository;
    @Mock private UsuarioRepository usuarios;
    @InjectMocks private RecompensaServiceImpl servicio;

    @ParameterizedTest
    @ValueSource(strings = {"venta", "servicio"})
    void rechazaBorrarRecompensaAutomaticaInclusoSinSaldo(String origen) {
        var recompensa = Recompensa.builder().id(1L).puntos(0).build();
        if (origen.equals("venta")) recompensa.setVenta(new Venta());
        else recompensa.setServicioRealizado(new ServicioRealizado());
        when(repository.buscarParaCanje(1L)).thenReturn(Optional.of(recompensa));
        assertThrows(IllegalArgumentException.class, () -> servicio.eliminarRecompensa(1L));
        verify(repository, never()).deleteById(anyLong());
    }

    @Test
    void permiteEliminarRecompensaManual() {
        when(repository.buscarParaCanje(1L))
                .thenReturn(Optional.of(Recompensa.builder().id(1L).build()));
        servicio.eliminarRecompensa(1L);
        verify(repository).deleteById(1L);
    }
}
