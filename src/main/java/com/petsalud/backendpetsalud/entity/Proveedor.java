package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

/**
 * Representa una empresa o persona que abastece productos.
 *
 * <p>Registrar un proveedor no envía pedidos ni correos. La generación de pedidos se implementará
 * en su propio servicio.
 */
@Entity
@Table(
        name = "proveedores",
        uniqueConstraints = {@UniqueConstraint(name = "uk_proveedor_email", columnNames = "email")})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "proveedor", collectionRelation = "proveedores")
public class Proveedor {

    // Identificador generado al guardar el proveedor.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "El nombre del proveedor es obligatorio")
    @Size(max = 150, message = "El nombre admite hasta 150 caracteres")
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El nombre contiene caracteres no permitidos")
    @Column(nullable = false, length = 150)
    private String nombre;

    /*
     * Contacto del proveedor.
     * Usaremos el email como dato único en nuestro registro.
     * El servicio lo normalizará antes de guardar.
     */
    @NotBlank(message = "El email del proveedor es obligatorio")
    @Email(message = "El email debe tener un formato válido")
    @Size(max = 150, message = "El email admite hasta 150 caracteres")
    @Column(nullable = false, length = 150)
    private String email;

    /*
     * Contacto telefónico obligatorio.
     * Admitimos entre 9 y 15 dígitos y un signo + inicial opcional.
     * Ejemplos: 912345678 o +56912345678.
     */
    @NotBlank(message = "El teléfono del proveedor es obligatorio")
    @Pattern(
            regexp = "^\\+?[0-9]{9,15}$",
            message = "El teléfono debe contener entre 9 y 15 dígitos " + "y puede comenzar con +")
    @Column(nullable = false, length = 16)
    private String telefono;
}
