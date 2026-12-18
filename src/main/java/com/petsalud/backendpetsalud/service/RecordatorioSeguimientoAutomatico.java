package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Coordina los recordatorios de controles y desparasitaciones.
 *
 * <p>Cada seguimiento se procesa mediante otro servicio de Spring, que administra su propia
 * transacción y evita avisos duplicados.
 */
@Service
@ConditionalOnProperty(
        name = "app.recordatorios.seguimientos.habilitados",
        havingValue = "true",
        matchIfMissing = true)
public class RecordatorioSeguimientoAutomatico {

    private static final Logger log =
            LoggerFactory.getLogger(RecordatorioSeguimientoAutomatico.class);

    private final SeguimientoSaludRepository seguimientos;
    private final RecordatorioSeguimientoService recordatorios;
    private final int diasAnticipacion;

    public RecordatorioSeguimientoAutomatico(
            SeguimientoSaludRepository seguimientos,
            RecordatorioSeguimientoService recordatorios,
            @Value("${app.recordatorios.seguimientos.dias-anticipacion:7}") int diasAnticipacion) {
        if (diasAnticipacion < 0 || diasAnticipacion > 365) {
            throw new IllegalArgumentException("La anticipación debe estar entre 0 y 365 días");
        }

        this.seguimientos = seguimientos;
        this.recordatorios = recordatorios;
        this.diasAnticipacion = diasAnticipacion;
    }

    @Scheduled(
            initialDelayString = "${app.recordatorios.seguimientos.espera-inicial-ms:60000}",
            fixedDelayString = "${app.recordatorios.seguimientos.intervalo-ms:60000}")
    public void revisarSeguimientos() {
        LocalDate hoy = LocalDate.now();
        LocalDate limite = hoy.plusDays(diasAnticipacion);

        var candidatos = seguimientos.buscarProximos(hoy, limite);

        for (var seguimiento : candidatos) {
            try {
                /*
                 * El servicio vuelve a comprobar las fechas y
                 * los duplicados bajo bloqueo antes de guardar.
                 */
                recordatorios
                        .generarSiCorresponde(seguimiento.getId(), hoy, diasAnticipacion)
                        .ifPresent(
                                aviso ->
                                        log.info(
                                                "Recordatorio de seguimiento: aviso {} "
                                                        + "generado para seguimiento {}",
                                                aviso.getId(),
                                                seguimiento.getId()));
            } catch (RuntimeException error) {
                // Un fallo individual no impide procesar los demás.
                log.error(
                        "No se pudo generar el recordatorio " + "del seguimiento {}",
                        seguimiento.getId(),
                        error);
            }
        }
    }
}
