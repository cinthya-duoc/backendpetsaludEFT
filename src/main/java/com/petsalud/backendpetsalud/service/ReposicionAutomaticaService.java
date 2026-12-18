package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.PedidoReposicion;
import com.petsalud.backendpetsalud.repository.ConfiguracionReposicionRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Revisa periódicamente las necesidades de abastecimiento.
 *
 * <p>Coordina la revisión, pero delega las reglas y transacciones en PedidoReposicionService.
 */
@Service
@ConditionalOnProperty(
        name = "app.reposicion.automatica.habilitada",
        havingValue = "true",
        matchIfMissing = true)
public class ReposicionAutomaticaService {

    private static final Logger log = LoggerFactory.getLogger(ReposicionAutomaticaService.class);

    private final ConfiguracionReposicionRepository configuracionRepository;
    private final PedidoReposicionService pedidoService;

    public ReposicionAutomaticaService(
            ConfiguracionReposicionRepository configuracionRepository,
            PedidoReposicionService pedidoService) {
        this.configuracionRepository = configuracionRepository;
        this.pedidoService = pedidoService;
    }

    /*
     * initialDelay: espera antes de la primera revisión.
     * fixedDelay: espera desde que termina una revisión
     * hasta que comienza la siguiente.
     *
     * Los valores se configuran en application.properties.
     */
    @Scheduled(
            initialDelayString = "${app.reposicion.automatica.espera-inicial-ms:60000}",
            fixedDelayString = "${app.reposicion.automatica.intervalo-ms:60000}")
    public void revisarInventarios() {
        List<Long> inventarios = configuracionRepository.buscarInventariosQueRequierenReposicion();

        for (Long inventarioId : inventarios) {
            try {
                /*
                 * La llamada se realiza a otro bean de Spring.
                 * Así se aplica la transacción declarada en
                 * generarSiEsNecesario.
                 *
                 * No envolvemos toda la revisión en una sola
                 * transacción: cada inventario se procesa aparte.
                 */
                Optional<PedidoReposicion> generado =
                        pedidoService.generarSiEsNecesario(inventarioId);

                if (generado.isPresent()) {
                    PedidoReposicion pedido = generado.orElseThrow();

                    log.info(
                            "Reposición automática: pedido {} generado " + "para inventario {}",
                            pedido.getId(),
                            inventarioId);
                }

                /*
                 * Un resultado vacío es válido:
                 * puede haber un pedido pendiente o haber cambiado
                 * el stock desde la consulta inicial.
                 */
            } catch (RuntimeException ex) {
                /*
                 * Un fallo no impide revisar los demás inventarios.
                 * La transacción del servicio ya habrá finalizado
                 * antes de que la excepción llegue aquí.
                 */
                log.error(
                        "No se pudo evaluar la reposición " + "del inventario {}",
                        inventarioId,
                        ex);
            }
        }
    }
}
