package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.CitaController;
import com.petsalud.backendpetsalud.controller.ExpedienteMedicoController;
import com.petsalud.backendpetsalud.controller.MascotaController;
import com.petsalud.backendpetsalud.entity.Mascota;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

/**
 * Construye la representación de una mascota con enlaces de navegación. Conserva los datos de la
 * entidad y añade relaciones con recursos existentes.
 */
@Component
public class MascotaModelAssembler
        implements RepresentationModelAssembler<Mascota, EntityModel<Mascota>> {

    @Override
    public EntityModel<Mascota> toModel(Mascota mascota) {

        // Un recurso sin ID aún no tiene rutas individuales navegables.
        if (mascota.getId() == null) return EntityModel.of(mascota);

        // self identifica la dirección de consulta de esta mascota.
        return EntityModel.of(
                mascota,
                linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascota.getId()))
                        .withSelfRel(),

                // Permite consultar las citas asociadas a esta mascota.
                linkTo(methodOn(CitaController.class).listarCitasPorMascota(mascota.getId()))
                        .withRel("citas"),

                // Enlaza al historial, sin asumir que existe un expediente
                // específico ni confundir su identificador con el de la mascota.
                linkTo(
                                methodOn(ExpedienteMedicoController.class)
                                        .listarRegistrosPorMascota(mascota.getId()))
                        .withRel("expedientes"));
    }
}
