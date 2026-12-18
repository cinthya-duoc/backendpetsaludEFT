package com.petsalud.backendpetsalud.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDateTime;

/**
 * Registra una solicitud de abastecimiento para un inventario.
 *
 * <p>El proveedor y la cantidad se guardan en el pedido para conservar lo solicitado, aunque
 * posteriormente cambie la configuración.
 *
 * <p>Registrar este pedido no implica enviar un correo ni comunicarse con un sistema externo del
 * proveedor.
 */
@Entity
@Table(name = "pedidos_reposicion")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "pedido", collectionRelation = "pedidos")
public class PedidoReposicion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * Identifica el producto y la sucursal que necesitan reposición.
     *
     * Un inventario puede tener varios pedidos históricos.
     * El servicio impedirá generar varios pendientes simultáneos.
     */
    @NotNull(message = "El inventario es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "inventario_id", nullable = false)
    private InventarioSucursal inventario;

    /*
     * Proveedor elegido cuando se generó el pedido.
     * No se recalcula al consultar una configuración posterior.
     */
    @NotNull(message = "El proveedor es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    // Unidades solicitadas; solo aumentarán el stock al recibirlas.
    @NotNull(message = "La cantidad solicitada es obligatoria")
    @Min(value = 1, message = "La cantidad solicitada debe ser al menos 1")
    @Max(value = 100000, message = "La cantidad solicitada no puede superar 100000")
    @Column(name = "cantidad_solicitada", nullable = false)
    private Integer cantidadSolicitada;

    /*
     * Se almacena el nombre del estado, no su posición numérica.
     * El servicio asignará PENDIENTE al generar el pedido.
     */
    @NotNull(message = "El estado del pedido es obligatorio")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPedidoReposicion estado;

    // El servicio asignará la fecha al generar el pedido.
    @NotNull(message = "La fecha de creación es obligatoria")
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    /*
     * Permanece nula mientras no se reciban las unidades.
     * Se asignará al confirmar la recepción.
     */
    @Column(name = "fecha_recepcion")
    private LocalDateTime fechaRecepcion;

    /*
     * Hibernate detecta actualizaciones concurrentes del pedido.
     * El servicio también controlará las transiciones de estado
     * para que una recepción no incremente el stock dos veces.
     */
    @Version private Long version;
}
