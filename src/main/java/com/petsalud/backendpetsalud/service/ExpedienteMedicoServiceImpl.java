package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.ExpedienteActualizacionRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import jakarta.validation.Validator;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ExpedienteMedicoServiceImpl implements ExpedienteMedicoService {

    @Autowired private ExpedienteMedicoRepository expedienteMedicoRepository;

    @Autowired private MascotaRepository mascotaRepository;

    @Autowired private UsuarioRepository usuarioRepository;

    @Autowired private Validator validator;

    @Override
    public ExpedienteMedico agregarRegistro(
            Long mascotaId, Long veterinarioId, ExpedienteMedico registro) {
        Mascota mascota =
                mascotaRepository
                        .findById(mascotaId)
                        .orElseThrow(() -> new IllegalArgumentException("Mascota no encontrada"));

        Usuario veterinario =
                usuarioRepository
                        .findById(veterinarioId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Veterinario no encontrado"));

        // Solo el personal clínico puede quedar asignado al registro médico.
        // También rechaza cuentas sin rol.
        if (veterinario.getRol() != Rol.VETERINARIO) {
            throw new IllegalArgumentException("El usuario asignado debe tener rol VETERINARIO");
        }

        registro.setMascota(mascota);
        registro.setVeterinario(veterinario);
        registro.setFecha(LocalDateTime.now());

        return expedienteMedicoRepository.save(registro);
    }

    @Override
    public Optional<ExpedienteMedico> obtenerRegistroPorId(Long id) {
        return expedienteMedicoRepository.findById(id);
    }

    @Override
    public List<ExpedienteMedico> listarRegistrosPorMascota(Long mascotaId) {
        return expedienteMedicoRepository.findByMascotaId(mascotaId);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void eliminarRegistro(Long id) {
        // No dependemos del comportamiento silencioso de deleteById ante IDs ausentes.
        if (!expedienteMedicoRepository.existsById(id)) {
            throw new com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException(
                    "Recurso no encontrado");
        }
        expedienteMedicoRepository.deleteById(id);
    }

    @Override
    public List<ExpedienteMedico> listarTodosLosRegistros() {
        // JpaRepository proporciona la consulta de todos los registros.
        return expedienteMedicoRepository.findAll();
    }

    @Override
    @Transactional
    public ExpedienteMedico actualizarRegistro(Long id, ExpedienteActualizacionRequest solicitud) {
        // Validamos también cuando el servicio se utiliza fuera del controlador.
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El identificador del expediente debe ser positivo");
        }

        if (solicitud == null) {
            throw new IllegalArgumentException("Los datos de actualización son obligatorios");
        }

        var errores = validator.validate(solicitud);

        if (!errores.isEmpty()) {
            /*
             * Ordenamos los mensajes para obtener una respuesta estable
             * cuando existen varios campos inválidos.
             */
            String mensaje =
                    errores.stream()
                            .map(error -> error.getPropertyPath() + ": " + error.getMessage())
                            .sorted()
                            .collect(java.util.stream.Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }

        ExpedienteMedico existente =
                expedienteMedicoRepository
                        .findById(id)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Expediente no encontrado"));

        // Copiamos exclusivamente los campos permitidos por el DTO.
        existente.setDescripcion(solicitud.descripcion());
        existente.setDiagnostico(solicitud.diagnostico());
        existente.setTratamiento(solicitud.tratamiento());

        /*
         * Conservamos ID, fecha original, mascota y veterinario asignado.
         * También se mantienen las relaciones con vacunas y otros registros.
         */
        return expedienteMedicoRepository.save(existente);
    }
}
