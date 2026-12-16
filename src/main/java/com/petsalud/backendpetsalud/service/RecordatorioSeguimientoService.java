package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.entity.SeguimientoSalud;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.NotificacionRepository;
import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Genera recordatorios internos de controles y desparasitaciones. No reserva citas ni envía
 * mensajes a servicios externos.
 */
@Service
public class RecordatorioSeguimientoService {

    private final SeguimientoSaludRepository seguimientos;
    private final NotificacionRepository notificaciones;

    public RecordatorioSeguimientoService(
            SeguimientoSaludRepository seguimientos, NotificacionRepository notificaciones) {
        this.seguimientos = seguimientos;
        this.notificaciones = notificaciones;
    }

    /**
     * Procesa un seguimiento dentro de una transacción.
     *
     * <p>La ventana incluye la fecha de revisión y su límite final. Devuelve vacío si no
     * corresponde avisar o el aviso ya existe.
     */
    @Transactional
    public Optional<Notificacion> generarSiCorresponde(
            Long seguimientoId, LocalDate fechaRevision, int diasAnticipacion) {
        if (seguimientoId == null || seguimientoId <= 0) {
            throw new IllegalArgumentException("El identificador de seguimiento debe ser positivo");
        }

        if (fechaRevision == null) {
            throw new IllegalArgumentException("La fecha de revisión es obligatoria");
        }

        if (diasAnticipacion < 0 || diasAnticipacion > 365) {
            throw new IllegalArgumentException("La anticipación debe estar entre 0 y 365 días");
        }

        LocalDate limite = fechaRevision.plusDays(diasAnticipacion);

        /*
         * El bloqueo serializa los intentos de generar
         * el recordatorio del mismo seguimiento.
         */
        SeguimientoSalud seguimiento =
                seguimientos
                        .buscarParaRecordatorio(seguimientoId)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Seguimiento no encontrado"));

        LocalDate fechaProgramada = seguimiento.getFechaProgramada();

        if (fechaProgramada == null) {
            throw new IllegalStateException("El seguimiento no tiene fecha programada");
        }

        // No genera avisos para fechas vencidas o fuera de la ventana.
        if (fechaProgramada.isBefore(fechaRevision) || fechaProgramada.isAfter(limite)) {
            return Optional.empty();
        }

        if (notificaciones.existsBySeguimiento_Id(seguimientoId)) {
            return Optional.empty();
        }

        var expediente = seguimiento.getExpediente();

        if (expediente == null || expediente.getMascota() == null) {
            throw new IllegalStateException("El seguimiento no tiene una mascota asociada");
        }

        var mascota = expediente.getMascota();
        var propietario = mascota.getPropietario();

        if (propietario == null || propietario.getId() == null) {
            throw new IllegalStateException("La mascota no tiene un propietario identificado");
        }

        if (seguimiento.getTipo() == null) {
            throw new IllegalStateException("El seguimiento no tiene un tipo definido");
        }

        String atencion =
                switch (seguimiento.getTipo()) {
                    case CONTROL_MEDICO -> "control medico";
                    case DESPARASITACION -> "desparasitacion";
                };

        /*
         * No incluye el motivo clínico completo en el aviso.
         * El propietario puede consultar el detalle en su historial.
         */
        String mensaje =
                "Recordatorio de "
                        + atencion
                        + " para "
                        + mascota.getNombre()
                        + ". Fecha programada: "
                        + fechaProgramada.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        + ". Contacta a la clinica para coordinar la atencion.";

        Notificacion aviso =
                Notificacion.builder()
                        .usuario(propietario)
                        .seguimiento(seguimiento)
                        .tipo("Recordatorio")
                        .mensaje(mensaje)
                        .fecha(LocalDateTime.now())
                        .leida(false)
                        .build();

        // Verifica las restricciones dentro de la transacción actual.
        return Optional.of(notificaciones.saveAndFlush(aviso));
    }
}
