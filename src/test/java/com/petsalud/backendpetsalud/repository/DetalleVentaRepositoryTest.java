package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Comprueba la consulta de productos vendidos con persistencia real en H2. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class DetalleVentaRepositoryTest {

    private static final LocalDateTime DESDE = LocalDateTime.of(2026, 12, 1, 0, 0);

    private static final LocalDateTime HASTA = LocalDateTime.of(2027, 1, 1, 0, 0);

    @Autowired private DetalleVentaRepository detalleRepository;

    @Autowired private TestEntityManager entityManager;

    private Usuario usuario;
    private Sucursal santiago;
    private Sucursal valparaiso;
    private Producto alimento;
    private Producto juguete;

    @BeforeEach
    void prepararDatos() {
        usuario =
                entityManager.persist(
                        Usuario.builder()
                                .nombre("Cliente")
                                .apellido("Prueba")
                                .email("reporte@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        santiago = guardarSucursal("PetSalud Santiago", "Santiago");
        valparaiso = guardarSucursal("PetSalud Valparaiso", "Valparaiso");

        alimento = guardarProducto("Alimento");
        juguete = guardarProducto("Juguete");
    }

    @Test
    void sumaCantidadesImportesYVentasDistintasPorProducto() {
        guardarVenta(santiago, alimento, DESDE.plusDays(1), 2, "1000.00");
        guardarVenta(valparaiso, alimento, DESDE.plusDays(2), 3, "1200.00");
        guardarVenta(santiago, juguete, DESDE.plusDays(3), 1, "500.00");

        limpiarCache();

        var resultado = detalleRepository.resumirProductosVendidos(DESDE, HASTA, null);

        assertEquals(2, resultado.size());

        // Alimento: cinco unidades en dos compras, con precios distintos.
        var primero = resultado.get(0);

        assertAll(
                () -> assertEquals(alimento.getId(), primero.getProductoId()),
                () -> assertEquals("Alimento", primero.getNombre()),
                () -> assertEquals(5L, primero.getUnidadesVendidas()),
                () -> assertEquals(2L, primero.getNumeroVentas()),
                () ->
                        assertEquals(
                                0,
                                new BigDecimal("5600.00").compareTo(primero.getImporteVendido())));

        var segundo = resultado.get(1);

        assertAll(
                () -> assertEquals(juguete.getId(), segundo.getProductoId()),
                () -> assertEquals(1L, segundo.getUnidadesVendidas()),
                () -> assertEquals(1L, segundo.getNumeroVentas()),
                () ->
                        assertEquals(
                                0,
                                new BigDecimal("500.00").compareTo(segundo.getImporteVendido())));
    }

    @Test
    void filtraLasVentasDeLaSucursalSolicitada() {
        guardarVenta(santiago, alimento, DESDE.plusDays(1), 2, "1000.00");
        guardarVenta(valparaiso, alimento, DESDE.plusDays(1), 8, "1000.00");
        guardarVenta(valparaiso, juguete, DESDE.plusDays(1), 4, "500.00");

        limpiarCache();

        var resultado = detalleRepository.resumirProductosVendidos(DESDE, HASTA, santiago.getId());

        assertEquals(1, resultado.size());
        assertEquals(alimento.getId(), resultado.get(0).getProductoId());
        assertEquals(2L, resultado.get(0).getUnidadesVendidas());
        assertEquals(1L, resultado.get(0).getNumeroVentas());
    }

    @Test
    void incluyeElInicioYExcluyeElFinDelIntervalo() {
        // Fuera del intervalo: justo antes del inicio.
        guardarVenta(santiago, alimento, DESDE.minusSeconds(1), 10, "1000.00");

        // Dentro: coincide exactamente con el inicio.
        guardarVenta(santiago, alimento, DESDE, 2, "1000.00");

        // Dentro: justo antes del final.
        guardarVenta(santiago, alimento, HASTA.minusSeconds(1), 3, "1000.00");

        // Fuera: coincide exactamente con el final exclusivo.
        guardarVenta(santiago, alimento, HASTA, 20, "1000.00");

        limpiarCache();

        var resultado = detalleRepository.resumirProductosVendidos(DESDE, HASTA, null);

        assertEquals(1, resultado.size());
        assertEquals(5L, resultado.get(0).getUnidadesVendidas());
        assertEquals(2L, resultado.get(0).getNumeroVentas());
    }

    @Test
    void resuelveEmpatesUtilizandoElIdentificadorDelProducto() {
        // Insertamos las ventas en orden inverso al ID de los productos.
        guardarVenta(santiago, juguete, DESDE.plusDays(1), 2, "500.00");
        guardarVenta(santiago, alimento, DESDE.plusDays(1), 2, "1000.00");

        limpiarCache();

        var resultado = detalleRepository.resumirProductosVendidos(DESDE, HASTA, null);

        assertEquals(2, resultado.size());

        Long menorId = Math.min(alimento.getId(), juguete.getId());
        Long mayorId = Math.max(alimento.getId(), juguete.getId());

        assertEquals(menorId, resultado.get(0).getProductoId());
        assertEquals(mayorId, resultado.get(1).getProductoId());
    }

    @Test
    void conservaLosImportesHistoricosAunqueCambieElPrecioActual() {
        guardarVenta(santiago, alimento, DESDE.plusDays(1), 2, "1000.00");

        // El catálogo cambia después de la compra.
        alimento.setPrecio(new BigDecimal("9000.00"));

        limpiarCache();

        var resultado = detalleRepository.resumirProductosVendidos(DESDE, HASTA, null);

        assertEquals(1, resultado.size());
        assertEquals(0, new BigDecimal("2000.00").compareTo(resultado.get(0).getImporteVendido()));
    }

    @Test
    void devuelveListaVaciaCuandoNoHayVentasEnElPeriodo() {
        guardarVenta(santiago, alimento, DESDE.minusDays(1), 2, "1000.00");

        limpiarCache();

        assertTrue(detalleRepository.resumirProductosVendidos(DESDE, HASTA, null).isEmpty());
    }

    @Test
    void noInventaCantidadesParaVentasHistoricasSinDetalles() {
        // Esta venta conserva el modelo anterior, sin cantidades conocidas.
        entityManager.persist(
                Venta.builder()
                        .usuario(usuario)
                        .fecha(DESDE.plusDays(1))
                        .total(new BigDecimal("1000.00"))
                        .productos(java.util.List.of(alimento))
                        .build());

        limpiarCache();

        assertTrue(detalleRepository.resumirProductosVendidos(DESDE, HASTA, null).isEmpty());
    }

    // Métodos auxiliares para construir datos válidos.

    private Sucursal guardarSucursal(String nombre, String ciudad) {
        return entityManager.persist(
                Sucursal.builder()
                        .nombre(nombre)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build());
    }

    private Producto guardarProducto(String nombre) {
        return entityManager.persist(
                Producto.builder()
                        .nombre(nombre)
                        .descripcion("Producto de prueba")
                        .precio(new BigDecimal("1000.00"))
                        .stock(50)
                        .categoria("Mascotas")
                        .build());
    }

    private void guardarVenta(
            Sucursal sucursal,
            Producto producto,
            LocalDateTime fecha,
            int cantidad,
            String precio) {
        BigDecimal precioHistorico = new BigDecimal(precio);
        BigDecimal subtotal = precioHistorico.multiply(BigDecimal.valueOf(cantidad));

        Venta venta =
                Venta.builder()
                        .usuario(usuario)
                        .sucursal(sucursal)
                        .fecha(fecha)
                        .total(subtotal)
                        .build();

        venta.agregarDetalle(
                DetalleVenta.builder()
                        .producto(producto)
                        .cantidad(cantidad)
                        .precioUnitario(precioHistorico)
                        .subtotal(subtotal)
                        .build());

        // La cascada de Venta guarda también el detalle.
        entityManager.persist(venta);
    }

    private void limpiarCache() {
        // Fuerza las escrituras y comprueba lecturas desde la base.
        entityManager.flush();
        entityManager.clear();
    }
}
