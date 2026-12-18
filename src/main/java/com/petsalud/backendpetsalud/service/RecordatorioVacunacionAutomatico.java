package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Localiza próximas dosis y coordina la generación de avisos. Cada registro se procesa mediante
 * otro servicio de Spring, que administra su propia transacción.
 */
@Service
@ConditionalOnProperty(
        name = "app.recordatorios.vacunacion.habilitados",
        havingValue = "true",
        matchIfMissing = true)
public class RecordatorioVacunacionAutomatico {

    private static final Logger log =
            LoggerFactory.getLogger(RecordatorioVacunacionAutomatico.class);

    private final RegistroVacunacionRepository vacunaciones;
    private final RecordatorioVacunacionService recordatorios;
    private final int diasAnticipacion;

    public RecordatorioVacunacionAutomatico(
            RegistroVacunacionRepository vacunaciones,
            RecordatorioVacunacionService recordatorios,
            @Value("${app.recordatorios.vacunacion.dias-anticipacion:7}") int diasAnticipacion) {
        if (diasAnticipacion < 0 || diasAnticipacion > 365) {
            throw new IllegalArgumentException("La anticipación debe estar entre 0 y 365 días");
        }

        this.vacunaciones = vacunaciones;
        this.recordatorios = recordatorios;
        this.diasAnticipacion = diasAnticipacion;
    }

    @Scheduled(
            initialDelayString = "${app.recordatorios.vacunacion.espera-inicial-ms:60000}",
            fixedDelayString = "${app.recordatorios.vacunacion.intervalo-ms:60000}")
    public void revisarProximasDosis() {
        LocalDate hoy = LocalDate.now();
        LocalDate limite = hoy.plusDays(diasAnticipacion);

        var candidatas = vacunaciones.buscarProximasDosis(hoy, limite);

        for (var vacunacion : candidatas) {
            try {
                /*
                 * El servicio vuelve a comprobar fecha y duplicados
                 * bajo bloqueo antes de guardar la notificación.
                 */
                recordatorios
                        .generarSiCorresponde(vacunacion.getId(), hoy, diasAnticipacion)
                        .ifPresent(
                                aviso ->
                                        log.info(
                                                "Recordatorio de vacunacion: aviso {} "
                                                        + "generado para vacunacion {}",
                                                aviso.getId(),
                                                vacunacion.getId()));
            } catch (RuntimeException error) {
                // Un registro fallido no impide procesar los siguientes.
                log.error(
                        "No se pudo generar el recordatorio " + "de vacunacion {}",
                        vacunacion.getId(),
                        error);
            }
        }
    }
}
