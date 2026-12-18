package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.InventarioSucursal;

import java.util.List;

/** Operaciones para registrar y consultar existencias por sede. */
public interface InventarioSucursalService {

    InventarioSucursal registrarInventario(
            Long sucursalId, Long productoId, Integer stock, Integer umbralReposicion);

    InventarioSucursal obtenerInventario(Long sucursalId, Long productoId);

    List<InventarioSucursal> listarPorSucursal(Long sucursalId);

    List<InventarioSucursal> listarBajoUmbral(Long sucursalId);
}
