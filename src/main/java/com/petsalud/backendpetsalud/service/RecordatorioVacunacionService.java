package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.NotificacionRepository;
import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Genera un aviso interno por la próxima dosis de una vacunación. No envía correos ni mensajes a
 * servicios externos.
 */
@Service
public class RecordatorioVacunacionService {

    private final RegistroVacunacionRepository vacunaciones;
    private final NotificacionRepository notificaciones;

    public RecordatorioVacunacionService(
            RegistroVacunacionRepository vacunaciones, NotificacionRepository notificaciones) {
        this.vacunaciones = vacunaciones;
        this.notificaciones = notificaciones;
    }

    /**
     * Cada vacunación se procesa en una transacción.
     *
     * <p>Devuelve vacío si no corresponde avisar o si ya existe un aviso. La fecha explícita
     * permite probar las reglas sin depender de hoy.
     */
    @Transactional
    public Optional<Notificacion> generarSiCorresponde(
            Long vacunacionId, LocalDate fechaRevision, int diasAnticipacion) {
        if (vacunacionId == null || vacunacionId <= 0) {
            throw new IllegalArgumentException("El identificador de vacunación debe ser positivo");
        }

        if (fechaRevision == null) {
            throw new IllegalArgumentException("La fecha de revisión es obligatoria");
        }

        // Límite de configuración del proyecto.
        if (diasAnticipacion < 0 || diasAnticipacion > 365) {
            throw new IllegalArgumentException("La anticipación debe estar entre 0 y 365 días");
        }

        LocalDate limite = fechaRevision.plusDays(diasAnticipacion);

        /*
         * Bloquea el registro antes de comprobar duplicados.
         * Dos ejecuciones sobre la misma vacunación se serializan.
         */
        RegistroVacunacion vacunacion =
                vacunaciones
                        .buscarParaRecordatorio(vacunacionId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Vacunación no encontrada"));

        LocalDate proximaDosis = vacunacion.getProximaDosis();

        /*
         * No avisa sobre registros sin próxima dosis,
         * dosis vencidas o dosis fuera de la ventana configurada.
         */
        if (proximaDosis == null
                || proximaDosis.isBefore(fechaRevision)
                || proximaDosis.isAfter(limite)) {
            return Optional.empty();
        }

        if (notificaciones.existsByVacunacion_Id(vacunacionId)) {
            return Optional.empty();
        }

        var expediente = vacunacion.getExpediente();

        if (expediente == null || expediente.getMascota() == null) {
            throw new IllegalStateException("La vacunación no tiene una mascota asociada");
        }

        var mascota = expediente.getMascota();
        var propietario = mascota.getPropietario();

        if (propietario == null || propietario.getId() == null) {
            throw new IllegalStateException("La mascota no tiene un propietario identificado");
        }

        /*
         * El mensaje utiliza la información clínica existente.
         * Las longitudes máximas de vacuna y mascota permiten
         * mantenerlo dentro del límite de 500 caracteres.
         */
        String mensaje =
                "Recordatorio de vacuna "
                        + vacunacion.getVacuna()
                        + " para "
                        + mascota.getNombre()
                        + ". Proxima dosis: "
                        + proximaDosis.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        + ". Contacta a la clinica para coordinar la atencion.";

        Notificacion aviso =
                Notificacion.builder()
                        .usuario(propietario)
                        .vacunacion(vacunacion)
                        .tipo("Recordatorio")
                        .mensaje(mensaje)
                        .fecha(LocalDateTime.now())
                        .leida(false)
                        .build();

        /*
         * Fuerza la escritura para verificar la restricción única
         * dentro de esta transacción.
         */
        return Optional.of(notificaciones.saveAndFlush(aviso));
    }
}
