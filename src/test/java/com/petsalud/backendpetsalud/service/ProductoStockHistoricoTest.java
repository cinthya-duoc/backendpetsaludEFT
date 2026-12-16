package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.repository.ProductoRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

/** El catálogo no administra el stock por sucursal ni expone el valor antiguo. */
@ExtendWith(MockitoExtension.class)
class ProductoStockHistoricoTest {
    @Mock private ProductoRepository repo;
    @InjectMocks private ProductoServiceImpl servicio;

    @Test
    void crearCatalogoNoIntroduceExistenciasGlobales() {
        var producto = producto();
        when(repo.findByNombre("Alimento")).thenReturn(Optional.empty());
        when(repo.save(producto)).thenReturn(producto);
        assertEquals(0, servicio.agregarProducto(producto).getStock());
    }

    @Test
    void editarCatalogoConservaElDatoHistorico() {
        var existente = producto();
        var solicitud = producto();
        solicitud.setStock(999);
        when(repo.findById(1L)).thenReturn(Optional.of(existente));
        when(repo.save(existente)).thenReturn(existente);
        assertEquals(3, servicio.actualizarProducto(1L, solicitud).getStock());
    }

    @Test
    void jsonNoRecibeNiPublicaStockHistorico() throws Exception {
        var mapper = new ObjectMapper();
        assertFalse(mapper.readTree(mapper.writeValueAsString(producto())).has("stock"));
        Producto recibido =
                mapper.readValue(
                        """
                        {"nombre":"Alimento","precio":1000,"categoria":"Alimentos","stock":999}
                        """,
                        Producto.class);
        assertEquals(0, recibido.getStock());
    }

    private Producto producto() {
        return Producto.builder()
                .nombre("Alimento")
                .precio(new BigDecimal("1000.00"))
                .categoria("Alimentos")
                .stock(3)
                .build();
    }
}
