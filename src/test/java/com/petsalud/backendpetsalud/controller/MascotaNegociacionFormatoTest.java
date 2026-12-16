package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.exception.GlobalExceptionHandler;
import com.petsalud.backendpetsalud.hateoas.MascotaModelAssembler;
import com.petsalud.backendpetsalud.service.MascotaService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

/** Comprueba la negociación de formato de MVC; no sustituye las pruebas de seguridad. */
class MascotaNegociacionFormatoTest {
    private ServicioRegistroDePrueba servicio;
    private MockMvc mvc;
    private static final String BODY =
            """
            {"nombre":"Luna HATEOAS","especie":"Canino","raza":"Mestizo",
             "fechaNacimiento":"2020-05-10","sexo":"Hembra"}
            """;

    @BeforeEach
    void preparar() {
        servicio = new ServicioRegistroDePrueba();
        MascotaController controller = new MascotaController();
        ReflectionTestUtils.setField(controller, "mascotaService", servicio);
        ReflectionTestUtils.setField(
                controller, "mascotaModelAssembler", new MascotaModelAssembler());
        mvc =
                MockMvcBuilders.standaloneSetup(controller)
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
    }

    @Test
    void rechazaAcceptJsonCon406SinRegistrarLaMascota() throws Exception {
        mvc.perform(
                        post("/api/mascotas/propietario/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.path").value("/api/mascotas/propietario/3"));
        assertEquals(0, servicio.registros);
    }

    @Test
    void aceptaHalYRegistraUnaSolaVez() throws Exception {
        mvc.perform(
                        post("/api/mascotas/propietario/3")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept("application/hal+json")
                                .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$.id").value(10));
        assertEquals(1, servicio.registros);
        assertEquals(3L, servicio.propietarioId);
    }

    // Doble local sin persistencia: registra si MVC llegó a ejecutar la operación.
    static class ServicioRegistroDePrueba implements MascotaService {
        int registros;
        Long propietarioId;

        public Mascota registrarMascota(Mascota mascota, Long propietarioId) {
            registros++;
            this.propietarioId = propietarioId;
            mascota.setId(10L);
            return mascota;
        }

        public Optional<Mascota> obtenerMascotaPorId(Long id) {
            throw new AssertionError("Consulta inesperada");
        }

        public Mascota actualizarMascota(Long id, Mascota mascota) {
            throw new AssertionError("Actualización inesperada");
        }

        public void eliminarMascota(Long id) {
            throw new AssertionError("Eliminación inesperada");
        }

        public List<Mascota> listarMascotasPorPropietario(Long id) {
            throw new AssertionError("Listado inesperado");
        }
    }
}
