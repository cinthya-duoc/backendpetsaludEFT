package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.*;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

/** El reporte de stock bajo utiliza inventarios, nunca Producto.stock. */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ProductoStockSucursalRepositoryTest {
    @Autowired private ProductoRepository productos;
    @Autowired private TestEntityManager em;

    @Test
    void filtraPorExistenciasDeSucursalSinDuplicarProductos() {
        var bajo = producto("Alimento", 999);
        var suficiente = producto("Juguete", 0);
        var sinInventario = producto("Collar", 0);
        var sedeA = sede("Santiago");
        var sedeB = sede("Valparaiso");
        inventario(bajo, sedeA, 2);
        inventario(bajo, sedeB, 4);
        inventario(suficiente, sedeA, 10);
        em.flush();
        em.clear();

        var resultado = productos.findByStockLessThan(10);
        assertEquals(1, resultado.size());
        assertEquals(bajo.getId(), resultado.get(0).getId());
        // Ni el cero histórico ni carecer de inventario significa tener stock bajo.
        assertNotEquals(suficiente.getId(), resultado.get(0).getId());
        assertNotEquals(sinInventario.getId(), resultado.get(0).getId());
    }

    private Producto producto(String nombre, int stockAnterior) {
        return em.persist(
                Producto.builder()
                        .nombre(nombre)
                        .categoria("Mascotas")
                        .precio(new BigDecimal("1000.00"))
                        .stock(stockAnterior)
                        .build());
    }

    private Sucursal sede(String ciudad) {
        return em.persist(
                Sucursal.builder()
                        .nombre("PetSalud " + ciudad)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build());
    }

    private void inventario(Producto producto, Sucursal sucursal, int stock) {
        em.persist(
                InventarioSucursal.builder()
                        .producto(producto)
                        .sucursal(sucursal)
                        .stock(stock)
                        .umbralReposicion(5)
                        .build());
    }
}
