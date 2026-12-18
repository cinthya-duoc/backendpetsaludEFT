package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.Venta;

/** Registro de ventas que descuentan inventario por sucursal. */
public interface VentaSucursalService {

    Venta realizarVenta(VentaRequest solicitud);
}
