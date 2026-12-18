package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;
import com.petsalud.backendpetsalud.entity.EstadoPedidoReposicion;
import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.PedidoReposicion;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ConfiguracionReposicionRepository;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.PedidoReposicionRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Genera y procesa pedidos de abastecimiento.
 *
 * <p>Las escrituras se realizan dentro de transacciones. El inventario se bloquea antes que el
 * pedido para coordinar operaciones simultáneas siguiendo un orden consistente.
 */
@Service
@Transactional(readOnly = true)
public class PedidoReposicionServiceImpl implements PedidoReposicionService {

    private final PedidoReposicionRepository pedidoRepository;
    private final InventarioSucursalRepository inventarioRepository;
    private final ConfiguracionReposicionRepository configuracionRepository;
    private final SucursalRepository sucursalRepository;

    public PedidoReposicionServiceImpl(
            PedidoReposicionRepository pedidoRepository,
            InventarioSucursalRepository inventarioRepository,
            ConfiguracionReposicionRepository configuracionRepository,
            SucursalRepository sucursalRepository) {
        this.pedidoRepository = pedidoRepository;
        this.inventarioRepository = inventarioRepository;
        this.configuracionRepository = configuracionRepository;
        this.sucursalRepository = sucursalRepository;
    }

    @Override
    @Transactional
    public Optional<PedidoReposicion> generarSiEsNecesario(Long inventarioId) {
        validarIdentificador(inventarioId, "inventarioId");

        /*
         * Bloqueamos antes de comprobar pedidos pendientes.
         * Las generaciones que utilicen este servicio para
         * el mismo inventario se procesarán de forma coordinada.
         */
        InventarioSucursal inventario = buscarInventarioBloqueado(inventarioId);

        // Stock igual al umbral no requiere reposición.
        if (inventario.getStock() >= inventario.getUmbralReposicion()) {
            return Optional.empty();
        }

        /*
         * Sin una regla de abastecimiento no sabemos a quién
         * ni cuánto pedir. No se genera un pedido.
         */
        Optional<ConfiguracionReposicion> configuracionEncontrada =
                configuracionRepository.findByInventario_Id(inventarioId);

        if (configuracionEncontrada.isEmpty()) {
            return Optional.empty();
        }

        // Evita repetir el pedido mientras exista uno pendiente.
        boolean tienePendiente =
                pedidoRepository.existsByInventario_IdAndEstado(
                        inventarioId, EstadoPedidoReposicion.PENDIENTE);

        if (tienePendiente) {
            return Optional.empty();
        }

        ConfiguracionReposicion configuracion = configuracionEncontrada.orElseThrow();

        /*
         * Guardamos una copia del proveedor y de la cantidad
         * elegidos en este momento para conservar lo solicitado.
         */
        PedidoReposicion pedido =
                PedidoReposicion.builder()
                        .inventario(inventario)
                        .proveedor(configuracion.getProveedor())
                        .cantidadSolicitada(configuracion.getCantidadReposicion())
                        .estado(EstadoPedidoReposicion.PENDIENTE)
                        .fechaCreacion(LocalDateTime.now())
                        .build();

        // Generar el pedido no modifica el stock.
        return Optional.of(pedidoRepository.save(pedido));
    }

    @Override
    @Transactional
    public PedidoReposicion recibirPedido(Long pedidoId) {
        validarIdentificador(pedidoId, "pedidoId");

        PedidoReposicion pedido = buscarPedidoConInventarioBloqueado(pedidoId);

        comprobarQueEstaPendiente(pedido);

        InventarioSucursal inventario = pedido.getInventario();

        /*
         * Sumamos usando long para comprobar el límite antes
         * de convertir el resultado al tipo Integer del stock.
         */
        long nuevoStock = (long) inventario.getStock() + pedido.getCantidadSolicitada();

        if (nuevoStock > 100000) {
            throw new IllegalArgumentException("La recepción superaría el stock máximo de 100000");
        }

        inventario.setStock((int) nuevoStock);
        pedido.setEstado(EstadoPedidoReposicion.RECIBIDO);
        pedido.setFechaRecepcion(LocalDateTime.now());

        /*
         * Stock y estado se confirman en la misma transacción.
         * Si una escritura falla con una excepción de ejecución,
         * la transacción revierte ambos cambios.
         */
        inventarioRepository.save(inventario);

        return pedidoRepository.save(pedido);
    }

    @Override
    @Transactional
    public PedidoReposicion cancelarPedido(Long pedidoId) {
        validarIdentificador(pedidoId, "pedidoId");

        PedidoReposicion pedido = buscarPedidoConInventarioBloqueado(pedidoId);

        comprobarQueEstaPendiente(pedido);

        /*
         * Cancelar no incorpora unidades al inventario.
         * La fecha de recepción permanece nula.
         */
        pedido.setEstado(EstadoPedidoReposicion.CANCELADO);

        return pedidoRepository.save(pedido);
    }

    @Override
    public PedidoReposicion obtenerPedidoPorId(Long pedidoId) {
        validarIdentificador(pedidoId, "pedidoId");

        return pedidoRepository
                .findById(pedidoId)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Pedido de reposición no encontrado"));
    }

    @Override
    public List<PedidoReposicion> listarPorSucursal(Long sucursalId) {
        validarIdentificador(sucursalId, "sucursalId");

        if (!sucursalRepository.existsById(sucursalId)) {
            throw new RecursoNoEncontradoException("Sucursal no encontrada");
        }

        return pedidoRepository.buscarPorSucursal(sucursalId);
    }

    private InventarioSucursal buscarInventarioBloqueado(Long inventarioId) {
        return inventarioRepository
                .buscarPorIdParaActualizar(inventarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Inventario no encontrado"));
    }

    /**
     * Localiza la relación sin cargar primero el pedido completo. Después bloquea inventario y
     * pedido, en ese orden.
     */
    private PedidoReposicion buscarPedidoConInventarioBloqueado(Long pedidoId) {
        Long inventarioId =
                pedidoRepository
                        .buscarInventarioIdPorPedidoId(pedidoId)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Pedido de reposición no encontrado"));

        /*
         * El inventario queda cargado y bloqueado dentro
         * del contexto de persistencia de esta transacción.
         */
        buscarInventarioBloqueado(inventarioId);

        return pedidoRepository
                .buscarPorIdParaActualizar(pedidoId)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Pedido de reposición no encontrado"));
    }

    private void comprobarQueEstaPendiente(PedidoReposicion pedido) {
        if (pedido.getEstado() != EstadoPedidoReposicion.PENDIENTE) {
            throw new IllegalArgumentException("Solo se pueden procesar pedidos pendientes");
        }
    }

    private void validarIdentificador(Long id, String campo) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(campo + " debe ser un identificador positivo");
        }
    }
}
