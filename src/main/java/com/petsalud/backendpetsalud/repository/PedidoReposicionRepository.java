package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.EstadoPedidoReposicion;
import com.petsalud.backendpetsalud.entity.PedidoReposicion;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Acceso a los pedidos de reposición.
 *
 * <p>Las reglas para generar, recibir o cancelar pedidos se implementarán en el servicio.
 */
@Repository
public interface PedidoReposicionRepository extends JpaRepository<PedidoReposicion, Long> {

    /*
     * Comprueba si un inventario ya tiene un pedido en cierto estado.
     *
     * El servicio usará PENDIENTE para evitar nuevas solicitudes
     * mientras exista otra pendiente de recepción.
     */
    boolean existsByInventario_IdAndEstado(Long inventarioId, EstadoPedidoReposicion estado);

    /*
     * Historial de pedidos de un inventario.
     * Los más recientes aparecen primero.
     * El ID resuelve el orden si dos pedidos tienen la misma fecha.
     */
    List<PedidoReposicion> findByInventario_IdOrderByFechaCreacionDescIdDesc(Long inventarioId);

    /*
     * Consulta los pedidos de una sede.
     *
     * JPQL recorre las relaciones de las entidades:
     * pedido → inventario → sucursal.
     */
    @Query(
            """
            SELECT pedido
            FROM PedidoReposicion pedido
            WHERE pedido.inventario.sucursal.id = :sucursalId
            ORDER BY pedido.fechaCreacion DESC, pedido.id DESC
            """)
    List<PedidoReposicion> buscarPorSucursal(@Param("sucursalId") Long sucursalId);

    // Permite consultar, por ejemplo, todos los pedidos pendientes.
    List<PedidoReposicion> findByEstadoOrderByFechaCreacionAscIdAsc(EstadoPedidoReposicion estado);

    /*
     * Busca y bloquea el pedido para modificarlo.
     *
     * Debe ejecutarse dentro de una transacción del servicio.
     * El bloqueo se libera al confirmar o revertir esa transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT pedido
            FROM PedidoReposicion pedido
            WHERE pedido.id = :id
            """)
    Optional<PedidoReposicion> buscarPorIdParaActualizar(@Param("id") Long id);

    /*
     * Obtiene solo el ID del inventario asociado al pedido.
     * Permite bloquear primero el inventario y después el pedido,
     * manteniendo el mismo orden de bloqueo en el servicio.
     */
    @Query(
            """
            SELECT pedido.inventario.id
            FROM PedidoReposicion pedido
            WHERE pedido.id = :pedidoId
            """)
    Optional<Long> buscarInventarioIdPorPedidoId(@Param("pedidoId") Long pedidoId);
}
