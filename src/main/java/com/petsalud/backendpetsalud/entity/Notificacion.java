package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "notificaciones")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 500)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "Contiene caracteres no permitidos")
    private String mensaje;

    @NotBlank(message = "El tipo es obligatorio")
    @Pattern(regexp = "^(Promoción|Adopción|Recordatorio|Evento)$", message = "Tipo inválido")
    private String tipo;

    private LocalDateTime fecha;

    private Boolean leida;

    // Relaciones
    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /*
     * Vacunación que originó el recordatorio automático.
     *
     * La relación es opcional: promociones, eventos y avisos manuales
     * no necesitan una vacunación.
     *
     * La restricción única impide guardar dos notificaciones
     * relacionadas con la misma vacunación.
     */
    @OneToOne
    @JoinColumn(name = "vacunacion_id", unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private RegistroVacunacion vacunacion;

    /*
     * Seguimiento que originó el recordatorio de control
     * o desparasitación.
     *
     * Es opcional para conservar avisos manuales y de vacunación.
     * La restricción única impide dos notificaciones asociadas
     * al mismo seguimiento.
     *
     * No usamos cascada: eliminar un aviso no elimina el seguimiento.
     */
    @OneToOne
    @JoinColumn(name = "seguimiento_id", unique = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private SeguimientoSalud seguimiento;
}
