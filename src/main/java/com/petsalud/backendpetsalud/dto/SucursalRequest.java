package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos que recibe la API para crear una sucursal.
 *
 * <p>No incluye ID: lo genera la base de datos. Las validaciones se ejecutarán al recibir el body
 * con @Valid.
 */
@Schema(description = "Datos necesarios para registrar una sede de PetSalud")
public record SucursalRequest(
        @NotBlank(message = "El nombre de la sucursal es obligatorio")
                @Size(max = 100, message = "El nombre admite hasta 100 caracteres")
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El nombre contiene caracteres no permitidos")
                @Schema(
                        description = "Nombre de la sede",
                        example = "PetSalud Santiago",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String nombre,
        @NotBlank(message = "La dirección es obligatoria")
                @Size(max = 200, message = "La dirección admite hasta 200 caracteres")
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "La dirección contiene caracteres no permitidos")
                @Schema(
                        description = "Dirección física de la sede",
                        example = "Avenida Central 123",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String direccion,
        @NotBlank(message = "La ciudad es obligatoria")
                @Size(max = 100, message = "La ciudad admite hasta 100 caracteres")
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "La ciudad contiene caracteres no permitidos")
                @Schema(
                        description = "Ciudad donde funciona la sede",
                        example = "Santiago",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String ciudad) {

    /** Convierte la entrada en una entidad nueva. Solo copia los campos permitidos. */
    public Sucursal toEntity() {
        return Sucursal.builder().nombre(nombre).direccion(direccion).ciudad(ciudad).build();
    }
}
