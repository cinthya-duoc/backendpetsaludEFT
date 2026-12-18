package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.InvocationTargetException;
import java.util.stream.Stream;

/** El contrato de eliminación es uniforme en las cinco áreas que permiten DELETE. */
class EliminacionRecursoTest {
    record Caso(Class<?> servicio, Class<?> repositorio, String campo, String metodo) {}

    static Stream<Caso> casos() {
        return Stream.of(
                new Caso(
                        CitaServiceImpl.class,
                        CitaRepository.class,
                        "citaRepository",
                        "eliminarCita"),
                new Caso(
                        MascotaServiceImpl.class,
                        MascotaRepository.class,
                        "mascotaRepository",
                        "eliminarMascota"),
                new Caso(
                        ExpedienteMedicoServiceImpl.class,
                        ExpedienteMedicoRepository.class,
                        "expedienteMedicoRepository",
                        "eliminarRegistro"),
                new Caso(
                        ProductoServiceImpl.class,
                        ProductoRepository.class,
                        "productoRepository",
                        "eliminarProducto"),
                new Caso(
                        RecompensaServiceImpl.class,
                        RecompensaRepository.class,
                        "recompensaRepository",
                        "eliminarRecompensa"));
    }

    @ParameterizedTest
    @MethodSource("casos")
    @SuppressWarnings("unchecked")
    void inexistenteNoIntentaBorrar(Caso caso) throws Exception {
        var servicio = caso.servicio().getConstructor().newInstance();
        var repo = (JpaRepository<?, Long>) mock(caso.repositorio());
        ReflectionTestUtils.setField(servicio, caso.campo(), repo);
        var error =
                assertThrows(
                        InvocationTargetException.class,
                        () ->
                                caso.servicio()
                                        .getMethod(caso.metodo(), Long.class)
                                        .invoke(servicio, 99L));
        assertInstanceOf(RecursoNoEncontradoException.class, error.getCause());
        if (repo instanceof RecompensaRepository recompensas) {
            // La recompensa se carga bajo bloqueo para comprobar su origen.
            verify(recompensas).buscarParaCanje(99L);
        } else {
            verify(repo).existsById(99L);
        }
        verify(repo, never()).deleteById(anyLong());
    }

    @ParameterizedTest
    @MethodSource("casos")
    @SuppressWarnings("unchecked")
    void existenteSeElimina(Caso caso) throws Exception {
        var servicio = caso.servicio().getConstructor().newInstance();
        var repo = (JpaRepository<?, Long>) mock(caso.repositorio());
        if (repo instanceof RecompensaRepository recompensas) {
            when(recompensas.buscarParaCanje(7L))
                    .thenReturn(
                            java.util.Optional.of(
                                    com.petsalud.backendpetsalud.entity.Recompensa.builder()
                                            .id(7L)
                                            .build()));
        } else {
            when(repo.existsById(7L)).thenReturn(true);
        }
        ReflectionTestUtils.setField(servicio, caso.campo(), repo);
        caso.servicio().getMethod(caso.metodo(), Long.class).invoke(servicio, 7L);
        verify(repo).deleteById(7L);
    }
}
