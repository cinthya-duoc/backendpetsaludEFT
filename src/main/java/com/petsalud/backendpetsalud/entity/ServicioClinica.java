package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;

/**
 * Catálogo de servicios disponibles en la clínica. El precio actual no modifica los importes de
 * atenciones anteriores.
 */
@Entity
@Table(name = "servicios_clinica")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "servicio", collectionRelation = "servicios")
public class ServicioClinica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "El nombre del servicio es obligatorio")
    @Size(max = 100)
    @Pattern(regexp = Patrones.TEXTO_SEGURO)
    @Column(nullable = false, length = 100, unique = true)
    private String nombre;

    @Size(max = 500)
    @Pattern(regexp = Patrones.TEXTO_SEGURO)
    @Column(length = 500)
    private String descripcion;

    @NotNull(message = "El precio es obligatorio")
    @DecimalMin(value = "0.0", inclusive = false, message = "El precio debe ser positivo")
    @Digits(integer = 7, fraction = 2)
    @Column(nullable = false, precision = 9, scale = 2)
    private BigDecimal precio;

    /*
     * Desactivar conserva el historial de atenciones.
     * El servicio de negocio rechazará nuevas atenciones
     * que utilicen un servicio inactivo.
     */
    @NotNull
    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;
}
