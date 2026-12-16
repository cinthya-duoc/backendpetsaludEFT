package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Sucursal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Acceso a los datos de las sucursales.
 *
 * <p>JpaRepository proporciona operaciones como guardar, buscar por ID, listar y eliminar, sin
 * escribir su implementación manualmente.
 */
@Repository
public interface SucursalRepository extends JpaRepository<Sucursal, Long> {}
