package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ServicioRealizado;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.CitaRepository;
import com.petsalud.backendpetsalud.repository.ServicioClinicaRepository;
import com.petsalud.backendpetsalud.repository.ServicioRealizadoRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/** Registra servicios efectivamente realizados. No cambia automáticamente el estado de la cita. */
@Service
@Transactional(readOnly = true)
public class ServicioRealizadoService {

    private final ServicioRealizadoRepository realizados;
    private final CitaRepository citas;
    private final ServicioClinicaRepository catalogo;
    private final Validator validator;
    // Participa en la transacción que registra la atención.
    private final AsignacionPuntosServicioService asignacionPuntos;

    public ServicioRealizadoService(
            ServicioRealizadoRepository realizados,
            CitaRepository citas,
            ServicioClinicaRepository catalogo,
            Validator validator,
            AsignacionPuntosServicioService asignacionPuntos) {
        this.realizados = realizados;
        this.citas = citas;
        this.catalogo = catalogo;
        this.validator = validator;
        this.asignacionPuntos = asignacionPuntos;
    }

    @Transactional
    public ServicioRealizado registrar(Long citaId, Long servicioId) {
        validarId(citaId, "cita");
        validarId(servicioId, "servicio");

        // Bloquea antes de comprobar el estado y los duplicados.
        var cita =
                citas.buscarParaRegistrarServicio(citaId)
                        .orElseThrow(() -> new RecursoNoEncontradoException("Cita no encontrada"));

        if (!"Completada".equals(cita.getEstado())) {
            throw new IllegalArgumentException(
                    "Solo se pueden registrar servicios de citas completadas");
        }

        LocalDateTime ahora = LocalDateTime.now();

        if (cita.getFechaHora() == null || cita.getFechaHora().isAfter(ahora)) {
            throw new IllegalArgumentException(
                    "La cita debe tener una fecha igual o anterior al registro");
        }

        if (cita.getMascota() == null
                || cita.getMascota().getPropietario() == null
                || cita.getMascota().getPropietario().getId() == null) {
            throw new IllegalStateException("La cita no tiene un propietario identificado");
        }

        var servicio =
                catalogo.findById(servicioId)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Servicio de clínica no encontrado"));

        if (!Boolean.TRUE.equals(servicio.getActivo())) {
            throw new IllegalArgumentException("El servicio de clínica está inactivo");
        }

        if (realizados.existsByCita_IdAndServicio_Id(citaId, servicioId)) {
            throw new IllegalArgumentException("El servicio ya fue registrado para esta cita");
        }

        /*
         * Copia el precio y el titular actuales para conservar
         * los datos de la operación aunque después cambie el catálogo
         * o la propiedad de la mascota.
         */
        ServicioRealizado registro =
                ServicioRealizado.builder()
                        .cita(cita)
                        .servicio(servicio)
                        .usuario(cita.getMascota().getPropietario())
                        .importeAplicado(servicio.getPrecio())
                        .fechaAtencion(cita.getFechaHora())
                        .fechaRegistro(ahora)
                        .build();

        var errores = validator.validate(registro);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(error -> error.getPropertyPath() + ": " + error.getMessage())
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }

        // La restricción única también protege la combinación cita + servicio.
        // Guarda la atención y obtiene el identificador generado.
        ServicioRealizado guardado = realizados.saveAndFlush(registro);

        /*
         * La llamada pasa por otro servicio de Spring.
         * Propagation.MANDATORY exige compartir la transacción actual.
         *
         * Si falla la asignación de puntos, también se revierte
         * el registro de la atención.
         */
        asignacionPuntos.asignarPorServicio(guardado.getId());

        return guardado;
    }

    public ServicioRealizado obtenerPorId(Long id) {
        validarId(id, "servicio realizado");

        return realizados
                .findById(id)
                .orElseThrow(
                        () -> new RecursoNoEncontradoException("Servicio realizado no encontrado"));
    }

    public List<ServicioRealizado> listarPorCita(Long citaId) {
        validarId(citaId, "cita");

        if (!citas.existsById(citaId)) {
            throw new RecursoNoEncontradoException("Cita no encontrada");
        }

        return realizados.findByCita_IdOrderByIdAsc(citaId);
    }

    private void validarId(Long id, String recurso) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "El identificador de " + recurso + " debe ser positivo");
        }
    }
}
