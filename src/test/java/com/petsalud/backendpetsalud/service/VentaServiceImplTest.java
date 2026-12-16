package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.entity.Venta;
import com.petsalud.backendpetsalud.repository.VentaRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

/** Aísla las consultas de ventas; la creación se comprueba en VentaSucursalServiceImplTest. */
@ExtendWith(MockitoExtension.class)
class VentaServiceImplTest {
    @Mock private VentaRepository ventaRepository;
    @InjectMocks private VentaServiceImpl ventaService;

    @Test
    void obtieneUnaVentaExistente() {
        Venta venta = Venta.builder().id(10L).build();

        when(ventaRepository.findById(10L)).thenReturn(Optional.of(venta));

        Optional<Venta> resultado = ventaService.obtenerVentaPorId(10L);

        assertTrue(resultado.isPresent());
        org.junit.jupiter.api.Assertions.assertSame(venta, resultado.orElseThrow());
        verify(ventaRepository).findById(10L);
    }

    @Test
    void devuelveOptionalVacioCuandoLaVentaNoExiste() {
        when(ventaRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<Venta> resultado = ventaService.obtenerVentaPorId(99L);

        assertTrue(resultado.isEmpty());
        verify(ventaRepository).findById(99L);
    }

    @Test
    void consultaLasVentasDelUsuarioSolicitado() {
        Venta venta = Venta.builder().id(10L).usuario(Usuario.builder().id(3L).build()).build();

        List<Venta> ventas = List.of(venta);

        when(ventaRepository.findByUsuarioId(3L)).thenReturn(ventas);

        List<Venta> resultado = ventaService.listarVentasPorUsuario(3L);

        // Comprobamos el resultado y el usuario enviado al repositorio.
        org.junit.jupiter.api.Assertions.assertSame(ventas, resultado);
        verify(ventaRepository).findByUsuarioId(3L);
    }

    @Test
    void devuelveListaVaciaCuandoNoHayVentasRegistradas() {
        when(ventaRepository.findAll()).thenReturn(List.of());

        List<Venta> resultado = ventaService.listarTodasLasVentas();

        assertTrue(resultado.isEmpty());
        verify(ventaRepository).findAll();
    }
}
