package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;

import java.util.List;

/** Operaciones para definir cómo se repone cada inventario. */
public interface ConfiguracionReposicionService {

    ConfiguracionReposicion registrarConfiguracion(
            Long inventarioId, Long proveedorId, Integer cantidadReposicion);

    ConfiguracionReposicion obtenerPorInventario(Long inventarioId);

    List<ConfiguracionReposicion> listarPorSucursal(Long sucursalId);
}
