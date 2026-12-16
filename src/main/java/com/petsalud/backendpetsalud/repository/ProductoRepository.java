package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Producto;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long> {
    Optional<Producto> findByNombre(String nombre);

    List<Producto> findByCategoria(String categoria);

    /*
     * Mantiene el nombre Java anterior, pero consulta el inventario vigente.
     * Un producto aparece una sola vez aunque varias sucursales estén bajas.
     */
    @org.springframework.data.jpa.repository.Query(
            """
            SELECT producto
            FROM Producto producto
            WHERE EXISTS (
                SELECT inventario.id
                FROM InventarioSucursal inventario
                WHERE inventario.producto = producto
                  AND inventario.stock < :cantidad
            )
            ORDER BY producto.id
            """)
    List<Producto> findByStockLessThan(
            @org.springframework.data.repository.query.Param("cantidad") Integer cantidad);
}
