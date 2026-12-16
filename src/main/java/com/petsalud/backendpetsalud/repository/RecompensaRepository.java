package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Recompensa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecompensaRepository extends JpaRepository<Recompensa, Long> {
    List<Recompensa> findByUsuarioId(Long usuarioId);

    // Serializa descuentos de una misma recompensa durante la transacción.
    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Recompensa r where r.id = :id")
    java.util.Optional<Recompensa> buscarParaCanje(
            @org.springframework.data.repository.query.Param("id") Long id);

    // Permite consultar si la venta ya tiene una recompensa asignada.
    boolean existsByVenta_Id(Long ventaId);

    // Recupera la recompensa existente sin volver a conceder puntos.
    java.util.Optional<Recompensa> findByVenta_Id(Long ventaId);

    // Comprueba si la atención ya tiene puntos asignados.
    boolean existsByServicioRealizado_Id(Long servicioRealizadoId);

    // Recupera la recompensa existente sin volver a conceder puntos.
    java.util.Optional<Recompensa> findByServicioRealizado_Id(Long servicioRealizadoId);
}
