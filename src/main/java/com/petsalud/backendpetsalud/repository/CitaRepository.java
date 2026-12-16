package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.Cita;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CitaRepository extends JpaRepository<Cita, Long> {

    List<Cita> findByMascotaId(Long mascotaId);

    List<Cita> findByVeterinarioId(Long veterinarioId);

    List<Cita> findByFechaHoraBetween(LocalDateTime inicio, LocalDateTime fin);

    /*
     * Conservamos la consulta utilizada al registrar servicios.
     * También permite bloquear una cita antes de modificar su estado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cita FROM Cita cita WHERE cita.id = :id")
    Optional<Cita> buscarParaRegistrarServicio(@Param("id") Long id);

    /*
     * Obtiene solamente el identificador del veterinario.
     *
     * Así podemos bloquear primero su agenda y después la cita,
     * manteniendo el mismo orden al adquirir los bloqueos.
     */
    @Query(
            """
            SELECT cita.veterinario.id
            FROM Cita cita
            WHERE cita.id = :id
            """)
    Optional<Long> buscarVeterinarioIdPorCitaId(@Param("id") Long id);

    /*
     * Busca citas que ocupan exactamente el horario solicitado.
     *
     * Una cita cancelada libera su horario.
     * Al actualizar, excluimos la propia cita de la comprobación.
     * Al crear, citaId es null y no se excluye ninguna.
     *
     * La lectura con bloqueo consulta el estado actual de las filas,
     * incluso si hubo que esperar a otra transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT cita
            FROM Cita cita
            WHERE cita.veterinario.id = :veterinarioId
              AND cita.fechaHora = :fechaHora
              AND (cita.estado IS NULL OR cita.estado <> 'Cancelada')
              AND (:citaId IS NULL OR cita.id <> :citaId)
            """)
    List<Cita> buscarCitasQueOcupanHorario(
            @Param("veterinarioId") Long veterinarioId,
            @Param("fechaHora") LocalDateTime fechaHora,
            @Param("citaId") Long citaId);
}
