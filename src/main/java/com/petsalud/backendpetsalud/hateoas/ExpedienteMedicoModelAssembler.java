package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.CitaController;
import com.petsalud.backendpetsalud.controller.ExpedienteMedicoController;
import com.petsalud.backendpetsalud.controller.MascotaController;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import com.petsalud.backendpetsalud.security.IdentidadActual;
import org.springframework.stereotype.Component;

/**
 * Añade enlaces acordes con los permisos del solicitante. Los destinos conservan sus controles de
 * autenticación y propiedad.
 */
@Component
public class ExpedienteMedicoModelAssembler
        implements RepresentationModelAssembler<ExpedienteMedico, EntityModel<ExpedienteMedico>> {

    private final IdentidadActual identidad;

    public ExpedienteMedicoModelAssembler(IdentidadActual identidad) {
        this.identidad = identidad;
    }

    @Override
    public EntityModel<ExpedienteMedico> toModel(ExpedienteMedico expediente) {
        EntityModel<ExpedienteMedico> modelo = EntityModel.of(expediente);
        // El cliente consulta el historial, pero no el expediente individual.
        boolean esPersonal = identidad.tieneAlguno("VETERINARIO", "ADMIN");

        if (esPersonal && expediente.getId() != null) {
            modelo.add(
                    linkTo(
                                    methodOn(ExpedienteMedicoController.class)
                                            .obtenerRegistroPorId(expediente.getId()))
                            .withSelfRel());
        }

        // Evita enlaces incompletos cuando la mascota o su identificador están ausentes.
        if (expediente.getMascota() != null && expediente.getMascota().getId() != null) {
            Long mascotaId = expediente.getMascota().getId();
            modelo.add(
                    linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                            .withRel("mascota"),
                    linkTo(
                                    methodOn(ExpedienteMedicoController.class)
                                            .listarRegistrosPorMascota(mascotaId))
                            .withRel("historial-mascota"),
                    linkTo(methodOn(CitaController.class).listarCitasPorMascota(mascotaId))
                            .withRel("citas-mascota"));
        }
        return modelo;
    }
}
