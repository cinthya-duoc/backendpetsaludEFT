package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.RecompensaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class RecompensaServiceImpl implements RecompensaService {

    @Autowired private RecompensaRepository recompensaRepository;

    @Autowired private UsuarioRepository usuarioRepository;

    @Override
    public Recompensa agregarRecompensa(Long usuarioId, Recompensa recompensa) {
        Usuario usuario =
                usuarioRepository
                        .findById(usuarioId)
                        .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

        recompensa.setUsuario(usuario);
        recompensa.setFecha(LocalDateTime.now());

        return recompensaRepository.save(recompensa);
    }

    @Override
    public Optional<Recompensa> obtenerRecompensaPorId(Long id) {
        return recompensaRepository.findById(id);
    }

    @Override
    public List<Recompensa> listarRecompensasPorUsuario(Long usuarioId) {
        return recompensaRepository.findByUsuarioId(usuarioId);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void eliminarRecompensa(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador debe ser positivo");
        }
        Recompensa recompensa =
                recompensaRepository
                        .buscarParaCanje(id)
                        .orElseThrow(
                                () ->
                                        new com.petsalud.backendpetsalud.exception
                                                .RecursoNoEncontradoException(
                                                "Recurso no encontrado"));
        // Conserva la evidencia de asignación incluso cuando se agota el saldo.
        if (recompensa.getVenta() != null || recompensa.getServicioRealizado() != null) {
            throw new IllegalArgumentException(
                    "Las recompensas automáticas se conservan; sus puntos pueden canjearse");
        }
        recompensaRepository.deleteById(id);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Recompensa canjearPuntos(Long id, Integer puntos) {
        // Valida también llamadas directas al servicio.
        if (puntos == null || puntos < 1 || puntos > 10000) {
            throw new IllegalArgumentException("El canje requiere entre 1 y 10000 puntos");
        }
        Recompensa recompensa =
                recompensaRepository
                        .buscarParaCanje(id)
                        .orElseThrow(
                                () ->
                                        new com.petsalud.backendpetsalud.exception
                                                .RecursoNoEncontradoException(
                                                "Recurso no encontrado"));
        if (recompensa.getPuntos() == null || recompensa.getPuntos() < puntos) {
            throw new IllegalArgumentException("Saldo de puntos insuficiente");
        }
        recompensa.setPuntos(recompensa.getPuntos() - puntos);
        return recompensaRepository.save(recompensa);
    }
}
