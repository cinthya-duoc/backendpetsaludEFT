package com.petsalud.backendpetsalud.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "mascotas")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(
        description =
                "Datos de una mascota. El propietario se indica "
                        + "en la ruta de registro; las relaciones internas "
                        + "no se incluyen en el JSON.")
// Define el nombre usado para las mascotas dentro de _embedded.
@Relation(itemRelation = "mascota", collectionRelation = "mascotas")
public class Mascota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(
            description = "Identificador generado por la base de datos",
            example = "2",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Long id;

    @NotBlank
    @Size(min = 1, max = 50)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    @Schema(
            description =
                    "Nombre obligatorio, máximo 50 caracteres, "
                            + "sujeto al patrón de nombres permitido",
            example = "Luna",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String nombre;

    @NotBlank
    @Size(min = 1, max = 30)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    @Schema(
            description =
                    "Especie obligatoria, máximo 30 caracteres, "
                            + "sujeta al patrón de nombres permitido",
            example = "Canino",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String especie;

    @Size(max = 50)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    @Schema(
            description =
                    "Raza opcional, máximo 50 caracteres. "
                            + "Si se informa, debe cumplir el patrón de nombres",
            example = "Mestizo")
    private String raza;

    @PastOrPresent(message = "La fecha de nacimiento no puede ser futura")
    @Schema(
            description = "Fecha de nacimiento opcional, " + "igual o anterior al día actual",
            type = "string",
            format = "date",
            example = "2020-05-10")
    private LocalDate fechaNacimiento;

    @Pattern(regexp = "^(Macho|Hembra)$", message = "Debe ser Macho o Hembra")
    @Schema(
            description = "Sexo opcional. Distingue mayúsculas y minúsculas",
            example = "Hembra",
            allowableValues = {"Macho", "Hembra"})
    private String sexo;

    // Conservamos las relaciones JPA, excluidas del JSON.
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "usuario_id")
    @Schema(hidden = true)
    private Usuario propietario;

    @JsonIgnore
    @OneToMany(mappedBy = "mascota", cascade = CascadeType.ALL)
    @Schema(hidden = true)
    private List<Cita> citas;

    @JsonIgnore
    @OneToMany(mappedBy = "mascota", cascade = CascadeType.ALL)
    @Schema(hidden = true)
    private List<ExpedienteMedico> expedientesMedicos;
}
