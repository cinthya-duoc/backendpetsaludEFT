package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.dto.ServicioDemandadoResumen;
import com.petsalud.backendpetsalud.entity.ServicioRealizado;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistencia de servicios efectivamente realizados. La restricción única de la entidad protege
 * cita + servicio.
 */
public interface ServicioRealizadoRepository extends JpaRepository<ServicioRealizado, Long> {

    // Ayuda al servicio a detectar una atención ya registrada.
    boolean existsByCita_IdAndServicio_Id(Long citaId, Long servicioId);

    // Recupera las atenciones asociadas a una cita.
    List<ServicioRealizado> findByCita_IdOrderByIdAsc(Long citaId);

    /*
     * Consulta las atenciones del titular registrado en la operación.
     * No depende de cambios posteriores en el propietario de la mascota.
     */
    List<ServicioRealizado> findByUsuario_IdOrderByFechaAtencionDescIdDesc(Long usuarioId);

    /*
     * Bloquea la atención mientras se comprueba y asigna su recompensa.
     * Se utilizará dentro de una transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT realizado
            FROM ServicioRealizado realizado
            WHERE realizado.id = :id
            """)
    Optional<ServicioRealizado> buscarParaAsignarPuntos(@Param("id") Long id);

    /**
     * Agrupa las atenciones por servicio durante un período.
     *
     * <p>El inicio está incluido y el final está excluido. Utiliza la fecha de atención, no la
     * fecha de registro. Incluye servicios actualmente inactivos si tuvieron atenciones.
     */
    @Query(
            """
            SELECT
                realizado.servicio.id AS servicioId,
                realizado.servicio.nombre AS nombre,
                COUNT(realizado.id) AS cantidadRealizada,
                COUNT(DISTINCT realizado.cita.id) AS numeroCitas,
                SUM(realizado.importeAplicado) AS importeTotal
            FROM ServicioRealizado realizado
            WHERE realizado.fechaAtencion >= :desde
              AND realizado.fechaAtencion < :hastaExclusivo
            GROUP BY realizado.servicio.id, realizado.servicio.nombre
            ORDER BY COUNT(realizado.id) DESC, realizado.servicio.id ASC
            """)
    List<ServicioDemandadoResumen> resumirServiciosDemandados(
            @Param("desde") LocalDateTime desde,
            @Param("hastaExclusivo") LocalDateTime hastaExclusivo);
}
