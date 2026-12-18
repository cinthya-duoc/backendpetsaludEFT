package com.petsalud.backendpetsalud.entity;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDateTime;

@Entity
@Table(name = "citas")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
// Describe el modelo que reutilizan las respuestas de los endpoints.
@Schema(
        description =
                "Cita veterinaria asociada a una mascota " + "y a un usuario con rol VETERINARIO.")
// Define el nombre de los recursos dentro de las colecciones HAL.
@Relation(itemRelation = "cita", collectionRelation = "citas")
public class Cita {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(
            description = "Identificador generado por la base de datos",
            example = "10",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Long id;

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            description = "Fecha y hora local de la atención, sin zona horaria",
            example = "2027-01-20T10:00:00")
    private LocalDateTime fechaHora;

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            description = "Estado de la cita. Al agendar se asigna Agendada",
            example = "Agendada",
            allowableValues = {"Agendada", "Cancelada", "Completada"})
    private String estado;

    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            minLength = 1,
            maxLength = 200,
            description =
                    "Motivo de la atención. Al agendar se exige "
                            + "texto no vacío, máximo 200 caracteres "
                            + "y cumplimiento del patrón de texto permitido",
            example = "Control general")
    private String motivo;

    // Conservamos la relación JPA con la mascota atendida.
    @ManyToOne
    @JoinColumn(name = "mascota_id")
    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            description = "Mascota que recibirá la atención")
    private Mascota mascota;

    // El servicio comprueba que la cuenta asignada sea VETERINARIO.
    @ManyToOne
    @JoinColumn(name = "veterinario_id")
    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            description = "Usuario con rol VETERINARIO asignado a la atención")
    private Usuario veterinario;
}
