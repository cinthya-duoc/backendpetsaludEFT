package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Guarda y consulta las reglas de reposición.
 *
 * <p>Spring genera las consultas a partir de los nombres de los métodos.
 */
@Repository
public interface ConfiguracionReposicionRepository
        extends JpaRepository<ConfiguracionReposicion, Long> {

    // Busca la configuración por el ID interno del inventario.
    Optional<ConfiguracionReposicion> findByInventario_Id(Long inventarioId);

    // Comprueba si ese inventario ya tiene una configuración.
    boolean existsByInventario_Id(Long inventarioId);

    // Recorre configuración → inventario → sucursal → ID.
    List<ConfiguracionReposicion> findByInventario_Sucursal_Id(Long sucursalId);

    /*
     * Selecciona los inventarios que tienen configuración
     * y cuyo stock está por debajo del umbral.
     *
     * Devuelve solo identificadores para que cada inventario
     * se procese después en su propia transacción.
     */
    @Query(
            """
            SELECT configuracion.inventario.id
            FROM ConfiguracionReposicion configuracion
            WHERE configuracion.inventario.stock
                < configuracion.inventario.umbralReposicion
            ORDER BY configuracion.inventario.id
            """)
    List<Long> buscarInventariosQueRequierenReposicion();
}
