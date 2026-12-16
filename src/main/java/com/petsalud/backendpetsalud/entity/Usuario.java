package com.petsalud.backendpetsalud.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Datos de la cuenta y relaciones del usuario con los recursos de PetSalud. Las restricciones de
 * los campos se comprueban al recibir un registro con @Valid.
 */
@Entity
@Table(name = "usuarios")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Usuario {

    /**
     * Identifica la validación de una cuenta con su rol ya asignado. Durante el registro público,
     * el servicio asigna CLIENTE.
     */
    public interface CuentaCompleta {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    @NotBlank(message = "El email es obligatorio")
    @Email(message = "Formato de email inválido")
    @Size(max = 100)
    private String email;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(nullable = false)
    @NotBlank(message = "La contraseña es obligatoria")
    @Pattern(
            regexp = Patrones.PASSWORD,
            message = "Debe tener 8 a 72 caracteres, con letras y números, sin espacios")
    private String password;

    @NotBlank
    @Size(min = 2, max = 50)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    private String nombre;

    @NotBlank
    @Size(min = 2, max = 50)
    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
    private String apellido;

    @Pattern(regexp = Patrones.TELEFONO, message = "Teléfono inválido (8 a 12 dígitos)")
    private String telefono;

    // Una dirección vacía o compuesta solo por espacios también invalida el registro.
    @NotBlank(message = "La dirección es obligatoria")
    @Size(max = 150)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "Contiene caracteres no permitidos")
    private String direccion;

    // Una cuenta completa debe tener un rol definido.
    @NotNull(message = "El rol es obligatorio", groups = CuentaCompleta.class)
    @io.swagger.v3.oas.annotations.media.Schema(
            description = "Rol asignado por el servidor. El registro publico siempre crea CLIENTE",
            accessMode = io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Rol rol;

    // Relaciones
    @JsonIgnore
    @OneToMany(mappedBy = "propietario", cascade = CascadeType.ALL)
    private List<Mascota> mascotas;

    @JsonIgnore
    @OneToMany(mappedBy = "usuario", cascade = CascadeType.ALL)
    private List<Venta> ventas;

    @JsonIgnore
    @OneToMany(mappedBy = "usuario", cascade = CascadeType.ALL)
    private List<Recompensa> recompensas;

    @JsonIgnore
    @OneToMany(mappedBy = "usuario", cascade = CascadeType.ALL)
    private List<Notificacion> notificaciones;
}
