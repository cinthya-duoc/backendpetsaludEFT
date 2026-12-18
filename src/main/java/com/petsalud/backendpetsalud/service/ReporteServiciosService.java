package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.ServicioDemandadoResumen;
import com.petsalud.backendpetsalud.repository.ServicioRealizadoRepository;
import com.petsalud.backendpetsalud.validation.PeriodoReporte;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Reporte por fecha de atención, con importes históricos y días inclusivos. */
@Service
@Transactional(readOnly = true)
public class ReporteServiciosService {

    private final ServicioRealizadoRepository realizados;

    public ReporteServiciosService(ServicioRealizadoRepository realizados) {
        this.realizados = realizados;
    }

    public List<ServicioDemandadoResumen> consultar(LocalDate desde, LocalDate hasta) {
        PeriodoReporte.validar(desde, hasta);
        return realizados.resumirServiciosDemandados(
                desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay());
    }
}
