package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ServicioClinica;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ServicioClinicaRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/** Gestiona el catálogo de servicios. No registra atenciones ni asigna puntos. */
@Service
@Transactional(readOnly = true)
public class ServicioClinicaService {

    private final ServicioClinicaRepository repositorio;
    private final Validator validator;

    public ServicioClinicaService(ServicioClinicaRepository repositorio, Validator validator) {
        this.repositorio = repositorio;
        this.validator = validator;
    }

    @Transactional
    public ServicioClinica registrar(ServicioClinica solicitud) {
        if (solicitud == null) {
            throw new IllegalArgumentException("Los datos del servicio son obligatorios");
        }

        if (solicitud.getId() != null) {
            throw new IllegalArgumentException("Un nuevo servicio no debe incluir identificador");
        }

        /*
         * Elimina espacios exteriores del nombre.
         * Los servicios nuevos siempre comienzan activos.
         */
        String nombre = solicitud.getNombre() == null ? null : solicitud.getNombre().strip();

        ServicioClinica registro =
                ServicioClinica.builder()
                        .nombre(nombre)
                        .descripcion(solicitud.getDescripcion())
                        .precio(solicitud.getPrecio())
                        .activo(true)
                        .build();

        validarRegistro(registro);

        if (repositorio.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("Ya existe un servicio con ese nombre");
        }

        /*
         * La columna única también protege frente a inserciones
         * simultáneas que superen la comprobación previa.
         */
        return repositorio.saveAndFlush(registro);
    }

    public ServicioClinica obtenerPorId(Long id) {
        validarId(id);

        // Permite consultar servicios inactivos para conservar referencias.
        return repositorio
                .findById(id)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Servicio de clínica no encontrado"));
    }

    public List<ServicioClinica> listarActivos() {
        return repositorio.findByActivoTrueOrderByNombreAscIdAsc();
    }

    @Transactional
    public ServicioClinica desactivar(Long id) {
        ServicioClinica servicio = obtenerPorId(id);

        /*
         * No elimina el servicio ni sus atenciones anteriores.
         * Repetir la operación mantiene el estado inactivo.
         */
        servicio.setActivo(false);

        return repositorio.save(servicio);
    }

    private void validarRegistro(ServicioClinica registro) {
        var errores = validator.validate(registro);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(error -> error.getPropertyPath() + ": " + error.getMessage())
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }
    }

    private void validarId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador del servicio debe ser positivo");
        }
    }
}
