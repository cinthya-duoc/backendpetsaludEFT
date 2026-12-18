package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.repository.ProveedorRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Gestiona proveedores y valida los datos antes de guardarlos.
 *
 * <p>Normaliza el email para que su almacenamiento sea consistente.
 */
@Service
@Transactional(readOnly = true)
public class ProveedorServiceImpl implements ProveedorService {

    private final ProveedorRepository proveedorRepository;
    private final Validator validator;

    // Spring proporciona ambas dependencias mediante el constructor.
    public ProveedorServiceImpl(ProveedorRepository proveedorRepository, Validator validator) {
        this.proveedorRepository = proveedorRepository;
        this.validator = validator;
    }

    @Override
    @Transactional
    public Proveedor registrarProveedor(Proveedor proveedor) {

        if (proveedor == null) {
            throw new IllegalArgumentException("Los datos del proveedor son obligatorios");
        }

        /*
         * La creación no acepta un ID informado.
         * El identificador será generado por la base de datos.
         */
        if (proveedor.getId() != null) {
            throw new IllegalArgumentException(
                    "No se debe indicar un ID al registrar un proveedor");
        }

        /*
         * Construimos una entidad nueva para no modificar
         * el objeto recibido por quien llama al servicio.
         */
        Proveedor nuevoProveedor =
                Proveedor.builder()
                        .nombre(proveedor.getNombre())
                        .email(normalizarEmail(proveedor.getEmail()))
                        .telefono(proveedor.getTelefono())
                        .build();

        /*
         * Ejecutamos las restricciones de la entidad:
         * campos obligatorios, longitudes y formatos.
         *
         * La validación funciona aunque la llamada no provenga
         * de un controlador HTTP.
         */
        var errores = validator.validate(nuevoProveedor);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(this::describirError)
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }

        /*
         * Comprobamos el duplicado antes de guardar.
         * La restricción única de la tabla también impide
         * guardar dos registros con el mismo email normalizado.
         */
        boolean emailRegistrado =
                proveedorRepository.existsByEmailIgnoreCase(nuevoProveedor.getEmail());

        if (emailRegistrado) {
            throw new IllegalArgumentException("Ya existe un proveedor con ese email");
        }

        return proveedorRepository.save(nuevoProveedor);
    }

    @Override
    public Optional<Proveedor> obtenerProveedorPorId(Long id) {
        validarIdentificador(id);

        /*
         * Si no existe, devolvemos Optional.empty().
         * El controlador lo traducirá a HTTP 404.
         */
        return proveedorRepository.findById(id);
    }

    @Override
    public List<Proveedor> listarProveedores() {
        // No tener proveedores registrados produce una lista vacía.
        return proveedorRepository.findAll();
    }

    private String normalizarEmail(String email) {
        /*
         * Dejamos null para que @NotBlank detecte su ausencia.
         *
         * strip elimina espacios de los extremos.
         * Locale.ROOT evita depender del idioma del equipo
         * al convertir a minúsculas.
         */
        if (email == null) {
            return null;
        }

        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void validarIdentificador(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador de proveedor debe ser positivo");
        }
    }

    private String describirError(ConstraintViolation<Proveedor> error) {
        return error.getPropertyPath() + ": " + error.getMessage();
    }
}
