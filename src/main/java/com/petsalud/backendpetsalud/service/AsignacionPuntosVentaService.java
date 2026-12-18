package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.entity.Venta;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.RecompensaRepository;
import com.petsalud.backendpetsalud.repository.VentaRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Asigna puntos a partir de una venta registrada.
 *
 * <p>No recibe puntos ni un usuario desde el cliente: utiliza el total y el titular guardados en la
 * venta.
 */
@Service
public class AsignacionPuntosVentaService {

    private final VentaRepository ventaRepository;
    private final RecompensaRepository recompensaRepository;
    private final CalculadoraPuntos calculadoraPuntos;

    public AsignacionPuntosVentaService(
            VentaRepository ventaRepository,
            RecompensaRepository recompensaRepository,
            CalculadoraPuntos calculadoraPuntos) {
        this.ventaRepository = ventaRepository;
        this.recompensaRepository = recompensaRepository;
        this.calculadoraPuntos = calculadoraPuntos;
    }

    /**
     * Requiere una transacción iniciada por el servicio que registra la venta. No abre una
     * transacción independiente.
     *
     * <p>Así, venta, inventario y recompensa se confirman o revierten como una sola operación.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Recompensa> asignarPorVenta(Long ventaId) {
        if (ventaId == null || ventaId <= 0) {
            throw new IllegalArgumentException("El identificador de la venta debe ser positivo");
        }

        /*
         * El bloqueo serializa las asignaciones para una misma venta.
         * La restricción única de recompensa.venta_id proporciona
         * una protección adicional en la base de datos.
         */
        Venta venta =
                ventaRepository
                        .buscarParaAsignarPuntos(ventaId)
                        .orElseThrow(() -> new RecursoNoEncontradoException("Venta no encontrada"));

        Optional<Recompensa> existente = recompensaRepository.findByVenta_Id(ventaId);

        if (existente.isPresent()) {
            // Repetir la llamada no concede puntos adicionales.
            return existente;
        }

        if (venta.getUsuario() == null || venta.getUsuario().getId() == null) {
            throw new IllegalStateException("La venta no tiene un titular identificado");
        }

        int puntos = calculadoraPuntos.calcular(venta.getTotal());

        /*
         * Una compra inferior al importe mínimo no genera
         * una recompensa con saldo cero.
         */
        if (puntos == 0) {
            return Optional.empty();
        }

        Recompensa recompensa =
                Recompensa.builder()
                        .usuario(venta.getUsuario())
                        .venta(venta)
                        .puntos(puntos)
                        .descripcion("Puntos por compra de productos")
                        .fecha(LocalDateTime.now())
                        .build();

        /*
         * Fuerza la escritura para detectar restricciones dentro
         * de la transacción que también contiene la venta.
         */
        Recompensa guardada = recompensaRepository.saveAndFlush(recompensa);

        return Optional.of(guardada);
    }
}
