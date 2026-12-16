package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Notificacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificacionRepository extends JpaRepository<Notificacion, Long> {
    List<Notificacion> findByUsuarioId(Long usuarioId);

    List<Notificacion> findByLeidaFalseAndUsuarioId(Long usuarioId);

    // Detecta si la vacunación ya tiene un recordatorio generado.
    boolean existsByVacunacion_Id(Long vacunacionId);

    // Detecta si el seguimiento ya tiene un recordatorio generado.
    boolean existsBySeguimiento_Id(Long seguimientoId);

    // Serializa la lectura previa a marcar o eliminar una notificación.
    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select n from Notificacion n where n.id = :id")
    java.util.Optional<Notificacion> buscarParaActualizar(
            @org.springframework.data.repository.query.Param("id") Long id);
}
