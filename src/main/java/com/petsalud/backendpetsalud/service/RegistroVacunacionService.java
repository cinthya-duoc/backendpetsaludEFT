package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/** Gestiona el historial de vacunas. Los permisos de acceso se aplicarán en el controlador. */
@Service
@Transactional(readOnly = true)
public class RegistroVacunacionService {

    private final RegistroVacunacionRepository vacunaciones;
    private final ExpedienteMedicoRepository expedientes;
    private final MascotaRepository mascotas;
    private final Validator validator;

    public RegistroVacunacionService(
            RegistroVacunacionRepository vacunaciones,
            ExpedienteMedicoRepository expedientes,
            MascotaRepository mascotas,
            Validator validator) {
        this.vacunaciones = vacunaciones;
        this.expedientes = expedientes;
        this.mascotas = mascotas;
        this.validator = validator;
    }

    @Transactional
    public RegistroVacunacion registrar(Long expedienteId, RegistroVacunacion solicitud) {
        validarId(expedienteId, "expediente");

        if (solicitud == null) {
            throw new IllegalArgumentException("Los datos de la vacunación son obligatorios");
        }

        if (solicitud.getId() != null) {
            throw new IllegalArgumentException(
                    "Una nueva vacunación no debe incluir identificador");
        }

        /*
         * Construimos un registro nuevo copiando solo los campos
         * permitidos. El expediente enviado dentro del cuerpo
         * no se utiliza para decidir la asociación.
         */
        RegistroVacunacion registro =
                RegistroVacunacion.builder()
                        .vacuna(solicitud.getVacuna())
                        .lote(solicitud.getLote())
                        .fechaAplicacion(solicitud.getFechaAplicacion())
                        .proximaDosis(solicitud.getProximaDosis())
                        .observaciones(solicitud.getObservaciones())
                        .build();

        /*
         * Referencia provisional para validar todos los campos
         * antes de consultar la base. Su existencia se verifica después.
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
         * La próxima dosis puede estar vencida en un registro histórico,
         * pero siempre debe ser posterior a la aplicación.
         */
        if (registro.getProximaDosis() != null
                && !registro.getProximaDosis().isAfter(registro.getFechaAplicacion())) {
            throw new IllegalArgumentException(
                    "La próxima dosis debe ser posterior a la aplicación");
        }

        ExpedienteMedico expediente =
                expedientes
                        .findById(expedienteId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Expediente no encontrado"));

        // Asocia la entidad existente, no la referencia provisional.
        registro.setExpediente(expediente);

        return vacunaciones.save(registro);
    }

    public RegistroVacunacion obtenerPorId(Long id) {
        validarId(id, "vacunación");

        return vacunaciones
                .findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Vacunación no encontrada"));
    }

    public List<RegistroVacunacion> listarPorMascota(Long mascotaId) {
        validarId(mascotaId, "mascota");

        /*
         * Distingue una mascota inexistente de una mascota
         * existente cuyo historial de vacunas está vacío.
         */
        if (!mascotas.existsById(mascotaId)) {
            throw new RecursoNoEncontradoException("Mascota no encontrada");
        }

        return vacunaciones.findByExpediente_Mascota_IdOrderByFechaAplicacionDescIdDesc(mascotaId);
    }

    private void validarId(Long id, String recurso) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(
                    "El identificador de " + recurso + " debe ser positivo");
        }
    }
}
