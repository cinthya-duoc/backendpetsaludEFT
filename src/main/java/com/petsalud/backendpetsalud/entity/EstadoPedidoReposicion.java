package com.petsalud.backendpetsalud.entity;

/** Estados permitidos para un pedido de reposición. */
public enum EstadoPedidoReposicion {

    // El pedido está registrado, pero sus unidades aún no ingresan al stock.
    PENDIENTE,

    // Las unidades fueron recibidas e incorporadas al inventario.
    RECIBIDO,

    // El pedido se cerró sin incorporar unidades al inventario.
    CANCELADO
}
