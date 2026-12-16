package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Gestiona las sucursales y valida sus datos antes de guardarlos. */
@Service
@Transactional(readOnly = true)
public class SucursalServiceImpl implements SucursalService {

    private final SucursalRepository sucursalRepository;
    private final Validator validator;

    /*
     * Spring proporciona estas dependencias mediante el constructor.
     * Así también podremos sustituirlas al preparar las pruebas.
     */
    public SucursalServiceImpl(SucursalRepository sucursalRepository, Validator validator) {
        this.sucursalRepository = sucursalRepository;
        this.validator = validator;
    }

    @Override
    @Transactional
    public Sucursal crearSucursal(Sucursal sucursal) {

        if (sucursal == null) {
            throw new IllegalArgumentException("Los datos de la sucursal son obligatorios");
        }

        /*
         * Una creación no debe recibir un ID existente.
         * Esto evita que save interprete la operación como actualización.
         */
        if (sucursal.getId() != null) {
            throw new IllegalArgumentException("No se debe indicar un ID al crear una sucursal");
        }

        /*
         * Ejecuta las restricciones declaradas en la entidad:
         * @NotBlank, @Size y @Pattern.
         *
         * Esta validación también funciona cuando otro servicio llama
         * directamente al método, sin pasar por un controlador HTTP.
         */
        var errores = validator.validate(sucursal);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(this::describirError)
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }

        return sucursalRepository.save(sucursal);
    }

    @Override
    public Optional<Sucursal> obtenerSucursalPorId(Long id) {
        validarIdentificador(id);

        /*
         * Si no existe, devuelve Optional.empty().
         * El controlador traducirá ese resultado a HTTP 404.
         */
        return sucursalRepository.findById(id);
    }

    @Override
    public List<Sucursal> listarSucursales() {
        // Una lista vacía es un resultado válido.
        return sucursalRepository.findAll();
    }

    private void validarIdentificador(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador de sucursal debe ser positivo");
        }
    }

    private String describirError(ConstraintViolation<Sucursal> error) {
        return error.getPropertyPath() + ": " + error.getMessage();
    }
}
