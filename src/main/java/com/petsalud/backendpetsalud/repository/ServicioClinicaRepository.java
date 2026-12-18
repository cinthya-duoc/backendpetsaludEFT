package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.entity.ServicioClinica;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Persistencia del catálogo de servicios de la clínica. */
public interface ServicioClinicaRepository extends JpaRepository<ServicioClinica, Long> {

    // Permite comprobar nombres repetidos sin distinguir mayúsculas.
    boolean existsByNombreIgnoreCase(String nombre);

    Optional<ServicioClinica> findByNombreIgnoreCase(String nombre);

    // Catálogo disponible para nuevas atenciones.
    List<ServicioClinica> findByActivoTrueOrderByNombreAscIdAsc();
}
