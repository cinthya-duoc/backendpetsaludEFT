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
 * Define cómo reponer un producto en una sucursal.
 *
 * <p>El inventario identifica la combinación de sede y producto. Esta configuración indica quién lo
 * abastece y cuánto pedir.
 *
 * <p>Guardar la configuración no significa crear ni recibir un pedido.
 */
@Entity
@Table(name = "configuraciones_reposicion")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "configuracion", collectionRelation = "configuraciones")
public class ConfiguracionReposicion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * Cada inventario puede tener una sola configuración.
     *
     * unique impide registrar dos configuraciones para la misma
     * combinación de sucursal y producto.
     */
    @NotNull(message = "El inventario es obligatorio")
    @OneToOne(optional = false)
    @JoinColumn(name = "inventario_id", nullable = false, unique = true)
    private InventarioSucursal inventario;

    /*
     * Un proveedor puede abastecer varios inventarios.
     * Distintas sucursales pueden elegir proveedores diferentes.
     */
    @NotNull(message = "El proveedor es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    /*
     * Cantidad fija que tendrá cada pedido automático.
     * No es el stock actual ni el umbral del inventario.
     */
    @NotNull(message = "La cantidad de reposición es obligatoria")
    @Min(value = 1, message = "La cantidad de reposición debe ser al menos 1")
    @Max(value = 100000, message = "La cantidad de reposición no puede superar 100000")
    @Column(name = "cantidad_reposicion", nullable = false)
    private Integer cantidadReposicion;
}
