package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Venta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface VentaRepository extends JpaRepository<Venta, Long> {
    List<Venta> findByUsuarioId(Long usuarioId);

    List<Venta> findByFechaBetween(LocalDateTime inicio, LocalDateTime fin);

    /*
     * Bloquea la venta mientras se comprueba y asigna su recompensa.
     * Dos asignaciones para la misma venta deben pasar por este bloqueo.
     */
    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query(
            "SELECT venta FROM Venta venta WHERE venta.id = :ventaId")
    java.util.Optional<com.petsalud.backendpetsalud.entity.Venta> buscarParaAsignarPuntos(
            @org.springframework.data.repository.query.Param("ventaId") Long ventaId);
}
