package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.RegistroVacunacion;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * Consultas de persistencia del historial de vacunaciones.
 *
 * <p>La autorización se aplicará en el controlador y las validaciones de recursos y fechas se
 * realizarán en el servicio.
 */
public interface RegistroVacunacionRepository extends JpaRepository<RegistroVacunacion, Long> {

    /*
     * Recupera las vacunas de un expediente.
     * El ID resuelve empates cuando coinciden las fechas.
     */
    List<RegistroVacunacion> findByExpediente_IdOrderByFechaAplicacionDescIdDesc(Long expedienteId);

    /*
     * Reúne las vacunas de todos los expedientes de una mascota.
     * Navega por las relaciones existentes sin duplicar mascota_id.
     */
    List<RegistroVacunacion> findByExpediente_Mascota_IdOrderByFechaAplicacionDescIdDesc(
            Long mascotaId);

    /**
     * Identifica próximas dosis dentro de un intervalo inclusivo.
     *
     * <p>Las vacunaciones sin próxima dosis no participan. Todavía no envía notificaciones: solo
     * localiza los registros.
     */
    @Query(
            """
            SELECT vacunacion
            FROM RegistroVacunacion vacunacion
            WHERE vacunacion.proximaDosis IS NOT NULL
              AND vacunacion.proximaDosis >= :desde
              AND vacunacion.proximaDosis <= :hasta
            ORDER BY vacunacion.proximaDosis ASC, vacunacion.id ASC
            """)
    List<RegistroVacunacion> buscarProximasDosis(
            @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /*
     * Serializa la generación del recordatorio de una misma vacunación.
     * El servicio deberá ejecutar esta consulta dentro de una transacción.
     */
    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT vacunacion
            FROM RegistroVacunacion vacunacion
            WHERE vacunacion.id = :id
            """)
    java.util.Optional<RegistroVacunacion> buscarParaRecordatorio(@Param("id") Long id);
}
