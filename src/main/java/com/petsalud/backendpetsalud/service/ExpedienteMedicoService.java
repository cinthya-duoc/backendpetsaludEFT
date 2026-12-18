package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.ExpedienteActualizacionRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;

import java.util.List;
import java.util.Optional;

public interface ExpedienteMedicoService {
    ExpedienteMedico agregarRegistro(Long mascotaId, Long veterinarioId, ExpedienteMedico registro);

    Optional<ExpedienteMedico> obtenerRegistroPorId(Long id);

    List<ExpedienteMedico> listarRegistrosPorMascota(Long mascotaId);

    void eliminarRegistro(Long id);

    // Consulta general para el personal autorizado.
    List<ExpedienteMedico> listarTodosLosRegistros();

    // Actualiza únicamente el contenido clínico del registro existente.
    ExpedienteMedico actualizarRegistro(Long id, ExpedienteActualizacionRequest solicitud);
}
