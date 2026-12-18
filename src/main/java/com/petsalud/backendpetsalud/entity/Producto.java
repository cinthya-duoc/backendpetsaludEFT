package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;

@Relation(itemRelation = "producto", collectionRelation = "productos")
@Entity
@Table(name = "productos")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(min = 2, max = 100)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "Contiene caracteres no permitidos")
    private String nombre;

    @Size(max = 500)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "Contiene caracteres no permitidos")
    private String descripcion;

    @NotNull
    @DecimalMin(value = "0.0", inclusive = false, message = "El precio debe ser mayor a 0")
    @DecimalMax(value = "9999999.99", message = "Precio fuera de rango")
    @Digits(integer = 7, fraction = 2)
    private BigDecimal precio;

    @NotNull
    @Min(value = 0, message = "El stock no puede ser negativo")
    @Max(value = 100000, message = "Stock fuera de rango")
    /*
     * Columna histórica del modelo anterior, conservada para no perder datos.
     * Las existencias vigentes pertenecen a InventarioSucursal.
     * No se recibe ni se publica mediante JSON.
     */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Schema(hidden = true)
    @Builder.Default
    private Integer stock = 0;

    @NotBlank
    @Size(max = 50)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    private String categoria;
}
