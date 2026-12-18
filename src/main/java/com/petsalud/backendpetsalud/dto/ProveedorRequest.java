package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos recibidos para registrar un proveedor.
 *
 * <p>No permite indicar el ID: lo genera la base de datos.
 */
@Schema(description = "Datos de contacto de un proveedor")
public record ProveedorRequest(
        @NotBlank(message = "El nombre del proveedor es obligatorio")
                @Size(max = 150, message = "El nombre admite hasta 150 caracteres")
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El nombre contiene caracteres no permitidos")
                @Schema(
                        example = "Distribuidora Central",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String nombre,
        @NotBlank(message = "El email del proveedor es obligatorio")
                @Email(message = "El email debe tener un formato válido")
                @Size(max = 150, message = "El email admite hasta 150 caracteres")
                @Schema(example = "ventas@ejemplo.cl", requiredMode = Schema.RequiredMode.REQUIRED)
                String email,
        @NotBlank(message = "El teléfono del proveedor es obligatorio")
                @Pattern(
                        regexp = "^\\+?[0-9]{9,15}$",
                        message =
                                "El teléfono debe contener entre 9 y 15 dígitos "
                                        + "y puede comenzar con +")
                @Schema(example = "+56912345678", requiredMode = Schema.RequiredMode.REQUIRED)
                String telefono) {

    // Copia exclusivamente los campos permitidos para la creación.
    public Proveedor toEntity() {
        return Proveedor.builder().nombre(nombre).email(email).telefono(telefono).build();
    }
}
