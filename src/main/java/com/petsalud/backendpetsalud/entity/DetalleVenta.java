package com.petsalud.backendpetsalud.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Registra un producto vendido, su cantidad y los importes aplicados.
 *
 * <p>El precio unitario se copia desde el catálogo al realizar la venta. Un cambio posterior en
 * Producto.precio no modifica este registro.
 */
@Entity
@Table(
        name = "detalles_venta",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_detalle_venta_producto",
                    columnNames = {"venta_id", "producto_id"})
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DetalleVenta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * La venta contiene sus detalles.
     * Ocultamos la referencia inversa en JSON para evitar:
     * venta → detalles → venta → detalles...
     */
    @NotNull(message = "La venta es obligatoria")
    @ManyToOne(optional = false)
    @JoinColumn(name = "venta_id", nullable = false)
    @JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private Venta venta;

    @NotNull(message = "El producto es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @NotNull(message = "La cantidad es obligatoria")
    @Min(value = 1, message = "La cantidad debe ser al menos 1")
    @Max(value = 100000, message = "La cantidad no puede superar 100000")
    @Column(nullable = false)
    private Integer cantidad;

    // Precio del catálogo en el momento de la operación.
    @NotNull(message = "El precio unitario es obligatorio")
    @DecimalMin(value = "0.0", inclusive = false, message = "El precio unitario debe ser positivo")
    @Digits(integer = 7, fraction = 2)
    @Column(name = "precio_unitario", nullable = false, precision = 9, scale = 2)
    private BigDecimal precioUnitario;

    /*
     * El servicio calculará precioUnitario × cantidad.
     * Su tamaño permite los máximos definidos para ambos campos.
     */
    @NotNull(message = "El subtotal es obligatorio")
    @DecimalMin(value = "0.0", inclusive = false, message = "El subtotal debe ser positivo")
    @Digits(integer = 12, fraction = 2)
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;
}
