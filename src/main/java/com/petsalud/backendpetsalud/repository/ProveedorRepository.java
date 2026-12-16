package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Proveedor;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Consulta y guarda proveedores.
 *
 * <p>JpaRepository proporciona guardar, listar y buscar por ID. Los métodos adicionales permiten
 * comprobar el email.
 */
@Repository
public interface ProveedorRepository extends JpaRepository<Proveedor, Long> {

    /*
     * Busca el contacto sin distinguir mayúsculas de minúsculas.
     * Por ejemplo, Ventas@Ejemplo.cl y ventas@ejemplo.cl
     * se consideran el mismo email en esta búsqueda.
     */
    Optional<Proveedor> findByEmailIgnoreCase(String email);

    // Ayuda a detectar duplicados antes de intentar guardarlos.
    boolean existsByEmailIgnoreCase(String email);
}
