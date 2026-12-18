package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.RecompensaRepository;
import com.petsalud.backendpetsalud.repository.ServicioRealizadoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Asigna puntos al titular registrado en una atención.
 *
 * <p>Utiliza el importe histórico aplicado, no el precio actual del catálogo ni valores
 * proporcionados por el cliente.
 */
@Service
public class AsignacionPuntosServicioService {

    private final ServicioRealizadoRepository realizados;
    private final RecompensaRepository recompensas;
    private final CalculadoraPuntos calculadoraPuntos;

    public AsignacionPuntosServicioService(
            ServicioRealizadoRepository realizados,
            RecompensaRepository recompensas,
            CalculadoraPuntos calculadoraPuntos) {
        this.realizados = realizados;
        this.recompensas = recompensas;
        this.calculadoraPuntos = calculadoraPuntos;
    }

    /**
     * Exige una transacción iniciada por el servicio que registra la atención. No abre una
     * transacción independiente.
     *
     * <p>Si falla la asignación, también debe revertirse el registro del servicio realizado.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Recompensa> asignarPorServicio(Long servicioRealizadoId) {
        if (servicioRealizadoId == null || servicioRealizadoId <= 0) {
            throw new IllegalArgumentException(
                    "El identificador del servicio realizado debe ser positivo");
        }

        /*
         * Bloquea la atención antes de comprobar su recompensa.
         * La relación única proporciona una protección adicional.
         */
        var atencion =
                realizados
                        .buscarParaAsignarPuntos(servicioRealizadoId)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Servicio realizado no encontrado"));

        Optional<Recompensa> existente =
                recompensas.findByServicioRealizado_Id(servicioRealizadoId);

        if (existente.isPresent()) {
            /*
             * Repetir la asignación no restaura puntos
             * que pudieron haberse utilizado en un canje.
             */
            return existente;
        }

        if (atencion.getUsuario() == null || atencion.getUsuario().getId() == null) {
            throw new IllegalStateException(
                    "El servicio realizado no tiene un titular identificado");
        }

        int puntos = calculadoraPuntos.calcular(atencion.getImporteAplicado());

        // No crea una recompensa vacía para importes menores al mínimo.
        if (puntos == 0) {
            return Optional.empty();
        }

        Recompensa recompensa =
                Recompensa.builder()
                        .usuario(atencion.getUsuario())
                        .servicioRealizado(atencion)
                        .puntos(puntos)
                        .descripcion("Puntos por servicio realizado")
                        .fecha(LocalDateTime.now())
                        .build();

        // Fuerza la escritura dentro de la transacción compartida.
        return Optional.of(recompensas.saveAndFlush(recompensa));
    }
}
