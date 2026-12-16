package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.ResultadoLaboratorio;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Persistencia y consultas de resultados de laboratorio.
 *
 * <p>El servicio comprobará las fechas y la existencia de los recursos. El controlador aplicará los
 * permisos por rol y propiedad.
 */
public interface ResultadoLaboratorioRepository extends JpaRepository<ResultadoLaboratorio, Long> {

    /*
     * Recupera los resultados de un expediente.
     * Primero muestra los más recientes y resuelve los empates
     * mediante el identificador descendente.
     */
    List<ResultadoLaboratorio> findByExpediente_IdOrderByFechaResultadoDescIdDesc(
            Long expedienteId);

    /*
     * Reúne los resultados de todos los expedientes de una mascota.
     * Utiliza las relaciones existentes, sin duplicar mascota_id.
     */
    List<ResultadoLaboratorio> findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(
            Long mascotaId);
}
