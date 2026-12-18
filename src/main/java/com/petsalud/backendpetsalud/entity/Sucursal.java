package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

/**
 * Representa una sede física de PetSalud.
 *
 * <p>Cada sucursal tendrá su propio inventario, que vincularemos posteriormente mediante la entidad
 * InventarioSucursal.
 */
@Entity
@Table(name = "sucursales")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
// Nombre de los recursos dentro de las respuestas HAL.
@Relation(itemRelation = "sucursal", collectionRelation = "sucursales")
public class Sucursal {

    // MySQL genera el identificador al guardar la sucursal.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nombre con el que se identifica la sede.
    @NotBlank(message = "El nombre de la sucursal es obligatorio")
    @Size(max = 100, message = "El nombre admite hasta 100 caracteres")
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El nombre contiene caracteres no permitidos")
    @Column(nullable = false, length = 100)
    private String nombre;

    // Ubicación física de la sucursal.
    @NotBlank(message = "La dirección es obligatoria")
    @Size(max = 200, message = "La dirección admite hasta 200 caracteres")
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "La dirección contiene caracteres no permitidos")
    @Column(nullable = false, length = 200)
    private String direccion;

    // Ciudad donde funciona la sede.
    @NotBlank(message = "La ciudad es obligatoria")
    @Size(max = 100, message = "La ciudad admite hasta 100 caracteres")
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "La ciudad contiene caracteres no permitidos")
    @Column(nullable = false, length = 100)
    private String ciudad;
}
