package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.CitaRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class CitaServiceImpl implements CitaService {

    @Autowired private CitaRepository citaRepository;

    @Autowired private MascotaRepository mascotaRepository;

    @Autowired private UsuarioRepository usuarioRepository;

    @Override
    @Transactional
    public Cita agendarCita(
            Long mascotaId, Long veterinarioId, LocalDateTime fechaHora, String motivo) {
        // Validamos antes de consultar los repositorios.
        if (fechaHora == null || fechaHora.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "La fecha de la cita es obligatoria y no puede estar en el pasado");
        }

        Mascota mascota =
                mascotaRepository
                        .findById(mascotaId)
                        .orElseThrow(() -> new IllegalArgumentException("Mascota no encontrada"));

        // La mascota debe estar vinculada a un propietario registrado.
        if (mascota.getPropietario() == null || mascota.getPropietario().getId() == null) {
            throw new IllegalArgumentException("La mascota debe tener un propietario registrado");
        }

        usuarioRepository
                .findById(mascota.getPropietario().getId())
                .orElseThrow(() -> new IllegalArgumentException("Propietario no encontrado"));

        /*
         * El bloqueo se conserva hasta finalizar la transacción.
         * Dos solicitudes para este veterinario comprobarán la agenda por turno.
         */
        Usuario veterinario =
                usuarioRepository
                        .buscarParaBloquearAgenda(veterinarioId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Veterinario no encontrado"));

        if (veterinario.getRol() != Rol.VETERINARIO) {
            throw new IllegalArgumentException("El usuario asignado debe tener rol VETERINARIO");
        }

        // Comprobamos la disponibilidad después de bloquear la agenda.
        boolean horarioOcupado =
                !citaRepository
                        .buscarCitasQueOcupanHorario(veterinarioId, fechaHora, null)
                        .isEmpty();

        if (horarioOcupado) {
            throw new IllegalArgumentException("El veterinario ya tiene una cita en ese horario");
        }

        Cita cita =
                Cita.builder()
                        .mascota(mascota)
                        .veterinario(veterinario)
                        .fechaHora(fechaHora)
                        .motivo(motivo)
                        .estado("Agendada")
                        .build();

        // La comprobación y el guardado pertenecen a la misma transacción.
        return citaRepository.save(cita);
    }

    @Override
    public Optional<Cita> obtenerCitaPorId(Long id) {
        return citaRepository.findById(id);
    }

    @Override
    @Transactional
    public Cita actualizarEstadoCita(Long id, String nuevoEstado) {
        // Rechazamos estados desconocidos antes de consultar la base.
        boolean estadoPermitido =
                "Agendada".equals(nuevoEstado)
                        || "Cancelada".equals(nuevoEstado)
                        || "Completada".equals(nuevoEstado);

        if (!estadoPermitido) {
            throw new IllegalArgumentException("Estado de cita no permitido");
        }

        // Consultamos el identificador sin cargar todavía la entidad Cita.
        Long veterinarioId =
                citaRepository
                        .buscarVeterinarioIdPorCitaId(id)
                        .orElseThrow(() -> new IllegalArgumentException("Cita no encontrada"));

        /*
         * Mismo orden que al reservar: primero bloqueamos al veterinario.
         * Así los cambios de estado se coordinan con las nuevas reservas.
         */
        usuarioRepository
                .buscarParaBloquearAgenda(veterinarioId)
                .orElseThrow(() -> new IllegalArgumentException("Veterinario no encontrado"));

        // Luego bloqueamos y leemos la cita que vamos a modificar.
        Cita cita =
                citaRepository
                        .buscarParaRegistrarServicio(id)
                        .orElseThrow(() -> new IllegalArgumentException("Cita no encontrada"));

        /*
         * Agendada y Completada ocupan el horario.
         * Cancelada lo libera.
         *
         * Antes de reactivar una cita, comprobamos que otra no haya
         * utilizado el horario mientras estaba cancelada.
         */
        if (!"Cancelada".equals(nuevoEstado)) {
            boolean horarioOcupado =
                    !citaRepository
                            .buscarCitasQueOcupanHorario(
                                    veterinarioId, cita.getFechaHora(), cita.getId())
                            .isEmpty();

            if (horarioOcupado) {
                throw new IllegalArgumentException(
                        "El veterinario ya tiene una cita en ese horario");
            }
        }

        // Solo modificamos el estado después de superar las comprobaciones.
        cita.setEstado(nuevoEstado);
        return citaRepository.save(cita);
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void cancelarCita(Long id) {
        // No dependemos del comportamiento silencioso de deleteById ante IDs ausentes.
        if (!citaRepository.existsById(id)) {
            throw new com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException(
                    "Recurso no encontrado");
        }
        citaRepository.deleteById(id);
    }

    @Override
    public List<Cita> listarCitasPorMascota(Long mascotaId) {
        return citaRepository.findByMascotaId(mascotaId);
    }

    @Override
    public List<Cita> listarCitasPorVeterinario(Long veterinarioId) {
        return citaRepository.findByVeterinarioId(veterinarioId);
    }

    @Override
    public List<Cita> listarCitasEntreFechas(LocalDateTime inicio, LocalDateTime fin) {
        return citaRepository.findByFechaHoraBetween(inicio, fin);
    }

    @Override
    public List<Cita> listarTodasLasCitas() {
        // findAll ya está disponible mediante JpaRepository.
        return citaRepository.findAll();
    }
}
