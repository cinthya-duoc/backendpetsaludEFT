package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDateTime;

@Entity
@Table(name = "recompensas")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
// Nombre estable de las recompensas dentro de las colecciones HAL.
@Relation(itemRelation = "recompensa", collectionRelation = "recompensas")
public class Recompensa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    // El saldo puede agotarse mediante un canje; la asignación usa un DTO con mínimo 1.
    @Min(value = 0, message = "El saldo no puede ser negativo")
    @Max(value = 10000, message = "Máximo 10000 puntos")
    private Integer puntos;

    @Size(max = 200)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "Contiene caracteres no permitidos")
    private String descripcion;

    private LocalDateTime fecha;

    // Relaciones
    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /*
     * Venta que originó los puntos.
     *
     * Es opcional para conservar las recompensas antiguas y manuales.
     * unique = true impide dos recompensas asociadas a la misma venta.
     *
     * No usamos cascada: guardar o eliminar una recompensa
     * no debe guardar ni eliminar la venta.
     */
    @OneToOne
    @JoinColumn(name = "venta_id", unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private Venta venta;

    /*
     * Atención que originó los puntos.
     *
     * Es opcional para conservar recompensas manuales y por ventas.
     * La relación única impide dos recompensas asociadas a la misma atención.
     *
     * No usamos cascada: eliminar una recompensa no elimina la atención.
     */
    @OneToOne
    @JoinColumn(name = "servicio_realizado_id", unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private ServicioRealizado servicioRealizado;
}
