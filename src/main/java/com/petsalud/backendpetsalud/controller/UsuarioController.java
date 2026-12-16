package com.petsalud.backendpetsalud.controller;

import com.petsalud.backendpetsalud.dto.ActualizarUsuarioRequest;
import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.service.UsuarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Endpoints de usuarios: registro público, consulta y actualización; listar y eliminar solo para
 * ADMIN.
 */
@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Usuarios", description = "Registro y perfiles con permisos por rol y propiedad")
public class UsuarioController {

    @Autowired private UsuarioService usuarioService;

    /**
     * Registro público. @Valid revisa nombre, email, clave, etc. antes de entrar (si fallan: 400).
     * El servicio fuerza el rol CLIENTE y cifra la clave.
     */
    @Operation(
            summary = "Registrar una cuenta CLIENTE",
            description =
                    "Registro público. Valida el perfil, cifra la contraseña y fuerza CLIENTE. La"
                            + " contraseña no se devuelve.")
    @ApiResponse(
            responseCode = "200",
            description = "Cuenta registrada; este contrato conserva JSON convencional",
            useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "400",
            description = "Campos obligatorios, formato o cuerpo JSON inválidos",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "409",
            description = "Ya existe una cuenta con el correo indicado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/registro")
    public ResponseEntity<Usuario> registrarUsuario(@Valid @RequestBody Usuario usuario) {
        Usuario nuevoUsuario = usuarioService.registrarUsuario(usuario);
        return ResponseEntity.ok(nuevoUsuario);
    }

    /**
     * Devuelve un usuario por su id (404 si no existe). La contraseña nunca viaja en la respuesta.
     */
    @PreAuthorize(
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esUsuario(#id, authentication)")
    @Operation(
            summary = "Consultar un perfil",
            description =
                    "CLIENTE consulta su ID; VETERINARIO y ADMIN pueden consultar otros perfiles."
                            + " Contraseña excluida del JSON.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponse(
            responseCode = "200",
            description = "Perfil encontrado",
            useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "404",
            description = "Perfil no encontrado; sin cuerpo",
            content = @Content)
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "El rol o la propiedad del recurso no permiten esta operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Identificador o datos de solicitud inválidos",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping("/{id}")
    public ResponseEntity<Usuario> obtenerUsuarioPorId(
            @Parameter(description = "Identificador de la cuenta de usuario", example = "3")
                    @PathVariable
                    Long id) {
        return usuarioService
                .obtenerUsuarioPorId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Recibe el DTO (solo campos editables) en vez de la entidad completa
    /**
     * Actualiza solo nombre, apellido, teléfono y dirección. Usa un DTO para que nadie cambie su
     * rol, email o clave por esta vía (evita la "asignación masiva").
     */
    // Para editar: solo ADMIN o el mismo usuario (un VETERINARIO no edita perfiles ajenos)
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esUsuario(#id, authentication)")
    @Operation(
            summary = "Actualizar los datos editables de un perfil",
            description =
                    "Titular o ADMIN. Solo nombre, apellido, teléfono y dirección; no modifica rol,"
                            + " email ni contraseña.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponse(
            responseCode = "200",
            description = "Perfil actualizado",
            useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "El rol o la propiedad del recurso no permiten esta operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Identificador o datos de solicitud inválidos",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @PutMapping("/{id}")
    public ResponseEntity<Usuario> actualizarUsuario(
            @Parameter(description = "Identificador de la cuenta de usuario", example = "3")
                    @PathVariable
                    Long id,
            @Valid @RequestBody ActualizarUsuarioRequest request) {
        // Se copian SOLO los campos permitidos. Si el JSON trae "rol" o "email", se ignoran.
        Usuario datos =
                Usuario.builder()
                        .nombre(request.getNombre())
                        .apellido(request.getApellido())
                        .telefono(request.getTelefono())
                        .direccion(request.getDireccion())
                        .build();
        Usuario usuarioActualizado = usuarioService.actualizarUsuario(id, datos);
        return ResponseEntity.ok(usuarioActualizado);
    }

    /** Elimina un usuario. Solo ADMIN: @PreAuthorize revisa el rol antes de ejecutar el método. */
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(
            summary = "Eliminar un usuario",
            description =
                    "Exclusivo de ADMIN. La eliminación está sujeta a las relaciones de la base; no"
                            + " usar para borrar cuentas con operaciones clínicas o comerciales.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponse(
            responseCode = "204",
            description = "Usuario eliminado; sin cuerpo",
            content = @Content)
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "El rol o la propiedad del recurso no permiten esta operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Identificador o datos de solicitud inválidos",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarUsuario(
            @Parameter(description = "Identificador de la cuenta de usuario", example = "3")
                    @PathVariable
                    Long id) {
        usuarioService.eliminarUsuario(id);
        return ResponseEntity.noContent().build();
    }

    /** Lista todos los usuarios. Solo ADMIN. */
    @PreAuthorize("hasAuthority('ADMIN')")
    @Operation(
            summary = "Listar usuarios",
            description = "Exclusivo de ADMIN. Devuelve JSON convencional sin contraseñas.")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponse(
            responseCode = "200",
            description = "Lista de perfiles",
            useReturnTypeSchema = true)
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "403",
            description = "El rol o la propiedad del recurso no permiten esta operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
    @GetMapping
    public ResponseEntity<List<Usuario>> listarUsuarios() {
        List<Usuario> usuarios = usuarioService.listarUsuarios();
        return ResponseEntity.ok(usuarios);
    }
}
