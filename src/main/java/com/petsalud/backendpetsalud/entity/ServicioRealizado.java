package com.petsalud.backendpetsalud.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Registra un servicio efectivamente realizado en una cita. El servicio de negocio exigirá que la
 * cita esté completada y que su fecha no sea futura.
 */
@Entity
@Table(
        name = "servicios_realizados",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_servicio_realizado_cita_servicio",
                        columnNames = {"cita_id", "servicio_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "servicio-realizado", collectionRelation = "servicios-realizados")
public class ServicioRealizado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Conserva la relación con mascota y veterinario mediante la cita.
    @NotNull
    @ManyToOne(optional = false)
    @JoinColumn(name = "cita_id", nullable = false)
    private Cita cita;

    // No utiliza cascada: registrar una atención no modifica el catálogo.
    @NotNull
    @ManyToOne(optional = false)
    @JoinColumn(name = "servicio_id", nullable = false)
    private ServicioClinica servicio;

    /*
     * Titular de la operación al registrarla.
     * El servidor lo obtiene del propietario de la mascota.
     * Permite conservarlo aunque posteriormente cambie la propiedad.
     */
    @NotNull
    @ManyToOne(optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    // Copia del precio aplicado: no depende de cambios posteriores.
    @NotNull
    @DecimalMin(value = "0.0", inclusive = false)
    @Digits(integer = 7, fraction = 2)
    @Column(name = "importe_aplicado", nullable = false, precision = 9, scale = 2)
    private BigDecimal importeAplicado;

    /*
     * Momento de la atención, obtenido de la cita.
     * Se utilizará para agrupar la demanda por período.
     */
    @NotNull
    @Column(name = "fecha_atencion", nullable = false)
    private LocalDateTime fechaAtencion;

    // Momento en que el servidor registra la operación.
    @NotNull
    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;
}
