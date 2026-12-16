package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.PedidoReposicion;

import java.util.List;
import java.util.Optional;

/** Operaciones del ciclo de vida de los pedidos de reposición. */
public interface PedidoReposicionService {

    Optional<PedidoReposicion> generarSiEsNecesario(Long inventarioId);

    PedidoReposicion recibirPedido(Long pedidoId);

    PedidoReposicion cancelarPedido(Long pedidoId);

    PedidoReposicion obtenerPedidoPorId(Long pedidoId);

    List<PedidoReposicion> listarPorSucursal(Long sucursalId);
}
