package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.CitaController;
import com.petsalud.backendpetsalud.controller.ExpedienteMedicoController;
import com.petsalud.backendpetsalud.controller.MascotaController;
import com.petsalud.backendpetsalud.entity.Cita;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

/**
 * Añade enlaces de consulta a una cita. Cada destino mantiene sus comprobaciones de autenticación y
 * propiedad.
 */
@Component
public class CitaModelAssembler implements RepresentationModelAssembler<Cita, EntityModel<Cita>> {

    @Override
    public EntityModel<Cita> toModel(Cita cita) {

        // Toda cita persistida dispone de su enlace de consulta.
        EntityModel<Cita> modelo =
                EntityModel.of(
                        cita,
                        linkTo(methodOn(CitaController.class).obtenerCitaPorId(cita.getId()))
                                .withSelfRel());

        // Solo generamos enlaces relacionados si existe un ID de mascota.
        // Evitamos publicar rutas incompletas con un identificador nulo.
        if (cita.getMascota() != null && cita.getMascota().getId() != null) {

            Long mascotaId = cita.getMascota().getId();

            modelo.add(
                    linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                            .withRel("mascota"),
                    linkTo(methodOn(CitaController.class).listarCitasPorMascota(mascotaId))
                            .withRel("citas-mascota"),
                    linkTo(
                                    methodOn(ExpedienteMedicoController.class)
                                            .listarRegistrosPorMascota(mascotaId))
                            .withRel("expedientes-mascota"));
        }

        return modelo;
    }
}
