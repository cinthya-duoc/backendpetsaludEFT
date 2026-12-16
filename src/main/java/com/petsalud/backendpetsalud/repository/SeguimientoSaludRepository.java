package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.SeguimientoSalud;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistencia y consultas de controles médicos y desparasitaciones.
 *
 * <p>La existencia de recursos se validará en el servicio. Los permisos por rol y propiedad se
 * aplicarán en el controlador.
 */
public interface SeguimientoSaludRepository extends JpaRepository<SeguimientoSalud, Long> {

    /*
     * Consulta las programaciones de un expediente.
     * Ordena por fecha ascendente y utiliza el ID para resolver empates.
     */
    List<SeguimientoSalud> findByExpediente_IdOrderByFechaProgramadaAscIdAsc(Long expedienteId);

    /*
     * Reúne las programaciones de todos los expedientes de una mascota.
     * Navega por las relaciones sin duplicar mascota_id.
     */
    List<SeguimientoSalud> findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(
            Long mascotaId);

    /**
     * Localiza seguimientos dentro de un intervalo inclusivo. La tarea automática utilizará esta
     * consulta para buscar candidatos.
     */
    @Query(
            """
            SELECT seguimiento
            FROM SeguimientoSalud seguimiento
            WHERE seguimiento.fechaProgramada >= :desde
              AND seguimiento.fechaProgramada <= :hasta
            ORDER BY seguimiento.fechaProgramada ASC, seguimiento.id ASC
            """)
    List<SeguimientoSalud> buscarProximos(
            @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /*
     * Bloquea el seguimiento durante la generación de su recordatorio.
     * Debe ejecutarse dentro de una transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT seguimiento
            FROM SeguimientoSalud seguimiento
            WHERE seguimiento.id = :id
            """)
    Optional<SeguimientoSalud> buscarParaRecordatorio(@Param("id") Long id);
}
