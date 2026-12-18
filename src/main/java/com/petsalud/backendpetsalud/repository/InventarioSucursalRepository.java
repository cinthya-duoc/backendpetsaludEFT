package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.InventarioSucursal;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Consulta y guarda las existencias de productos por sucursal. */
@Repository
public interface InventarioSucursalRepository extends JpaRepository<InventarioSucursal, Long> {

    // Lista los registros de inventario de una sede.
    List<InventarioSucursal> findBySucursal_Id(Long sucursalId);

    // Consulta un producto en las distintas sedes.
    List<InventarioSucursal> findByProducto_Id(Long productoId);

    // Busca una combinación específica de sede y producto.
    Optional<InventarioSucursal> findBySucursal_IdAndProducto_Id(Long sucursalId, Long productoId);

    // Comprueba si esa combinación ya está registrada.
    boolean existsBySucursal_IdAndProducto_Id(Long sucursalId, Long productoId);

    /*
     * JPQL consulta los atributos de la entidad Java.
     * Identifica existencias inferiores a su umbral de reposición.
     */
    @Query(
            """
            SELECT inventario
            FROM InventarioSucursal inventario
            WHERE inventario.sucursal.id = :sucursalId
              AND inventario.stock < inventario.umbralReposicion
            """)
    List<InventarioSucursal> buscarBajoUmbralPorSucursal(@Param("sucursalId") Long sucursalId);

    /*
     * Bloquea el inventario durante la generación o recepción
     * de pedidos. Debe ejecutarse dentro de una transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT inventario
            FROM InventarioSucursal inventario
            WHERE inventario.id = :id
            """)
    Optional<InventarioSucursal> buscarPorIdParaActualizar(@Param("id") Long id);

    /*
     * Busca y bloquea las existencias del producto en una sede.
     * Se utiliza dentro de la transacción de venta.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT inventario
            FROM InventarioSucursal inventario
            WHERE inventario.sucursal.id = :sucursalId
              AND inventario.producto.id = :productoId
            """)
    Optional<InventarioSucursal> buscarParaVenta(
            @Param("sucursalId") Long sucursalId, @Param("productoId") Long productoId);
}
