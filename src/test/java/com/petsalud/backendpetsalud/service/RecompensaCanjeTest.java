package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

/** Reglas del saldo aisladas de la base de datos. */
@ExtendWith(MockitoExtension.class)
class RecompensaCanjeTest {
    @Mock RecompensaRepository repository;
    @Mock UsuarioRepository usuarios;
    @InjectMocks RecompensaServiceImpl servicio;

    @ParameterizedTest
    @ValueSource(ints = {40, 100})
    void descuentaSinSaldoNegativo(int cantidad) {
        var recompensa = Recompensa.builder().id(1L).puntos(100).build();
        when(repository.buscarParaCanje(1L)).thenReturn(Optional.of(recompensa));
        when(repository.save(recompensa)).thenAnswer(i -> i.getArgument(0));
        assertEquals(100 - cantidad, servicio.canjearPuntos(1L, cantidad).getPuntos());
        verifyNoInteractions(usuarios);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1, 10001})
    void cantidadInvalidaNoConsultaRepositorio(Integer cantidad) {
        assertThrows(IllegalArgumentException.class, () -> servicio.canjearPuntos(1L, cantidad));
        verifyNoInteractions(repository, usuarios);
    }

    @Test
    void saldoInsuficienteNoSeModifica() {
        var recompensa = Recompensa.builder().id(1L).puntos(30).build();
        when(repository.buscarParaCanje(1L)).thenReturn(Optional.of(recompensa));
        var error =
                assertThrows(IllegalArgumentException.class, () -> servicio.canjearPuntos(1L, 40));
        assertEquals("Saldo de puntos insuficiente", error.getMessage());
        assertEquals(30, recompensa.getPuntos());
        verify(repository, never()).save(any());
    }

    @Test
    void recursoInexistenteNoSeGuarda() {
        when(repository.buscarParaCanje(99L)).thenReturn(Optional.empty());
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.canjearPuntos(99L, 10));
        verify(repository, never()).save(any());
    }
}
