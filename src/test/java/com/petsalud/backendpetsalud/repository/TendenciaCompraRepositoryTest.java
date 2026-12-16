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
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Comprueba la agrupación diaria de compras mediante H2. Cada prueba se revierte automáticamente al
 * finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class TendenciaCompraRepositoryTest {

    private static final LocalDateTime DESDE = LocalDate.of(2026, 12, 1).atStartOfDay();

    private static final LocalDateTime HASTA = LocalDate.of(2027, 1, 1).atStartOfDay();

    @Autowired private DetalleVentaRepository repositorio;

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
                                .email("tendencias@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        santiago = guardarSucursal("Santiago");
        valparaiso = guardarSucursal("Valparaiso");
        alimento = guardarProducto("Alimento");
        juguete = guardarProducto("Juguete");
    }

    @Test
    void cuentaUnaVentaConVariosDetallesUnaSolaVez() {
        Venta venta = nuevaVenta(santiago, DESDE.plusHours(10));

        agregarDetalle(venta, alimento, 2, "1000.00");
        agregarDetalle(venta, juguete, 3, "500.00");
        entityManager.persist(venta);

        limpiarCache();

        var resultado = repositorio.resumirTendenciaDiaria(DESDE, HASTA, null);

        assertEquals(1, resultado.size());

        var dia = resultado.get(0);

        assertAll(
                () -> assertEquals(2026, dia.getAnio()),
                () -> assertEquals(12, dia.getMes()),
                () -> assertEquals(1, dia.getDia()),
                () -> assertEquals(1L, dia.getNumeroVentas()),
                () -> assertEquals(5L, dia.getUnidadesVendidas()),
                () ->
                        assertEquals(
                                0, new BigDecimal("3500.00").compareTo(dia.getImporteVendido())));
    }

    @Test
    void agrupaComprasDelMismoDiaYOrdenaCronologicamente() {
        // Guardamos primero el día posterior para comprobar el ORDER BY.
        guardarVenta(santiago, DESDE.plusDays(2), 1, "500.00");
        guardarVenta(santiago, DESDE.plusHours(10), 2, "1000.00");
        guardarVenta(valparaiso, DESDE.plusHours(18), 3, "1200.00");

        limpiarCache();

        var resultado = repositorio.resumirTendenciaDiaria(DESDE, HASTA, null);

        assertEquals(2, resultado.size());

        var primero = resultado.get(0);
        var segundo = resultado.get(1);

        assertAll(
                () -> assertEquals(1, primero.getDia()),
                () -> assertEquals(2L, primero.getNumeroVentas()),
                () -> assertEquals(5L, primero.getUnidadesVendidas()),
                () ->
                        assertEquals(
                                0,
                                new BigDecimal("5600.00").compareTo(primero.getImporteVendido())),
                () -> assertEquals(3, segundo.getDia()),
                () -> assertEquals(1L, segundo.getNumeroVentas()),
                () -> assertEquals(1L, segundo.getUnidadesVendidas()));
    }

    @Test
    void filtraLasComprasPorSucursal() {
        guardarVenta(santiago, DESDE.plusHours(10), 2, "1000.00");
        guardarVenta(valparaiso, DESDE.plusHours(11), 8, "1000.00");

        limpiarCache();

        var resultado = repositorio.resumirTendenciaDiaria(DESDE, HASTA, santiago.getId());

        assertEquals(1, resultado.size());
        assertEquals(1L, resultado.get(0).getNumeroVentas());
        assertEquals(2L, resultado.get(0).getUnidadesVendidas());
        assertEquals(0, new BigDecimal("2000.00").compareTo(resultado.get(0).getImporteVendido()));
    }

    @Test
    void incluyeElInicioYExcluyeElFinalDelPeriodo() {
        guardarVenta(santiago, DESDE.minusSeconds(1), 10, "1000.00");
        guardarVenta(santiago, DESDE, 2, "1000.00");
        guardarVenta(santiago, HASTA.minusSeconds(1), 3, "1000.00");
        guardarVenta(santiago, HASTA, 20, "1000.00");

        limpiarCache();

        var resultado = repositorio.resumirTendenciaDiaria(DESDE, HASTA, null);

        assertEquals(2, resultado.size());
        assertEquals(1, resultado.get(0).getDia());
        assertEquals(2L, resultado.get(0).getUnidadesVendidas());
        assertEquals(31, resultado.get(1).getDia());
        assertEquals(3L, resultado.get(1).getUnidadesVendidas());
    }

    @Test
    void noMezclaElMismoNumeroDeDiaDeMesesOAniosDistintos() {
        guardarVenta(santiago, LocalDateTime.of(2026, 12, 1, 10, 0), 1, "1000.00");
        guardarVenta(santiago, LocalDateTime.of(2027, 1, 1, 10, 0), 2, "1000.00");
        guardarVenta(santiago, LocalDateTime.of(2027, 12, 1, 10, 0), 3, "1000.00");

        limpiarCache();

        var resultado =
                repositorio.resumirTendenciaDiaria(
                        DESDE, LocalDate.of(2028, 1, 1).atStartOfDay(), null);

        assertEquals(3, resultado.size());

        assertAll(
                () -> assertEquals(2026, resultado.get(0).getAnio()),
                () -> assertEquals(12, resultado.get(0).getMes()),
                () -> assertEquals(2027, resultado.get(1).getAnio()),
                () -> assertEquals(1, resultado.get(1).getMes()),
                () -> assertEquals(2027, resultado.get(2).getAnio()),
                () -> assertEquals(12, resultado.get(2).getMes()));
    }

    @Test
    void devuelveListaVaciaSinInventarDiasSinVentas() {
        guardarVenta(santiago, DESDE.minusDays(1), 2, "1000.00");

        limpiarCache();

        assertTrue(repositorio.resumirTendenciaDiaria(DESDE, HASTA, null).isEmpty());
    }

    // Métodos auxiliares para preparar las entidades de prueba.

    private Sucursal guardarSucursal(String ciudad) {
        return entityManager.persist(
                Sucursal.builder()
                        .nombre("PetSalud " + ciudad)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build());
    }

    private Producto guardarProducto(String nombre) {
        return entityManager.persist(
                Producto.builder()
                        .nombre(nombre)
                        .descripcion("Producto de prueba")
                        .categoria("Mascotas")
                        .precio(new BigDecimal("1000.00"))
                        .stock(50)
                        .build());
    }

    private Venta nuevaVenta(Sucursal sucursal, LocalDateTime fecha) {
        return Venta.builder()
                .usuario(usuario)
                .sucursal(sucursal)
                .fecha(fecha)
                .total(new BigDecimal("0.00"))
                .build();
    }

    private void agregarDetalle(Venta venta, Producto producto, int cantidad, String precio) {
        BigDecimal precioHistorico = new BigDecimal(precio);
        BigDecimal subtotal = precioHistorico.multiply(BigDecimal.valueOf(cantidad));

        venta.agregarDetalle(
                DetalleVenta.builder()
                        .producto(producto)
                        .cantidad(cantidad)
                        .precioUnitario(precioHistorico)
                        .subtotal(subtotal)
                        .build());

        venta.setTotal(venta.getTotal().add(subtotal));
    }

    private void guardarVenta(Sucursal sucursal, LocalDateTime fecha, int cantidad, String precio) {
        Venta venta = nuevaVenta(sucursal, fecha);
        agregarDetalle(venta, alimento, cantidad, precio);
        entityManager.persist(venta);
    }

    private void limpiarCache() {
        // Fuerza escrituras y evita depender de la caché de entidades.
        entityManager.flush();
        entityManager.clear();
    }
}
