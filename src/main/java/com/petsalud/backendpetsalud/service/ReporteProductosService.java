package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.ProductoVendidoResumen;
import com.petsalud.backendpetsalud.dto.TendenciaCompraResumen;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.DetalleVentaRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;
import com.petsalud.backendpetsalud.validation.PeriodoReporte;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Consulta los productos más vendidos durante un período.
 *
 * <p>Utiliza cantidades y subtotales históricos de los detalles. Las ventas antiguas sin detalles
 * no participan del reporte.
 */
@Service
@Transactional(readOnly = true)
public class ReporteProductosService {

    private final DetalleVentaRepository detalleVentaRepository;
    private final SucursalRepository sucursalRepository;

    public ReporteProductosService(
            DetalleVentaRepository detalleVentaRepository, SucursalRepository sucursalRepository) {
        this.detalleVentaRepository = detalleVentaRepository;
        this.sucursalRepository = sucursalRepository;
    }

    /**
     * @param desde primer día incluido en el reporte
     * @param hasta último día incluido en el reporte
     * @param sucursalId sede a consultar; null incluye todas las sedes
     */
    public List<ProductoVendidoResumen> consultar(
            LocalDate desde, LocalDate hasta, Long sucursalId) {
        PeriodoReporte.validar(desde, hasta);

        validarSucursal(sucursalId);

        /*
         * Incluimos ambos días completos:
         * desde a las 00:00, hasta el día siguiente a las 00:00,
         * excluyendo ese último instante.
         */
        return detalleVentaRepository.resumirProductosVendidos(
                desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), sucursalId);
    }

    /**
     * Consulta los días con compras, incluyendo ambos extremos del período. Reutiliza las mismas
     * validaciones que el reporte de productos.
     */
    public List<TendenciaCompraResumen> consultarTendencia(
            LocalDate desde, LocalDate hasta, Long sucursalId) {
        PeriodoReporte.validar(desde, hasta);
        validarSucursal(sucursalId);

        return detalleVentaRepository.resumirTendenciaDiaria(
                desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), sucursalId);
    }

    // Sin filtro se incluyen todas las sucursales.
    private void validarSucursal(Long sucursalId) {
        if (sucursalId == null) {
            return;
        }

        if (sucursalId <= 0) {
            throw new IllegalArgumentException("El identificador de la sucursal debe ser positivo");
        }

        if (!sucursalRepository.existsById(sucursalId)) {
            throw new RecursoNoEncontradoException("Sucursal no encontrada");
        }
    }
}
