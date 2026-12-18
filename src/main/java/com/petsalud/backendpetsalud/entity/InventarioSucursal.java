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

/**
 * Guarda las existencias de un producto en una sucursal.
 *
 * <p>Un mismo producto puede tener un registro por cada sucursal, con stock y umbral de reposición
 * diferentes.
 */
@Entity
@Table(
        name = "inventarios_sucursal",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_inventario_sucursal_producto",
                    columnNames = {"sucursal_id", "producto_id"})
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
// Nombre estable de los registros en las colecciones HAL.
@Relation(itemRelation = "inventario", collectionRelation = "inventarios")
public class InventarioSucursal {

    // Identificador propio del registro de inventario.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Sede a la que pertenecen estas existencias.
    @NotNull(message = "La sucursal es obligatoria")
    @ManyToOne(optional = false)
    @JoinColumn(name = "sucursal_id", nullable = false)
    private Sucursal sucursal;

    // Producto cuyas existencias se controlan en esta sede.
    @NotNull(message = "El producto es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    // Cantidad disponible. Se permite cero, pero nunca negativos.
    @NotNull(message = "El stock es obligatorio")
    @Min(value = 0, message = "El stock no puede ser negativo")
    @Max(value = 100000, message = "El stock no puede superar 100000")
    @Column(nullable = false)
    private Integer stock;

    /*
     * Nivel que activa la reposición cuando el stock queda por debajo.
     * Ejemplo: umbral 5 y stock 4 requieren reposición.
     * La generación del pedido se implementará en el servicio.
     */
    @NotNull(message = "El umbral de reposición es obligatorio")
    @Min(value = 0, message = "El umbral no puede ser negativo")
    @Max(value = 100000, message = "El umbral no puede superar 100000")
    @Column(name = "umbral_reposicion", nullable = false)
    private Integer umbralReposicion;

    /*
     * Hibernate administra esta versión para detectar modificaciones
     * simultáneas del mismo inventario.
     *
     * Al integrar las ventas, manejaremos el conflicto para evitar
     * que dos operaciones sobrescriban sus cambios silenciosamente.
     */
    @Version private Long version;
}
