package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.ServicioClinica;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

/**
 * Pruebas de persistencia del catálogo con H2. Cada prueba se revierte automáticamente al
 * finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ServicioClinicaRepositoryTest {

    @Autowired private ServicioClinicaRepository repositorio;

    @Autowired private TestEntityManager entityManager;

    @Test
    void guardaYRecuperaLosDatosDelServicio() {
        ServicioClinica guardado = guardar("Consulta general", "15000.50", true);

        Long id = guardado.getId();
        limpiarCache();

        ServicioClinica recuperado = repositorio.findById(id).orElseThrow();

        assertAll(
                () -> assertEquals("Consulta general", recuperado.getNombre()),
                () -> assertEquals("Servicio de prueba", recuperado.getDescripcion()),
                () -> assertEquals(new BigDecimal("15000.50"), recuperado.getPrecio()),
                () -> assertEquals(Boolean.TRUE, recuperado.getActivo()));
    }

    @Test
    void buscaElNombreSinDistinguirMayusculas() {
        ServicioClinica guardado = guardar("Consulta General", "15000.00", true);

        Long id = guardado.getId();
        limpiarCache();

        assertTrue(repositorio.existsByNombreIgnoreCase("CONSULTA GENERAL"));

        ServicioClinica recuperado =
                repositorio.findByNombreIgnoreCase("consulta general").orElseThrow();

        assertEquals(id, recuperado.getId());
    }

    @Test
    void nombreInexistenteDevuelveAusencia() {
        guardar("Consulta general", "15000.00", true);
        limpiarCache();

        assertAll(
                () -> assertFalse(repositorio.existsByNombreIgnoreCase("Vacunacion")),
                () -> assertTrue(repositorio.findByNombreIgnoreCase("Vacunacion").isEmpty()));
    }

    @Test
    void laBaseRechazaUnNombreExactamenteDuplicado() {
        guardar("Consulta general", "15000.00", true);

        ServicioClinica duplicado =
                ServicioClinica.builder()
                        .nombre("Consulta general")
                        .descripcion("Otro servicio")
                        .precio(new BigDecimal("20000.00"))
                        .activo(true)
                        .build();

        /*
         * Guarda directamente por repositorio.
         * La columna única debe impedir el duplicado incluso
         * sin la comprobación previa del servicio.
         */
        assertThrows(
                DataIntegrityViolationException.class, () -> repositorio.saveAndFlush(duplicado));
    }

    @Test
    void listaSoloServiciosActivosOrdenadosPorNombre() {
        ServicioClinica vacunacion = guardar("Vacunacion", "12000.00", true);

        ServicioClinica consulta = guardar("Consulta general", "15000.00", true);

        guardar("Desparasitacion", "8000.00", false);

        limpiarCache();

        List<ServicioClinica> resultado = repositorio.findByActivoTrueOrderByNombreAscIdAsc();

        assertEquals(
                List.of(consulta.getId(), vacunacion.getId()),
                resultado.stream().map(ServicioClinica::getId).toList());

        assertTrue(
                resultado.stream().allMatch(servicio -> Boolean.TRUE.equals(servicio.getActivo())));
    }

    @Test
    void servicioDesactivadoPermaneceConsultablePeroSaleDelCatalogoActivo() {
        ServicioClinica servicio = guardar("Consulta general", "15000.00", true);

        Long id = servicio.getId();

        servicio.setActivo(false);
        repositorio.saveAndFlush(servicio);
        entityManager.clear();

        assertTrue(repositorio.findByActivoTrueOrderByNombreAscIdAsc().isEmpty());

        ServicioClinica recuperado = repositorio.findById(id).orElseThrow();

        assertEquals(Boolean.FALSE, recuperado.getActivo());
    }

    @Test
    void sinServiciosDevuelveCatalogoVacio() {
        assertTrue(repositorio.findByActivoTrueOrderByNombreAscIdAsc().isEmpty());
    }

    // Construye y guarda servicios válidos para las consultas.
    private ServicioClinica guardar(String nombre, String precio, boolean activo) {
        return repositorio.saveAndFlush(
                ServicioClinica.builder()
                        .nombre(nombre)
                        .descripcion("Servicio de prueba")
                        .precio(new BigDecimal(precio))
                        .activo(activo)
                        .build());
    }

    private void limpiarCache() {
        // Fuerza escrituras y comprueba lecturas desde la base.
        entityManager.flush();
        entityManager.clear();
    }
}
