package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Programa un control médico o una desparasitación.
 *
 * <p>No representa una atención realizada ni reserva una cita. Su finalidad es permitir
 * recordatorios para el propietario.
 */
@Entity
@Table(name = "seguimientos_salud")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "seguimiento", collectionRelation = "seguimientos")
public class SeguimientoSalud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * El expediente identifica la mascota y al veterinario.
     * No usamos cascada para evitar modificar el historial
     * al guardar o eliminar una programación.
     */
    @NotNull(message = "El expediente es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "expediente_id", nullable = false)
    private ExpedienteMedico expediente;

    @NotNull(message = "El tipo de seguimiento es obligatorio")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoSeguimientoSalud tipo;

    /*
     * La validación de que la fecha no sea pasada se realizará
     * al registrar, en el servicio y en el DTO.
     *
     * No ponemos @FutureOrPresent en la entidad:
     * un seguimiento guardado puede quedar vencido con el tiempo.
     */
    @NotNull(message = "La fecha programada es obligatoria")
    @Column(name = "fecha_programada", nullable = false)
    private LocalDate fechaProgramada;

    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 500)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El motivo contiene caracteres no permitidos")
    @Column(nullable = false, length = 500)
    private String motivo;

    // El servicio asignará el momento de creación.
    @NotNull
    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;
}
