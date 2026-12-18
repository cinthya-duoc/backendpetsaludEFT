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
 * Comprueba el mapeo de Venta y DetalleVenta con una base H2 real. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class VentaSucursalRepositoryTest {

    @Autowired private VentaRepository ventaRepository;

    @Autowired private TestEntityManager entityManager;

    private Usuario usuario;
    private Sucursal sucursal;
    private Producto producto;

    @Autowired private InventarioSucursalRepository inventarioRepository;

    @BeforeEach
    void prepararDatos() {
        usuario =
                entityManager.persist(
                        Usuario.builder()
                                .nombre("Cliente")
                                .apellido("Prueba")
                                .email("cliente.venta@ejemplo.cl")
                                .password("ClavePrueba123")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        sucursal =
                entityManager.persist(
                        Sucursal.builder()
                                .nombre("PetSalud Santiago")
                                .direccion("Avenida Central 123")
                                .ciudad("Santiago")
                                .build());

        producto =
                entityManager.persist(
                        Producto.builder()
                                .nombre("Alimento")
                                .descripcion("Producto de prueba")
                                .precio(new BigDecimal("1200.50"))
                                .stock(50)
                                .categoria("Alimentos")
                                .build());
    }

    @Test
    void guardaVentaYDetalleMedianteCascada() {
        Venta venta = nuevaVenta();

        /*
         * Solo guardamos la venta.
         * La cascada debe insertar también su detalle.
         */
        Venta guardada = ventaRepository.saveAndFlush(venta);
        Long ventaId = guardada.getId();
        Long usuarioId = usuario.getId();
        Long sucursalId = sucursal.getId();
        Long productoId = producto.getId();

        // Evita que la comprobación dependa de objetos en memoria.
        entityManager.clear();

        Venta recuperada = ventaRepository.findById(ventaId).orElseThrow();

        assertAll(
                () -> assertEquals(usuarioId, recuperada.getUsuario().getId()),
                () -> assertEquals(sucursalId, recuperada.getSucursal().getId()),
                () -> assertEquals(new BigDecimal("2401.00"), recuperada.getTotal()),
                () -> assertEquals(1, recuperada.getDetalles().size()));

        DetalleVenta detalle = recuperada.getDetalles().get(0);

        assertAll(
                () -> assertNotNull(detalle.getId()),
                () -> assertEquals(ventaId, detalle.getVenta().getId()),
                () -> assertEquals(productoId, detalle.getProducto().getId()),
                () -> assertEquals(2, detalle.getCantidad()),
                () -> assertEquals(new BigDecimal("1200.50"), detalle.getPrecioUnitario()),
                () -> assertEquals(new BigDecimal("2401.00"), detalle.getSubtotal()));
    }

    @Test
    void conservaElPrecioHistoricoAunqueCambieElCatalogo() {
        Venta guardada = ventaRepository.saveAndFlush(nuevaVenta());
        Long ventaId = guardada.getId();

        // El catálogo cambia después de registrar la compra.
        producto.setPrecio(new BigDecimal("1500.00"));
        entityManager.flush();
        entityManager.clear();

        Venta recuperada = ventaRepository.findById(ventaId).orElseThrow();

        DetalleVenta detalle = recuperada.getDetalles().get(0);

        assertAll(
                // El producto refleja el precio actual del catálogo.
                () -> assertEquals(new BigDecimal("1500.00"), detalle.getProducto().getPrecio()),
                // El detalle conserva el precio utilizado en la compra.
                () -> assertEquals(new BigDecimal("1200.50"), detalle.getPrecioUnitario()),
                () -> assertEquals(new BigDecimal("2401.00"), detalle.getSubtotal()),
                () -> assertEquals(new BigDecimal("2401.00"), recuperada.getTotal()));
    }

    @Test
    void admiteVentasHistoricasSinSucursalNiDetalles() {
        /*
         * Las ventas anteriores a la EFT no registraban sucursal
         * ni cantidades. Conservamos esos registros sin inventar datos.
         */
        Venta historica =
                Venta.builder()
                        .usuario(usuario)
                        .fecha(LocalDateTime.now())
                        .total(new BigDecimal("1200.50"))
                        .build();

        Long ventaId = ventaRepository.saveAndFlush(historica).getId();
        entityManager.clear();

        Venta recuperada = ventaRepository.findById(ventaId).orElseThrow();

        assertNull(recuperada.getSucursal());
        assertTrue(recuperada.getDetalles().isEmpty());
        assertEquals(new BigDecimal("1200.50"), recuperada.getTotal());
    }

    @Test
    void consultaInventarioParaVentaPorSucursalYProducto() {
        InventarioSucursal inventario =
                entityManager.persist(
                        InventarioSucursal.builder()
                                .sucursal(sucursal)
                                .producto(producto)
                                .stock(8)
                                .umbralReposicion(3)
                                .build());

        Long inventarioId = inventario.getId();
        Long sucursalId = sucursal.getId();
        Long productoId = producto.getId();

        entityManager.flush();
        entityManager.clear();

        /*
         * Ejecutamos la nueva consulta con bloqueo dentro de la
         * transacción de @DataJpaTest.
         * Esto comprueba su ejecución, no la concurrencia entre ventas.
         */
        InventarioSucursal recuperado =
                inventarioRepository.buscarParaVenta(sucursalId, productoId).orElseThrow();
        assertEquals(inventarioId, recuperado.getId());
        assertEquals(8, recuperado.getStock());
    }

    // Construye una venta con un detalle y sus importes ya calculados.
    private Venta nuevaVenta() {
        Venta venta =
                Venta.builder()
                        .usuario(usuario)
                        .sucursal(sucursal)
                        .fecha(LocalDateTime.now())
                        .total(new BigDecimal("2401.00"))
                        .build();

        DetalleVenta detalle =
                DetalleVenta.builder()
                        .producto(producto)
                        .cantidad(2)
                        .precioUnitario(new BigDecimal("1200.50"))
                        .subtotal(new BigDecimal("2401.00"))
                        .build();

        // Establece ambos lados de la relación.
        venta.agregarDetalle(detalle);

        return venta;
    }
}
