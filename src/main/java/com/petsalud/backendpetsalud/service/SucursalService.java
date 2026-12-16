package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Sucursal;

import java.util.List;
import java.util.Optional;

/** Operaciones disponibles para gestionar las sedes de PetSalud. */
public interface SucursalService {

    Sucursal crearSucursal(Sucursal sucursal);

    Optional<Sucursal> obtenerSucursalPorId(Long id);

    List<Sucursal> listarSucursales();
}
