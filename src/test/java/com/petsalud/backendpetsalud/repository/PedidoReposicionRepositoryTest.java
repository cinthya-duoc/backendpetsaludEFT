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
import java.util.List;
import java.util.Optional;

/**
 * Pruebas de persistencia y consultas de pedidos de reposición.
 *
 * <p>Utilizan H2 en memoria y repositorios reales. Cada prueba se revierte automáticamente al
 * terminar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class PedidoReposicionRepositoryTest {

    @Autowired private PedidoReposicionRepository pedidoRepository;

    @Autowired private TestEntityManager entityManager;

    private Sucursal santiago;
    private Sucursal valparaiso;
    private Proveedor proveedor;
    private InventarioSucursal inventarioSantiago;
    private InventarioSucursal inventarioValparaiso;

    // Fechas fijas para comprobar el orden sin depender del reloj.
    private final LocalDateTime fechaAntigua = LocalDateTime.of(2026, 1, 10, 10, 0);

    private final LocalDateTime fechaReciente = LocalDateTime.of(2026, 1, 11, 10, 0);

    @BeforeEach
    void prepararDatos() {
        santiago = guardarSucursal("PetSalud Santiago", "Santiago");

        valparaiso = guardarSucursal("PetSalud Valparaiso", "Valparaiso");

        Producto producto =
                entityManager.persist(
                        Producto.builder()
                                .nombre("Alimento")
                                .descripcion("Producto de prueba")
                                .precio(new BigDecimal("1000.00"))
                                .stock(50)
                                .categoria("Alimentos")
                                .build());

        proveedor =
                entityManager.persist(
                        Proveedor.builder()
                                .nombre("Distribuidora Central")
                                .email("ventas@ejemplo.cl")
                                .telefono("+56912345678")
                                .build());

        inventarioSantiago = guardarInventario(santiago, producto);

        inventarioValparaiso = guardarInventario(valparaiso, producto);
    }

    @Test
    void guardaYRecuperaElPedidoConSusRelaciones() {
        PedidoReposicion guardado =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        Long pedidoId = guardado.getId();
        Long inventarioId = inventarioSantiago.getId();
        Long proveedorId = proveedor.getId();

        entityManager.clear();

        PedidoReposicion recuperado = pedidoRepository.findById(pedidoId).orElseThrow();

        assertNotNull(pedidoId);
        assertEquals(inventarioId, recuperado.getInventario().getId());
        assertEquals(proveedorId, recuperado.getProveedor().getId());
        assertEquals(Integer.valueOf(20), recuperado.getCantidadSolicitada());
        assertEquals(EstadoPedidoReposicion.PENDIENTE, recuperado.getEstado());
        assertEquals(fechaAntigua, recuperado.getFechaCreacion());
        assertNull(recuperado.getFechaRecepcion());
        assertNotNull(recuperado.getVersion());
    }

    @Test
    void obtieneElIdDelInventarioAsociadoAlPedido() {
        PedidoReposicion pedido =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        entityManager.clear();

        Long inventarioId =
                pedidoRepository.buscarInventarioIdPorPedidoId(pedido.getId()).orElseThrow();

        assertEquals(inventarioSantiago.getId(), inventarioId);
    }

    @Test
    void devuelveOptionalVacioParaUnPedidoInexistente() {
        /*
         * En esta prueba no se han guardado pedidos.
         * El identificador positivo no corresponde a ningún registro.
         */
        assertTrue(pedidoRepository.buscarInventarioIdPorPedidoId(999L).isEmpty());

        assertTrue(pedidoRepository.buscarPorIdParaActualizar(999L).isEmpty());
    }

    @Test
    void detectaPendientesPorInventarioSinConfundirEstadosOSedes() {
        guardarPedido(inventarioSantiago, EstadoPedidoReposicion.RECIBIDO, fechaAntigua);

        guardarPedido(inventarioValparaiso, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        /*
         * Santiago tiene un pedido recibido, pero no pendiente.
         * El pendiente de Valparaíso no debe afectar esa consulta.
         */
        assertFalse(
                pedidoRepository.existsByInventario_IdAndEstado(
                        inventarioSantiago.getId(), EstadoPedidoReposicion.PENDIENTE));

        assertTrue(
                pedidoRepository.existsByInventario_IdAndEstado(
                        inventarioValparaiso.getId(), EstadoPedidoReposicion.PENDIENTE));

        guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        assertTrue(
                pedidoRepository.existsByInventario_IdAndEstado(
                        inventarioSantiago.getId(), EstadoPedidoReposicion.PENDIENTE));
    }

    @Test
    void historialDeInventarioOrdenaPorFechaDescendenteEIdDescendente() {
        PedidoReposicion antiguo =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.CANCELADO, fechaAntigua);

        PedidoReposicion recientePrimero =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.RECIBIDO, fechaReciente);

        PedidoReposicion recienteSegundo =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        // Este registro pertenece a otro inventario y debe excluirse.
        guardarPedido(inventarioValparaiso, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        entityManager.clear();

        List<PedidoReposicion> resultado =
                pedidoRepository.findByInventario_IdOrderByFechaCreacionDescIdDesc(
                        inventarioSantiago.getId());

        assertEquals(
                List.of(recienteSegundo.getId(), recientePrimero.getId(), antiguo.getId()),
                ids(resultado));
    }

    @Test
    void consultaPorSucursalFiltraYOrdenaLosPedidos() {
        PedidoReposicion antiguo =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.RECIBIDO, fechaAntigua);

        PedidoReposicion reciente =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        guardarPedido(inventarioValparaiso, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        entityManager.clear();

        List<PedidoReposicion> resultado = pedidoRepository.buscarPorSucursal(santiago.getId());

        assertEquals(List.of(reciente.getId(), antiguo.getId()), ids(resultado));

        assertTrue(
                resultado.stream()
                        .allMatch(
                                pedido ->
                                        pedido.getInventario()
                                                .getSucursal()
                                                .getId()
                                                .equals(santiago.getId())));
    }

    @Test
    void consultaPorEstadoDevuelvePrimeroLosPedidosMasAntiguos() {
        PedidoReposicion antiguo =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        PedidoReposicion reciente =
                guardarPedido(
                        inventarioValparaiso, EstadoPedidoReposicion.PENDIENTE, fechaReciente);

        guardarPedido(inventarioSantiago, EstadoPedidoReposicion.CANCELADO, fechaAntigua);

        entityManager.clear();

        List<PedidoReposicion> resultado =
                pedidoRepository.findByEstadoOrderByFechaCreacionAscIdAsc(
                        EstadoPedidoReposicion.PENDIENTE);

        assertEquals(List.of(antiguo.getId(), reciente.getId()), ids(resultado));

        assertTrue(
                resultado.stream()
                        .allMatch(
                                pedido -> pedido.getEstado() == EstadoPedidoReposicion.PENDIENTE));
    }

    @Test
    void consultaParaActualizarRecuperaElPedidoDentroDeLaTransaccion() {
        PedidoReposicion guardado =
                guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        entityManager.clear();

        /*
         * DataJpaTest mantiene una transacción activa.
         * Esto permite ejecutar la consulta con bloqueo.
         *
         * No se simula aquí una segunda operación concurrente.
         */
        Optional<PedidoReposicion> resultado =
                pedidoRepository.buscarPorIdParaActualizar(guardado.getId());

        assertTrue(resultado.isPresent());
        assertEquals(guardado.getId(), resultado.orElseThrow().getId());
    }

    @Test
    void sucursalSinPedidosDevuelveListaVacia() {
        guardarPedido(inventarioSantiago, EstadoPedidoReposicion.PENDIENTE, fechaAntigua);

        assertTrue(pedidoRepository.buscarPorSucursal(valparaiso.getId()).isEmpty());
    }

    // Métodos auxiliares para preparar datos válidos.

    private Sucursal guardarSucursal(String nombre, String ciudad) {
        return entityManager.persist(
                Sucursal.builder()
                        .nombre(nombre)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build());
    }

    private InventarioSucursal guardarInventario(Sucursal sucursal, Producto producto) {
        return entityManager.persist(
                InventarioSucursal.builder()
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(4)
                        .umbralReposicion(5)
                        .build());
    }

    private PedidoReposicion guardarPedido(
            InventarioSucursal inventario, EstadoPedidoReposicion estado, LocalDateTime fecha) {
        PedidoReposicion pedido =
                PedidoReposicion.builder()
                        .inventario(inventario)
                        .proveedor(proveedor)
                        .cantidadSolicitada(20)
                        .estado(estado)
                        .fechaCreacion(fecha)
                        .build();

        // Solo los pedidos recibidos tienen fecha de recepción.
        if (estado == EstadoPedidoReposicion.RECIBIDO) {
            pedido.setFechaRecepcion(fecha.plusHours(1));
        }

        return pedidoRepository.saveAndFlush(pedido);
    }

    private List<Long> ids(List<PedidoReposicion> pedidos) {
        return pedidos.stream().map(PedidoReposicion::getId).toList();
    }
}
