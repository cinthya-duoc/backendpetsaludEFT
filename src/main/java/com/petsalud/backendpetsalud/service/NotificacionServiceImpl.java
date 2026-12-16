package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.NotificacionRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** Avisos internos manuales y consultas de avisos automáticos. */
@Service
@Transactional(readOnly = true)
public class NotificacionServiceImpl implements NotificacionService {
    private final NotificacionRepository notificaciones;
    private final UsuarioRepository usuarios;
    private final Validator validator;

    public NotificacionServiceImpl(
            NotificacionRepository notificaciones,
            UsuarioRepository usuarios,
            Validator validator) {
        this.notificaciones = notificaciones;
        this.usuarios = usuarios;
        this.validator = validator;
    }

    @Override
    @Transactional
    public Notificacion enviarNotificacion(Long usuarioId, Notificacion solicitud) {
        validarId(usuarioId);
        if (solicitud == null || solicitud.getId() != null) {
            throw new IllegalArgumentException("Envía un aviso nuevo sin identificador");
        }
        // Una operación manual no puede falsificar la fuente de un aviso automático.
        if (solicitud.getVacunacion() != null || solicitud.getSeguimiento() != null) {
            throw new IllegalArgumentException("Las relaciones automáticas las asigna el servidor");
        }
        Notificacion aviso =
                Notificacion.builder()
                        .mensaje(solicitud.getMensaje())
                        .tipo(solicitud.getTipo())
                        .fecha(LocalDateTime.now())
                        .leida(false)
                        .build();
        var errores = validator.validate(aviso);
        if (!errores.isEmpty()) {
            throw new IllegalArgumentException(
                    errores.stream()
                            .map(e -> e.getPropertyPath() + ": " + e.getMessage())
                            .sorted()
                            .collect(Collectors.joining("; ")));
        }
        aviso.setUsuario(
                usuarios.findById(usuarioId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Usuario no encontrado")));
        return notificaciones.save(aviso);
    }

    @Override
    public Optional<Notificacion> obtenerNotificacionPorId(Long id) {
        validarId(id);
        return notificaciones.findById(id);
    }

    @Override
    public List<Notificacion> listarNotificacionesPorUsuario(Long usuarioId) {
        validarUsuario(usuarioId);
        return notificaciones.findByUsuarioId(usuarioId);
    }

    @Override
    public List<Notificacion> listarNotificacionesNoLeidas(Long usuarioId) {
        validarUsuario(usuarioId);
        return notificaciones.findByLeidaFalseAndUsuarioId(usuarioId);
    }

    @Override
    @Transactional
    public void marcarComoLeida(Long id) {
        validarId(id);
        Notificacion aviso =
                notificaciones
                        .buscarParaActualizar(id)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Notificación no encontrada"));
        aviso.setLeida(true);
        notificaciones.save(aviso);
    }

    @Override
    @Transactional
    public void eliminarNotificacion(Long id) {
        validarId(id);
        Notificacion aviso =
                notificaciones
                        .buscarParaActualizar(id)
                        .orElseThrow(
                                () ->
                                        new RecursoNoEncontradoException(
                                                "Notificación no encontrada"));
        // Mantiene la referencia que evita generar el recordatorio otra vez.
        if (aviso.getVacunacion() != null || aviso.getSeguimiento() != null) {
            throw new IllegalArgumentException(
                    "Los recordatorios automáticos se conservan; puedes marcarlos como leídos");
        }
        notificaciones.delete(aviso);
    }

    private void validarUsuario(Long id) {
        validarId(id);
        if (!usuarios.existsById(id)) {
            throw new RecursoNoEncontradoException("Usuario no encontrado");
        }
    }

    private void validarId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador debe ser positivo");
        }
    }
}
