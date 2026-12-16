package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.ResultadoLaboratorio;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.ResultadoLaboratorioRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Gestiona los resultados de laboratorio del historial médico. Valida también las llamadas
 * realizadas sin pasar por HTTP.
 */
@Service
@Transactional(readOnly = true)
public class ResultadoLaboratorioService {

    private final ResultadoLaboratorioRepository resultados;
    private final ExpedienteMedicoRepository expedientes;
    private final MascotaRepository mascotas;
    private final Validator validator;

    public ResultadoLaboratorioService(
            ResultadoLaboratorioRepository resultados,
            ExpedienteMedicoRepository expedientes,
            MascotaRepository mascotas,
            Validator validator) {
        this.resultados = resultados;
        this.expedientes = expedientes;
        this.mascotas = mascotas;
        this.validator = validator;
    }

    @Transactional
    public ResultadoLaboratorio registrar(Long expedienteId, ResultadoLaboratorio solicitud) {
        validarId(expedienteId, "expediente");

        if (solicitud == null) {
            throw new IllegalArgumentException(
                    "Los datos del resultado de laboratorio son obligatorios");
        }

        if (solicitud.getId() != null) {
            throw new IllegalArgumentException("Un nuevo resultado no debe incluir identificador");
        }

        /*
         * Copia únicamente los campos permitidos.
         * Una relación enviada dentro del cuerpo no determina
         * el expediente al que se asociará el resultado.
         */
        ResultadoLaboratorio registro =
                ResultadoLaboratorio.builder()
                        .examen(solicitud.getExamen())
                        .laboratorio(solicitud.getLaboratorio())
                        .fechaMuestra(solicitud.getFechaMuestra())
                        .fechaResultado(solicitud.getFechaResultado())
                        .resultado(solicitud.getResultado())
                        .observaciones(solicitud.getObservaciones())
                        .build();

        /*
         * Referencia provisional para validar los campos antes
         * de consultar la base. La existencia se comprueba después.
         */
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
         * Las validaciones anteriores ya comprobaron que ambas
         * fechas existen y no son futuras.
         */
        if (registro.getFechaResultado().isBefore(registro.getFechaMuestra())) {
            throw new IllegalArgumentException(
                    "La fecha del resultado no puede ser anterior " + "a la toma de muestra");
        }

        ExpedienteMedico expediente =
                expedientes
                        .findById(expedienteId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Expediente no encontrado"));

        // Sustituye la referencia provisional por la entidad existente.
        registro.setExpediente(expediente);

        return resultados.save(registro);
    }

    public ResultadoLaboratorio obtenerPorId(Long id) {
        validarId(id, "resultado de laboratorio");

        return resultados
                .findById(id)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Resultado de laboratorio no encontrado"));
    }

    public List<ResultadoLaboratorio> listarPorMascota(Long mascotaId) {
        validarId(mascotaId, "mascota");

        /*
         * Una mascota inexistente produce 404.
         * Una mascota existente sin resultados devuelve una lista vacía.
         */
        if (!mascotas.existsById(mascotaId)) {
            throw new RecursoNoEncontradoException("Mascota no encontrada");
        }

        return resultados.findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(mascotaId);
    }

    private void validarId(Long id, String recurso) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "El identificador de " + recurso + " debe ser positivo");
        }
    }
}
