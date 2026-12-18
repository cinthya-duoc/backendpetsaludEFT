package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Proveedor;

import java.util.List;
import java.util.Optional;

/** Operaciones disponibles para gestionar proveedores. */
public interface ProveedorService {

    Proveedor registrarProveedor(Proveedor proveedor);

    Optional<Proveedor> obtenerProveedorPorId(Long id);

    List<Proveedor> listarProveedores();
}
