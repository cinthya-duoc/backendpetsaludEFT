package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.SeguimientoSalud;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Gestiona programaciones de controles médicos y desparasitaciones. No reserva citas ni registra
 * atenciones realizadas.
 */
@Service
@Transactional(readOnly = true)
public class SeguimientoSaludService {

    private final SeguimientoSaludRepository seguimientos;
    private final ExpedienteMedicoRepository expedientes;
    private final MascotaRepository mascotas;
    private final Validator validator;

    public SeguimientoSaludService(
            SeguimientoSaludRepository seguimientos,
            ExpedienteMedicoRepository expedientes,
            MascotaRepository mascotas,
            Validator validator) {
        this.seguimientos = seguimientos;
        this.expedientes = expedientes;
        this.mascotas = mascotas;
        this.validator = validator;
    }

    @Transactional
    public SeguimientoSalud registrar(Long expedienteId, SeguimientoSalud solicitud) {
        validarId(expedienteId, "expediente");

        if (solicitud == null) {
            throw new IllegalArgumentException("Los datos del seguimiento son obligatorios");
        }

        if (solicitud.getId() != null) {
            throw new IllegalArgumentException(
                    "Un nuevo seguimiento no debe incluir identificador");
        }

        /*
         * Copia únicamente los campos admitidos.
         * La fecha de creación y el expediente los determina el servidor.
         */
        SeguimientoSalud registro =
                SeguimientoSalud.builder()
                        .tipo(solicitud.getTipo())
                        .fechaProgramada(solicitud.getFechaProgramada())
                        .motivo(solicitud.getMotivo())
                        .fechaCreacion(LocalDateTime.now())
                        .build();

        // Referencia provisional para validar antes de consultar la base.
        ExpedienteMedico referencia = new ExpedienteMedico();
        referencia.setId(expedienteId);
        registro.setExpediente(referencia);

        var errores = validator.validate(registro);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(error -> error.getPropertyPath() + ": " + error.getMessage())
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }

        /*
         * Esta regla se aplica al crear el seguimiento.
         * No impide conservar y consultar registros que luego venzan.
         */
        if (registro.getFechaProgramada().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha programada no puede ser pasada");
        }

        ExpedienteMedico expediente =
                expedientes
                        .findById(expedienteId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Expediente no encontrado"));

        registro.setExpediente(expediente);

        return seguimientos.save(registro);
    }

    public SeguimientoSalud obtenerPorId(Long id) {
        validarId(id, "seguimiento");

        return seguimientos
                .findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Seguimiento no encontrado"));
    }

    public List<SeguimientoSalud> listarPorMascota(Long mascotaId) {
        validarId(mascotaId, "mascota");

        // Distingue una mascota inexistente de un historial vacío.
        if (!mascotas.existsById(mascotaId)) {
            throw new RecursoNoEncontradoException("Mascota no encontrada");
        }

        return seguimientos.findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(mascotaId);
    }

    private void validarId(Long id, String recurso) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "El identificador de " + recurso + " debe ser positivo");
        }
    }
}
