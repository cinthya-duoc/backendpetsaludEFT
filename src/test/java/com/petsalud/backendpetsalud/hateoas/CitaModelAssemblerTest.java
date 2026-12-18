package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;

import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;

/** Valida los destinos y que no se publiquen enlaces con una mascota sin ID. */
class CitaModelAssemblerTest {
    private final CitaModelAssembler assembler = new CitaModelAssembler();

    @BeforeEach
    void prepararPeticion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("api.petsalud.test");
        request.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void conservaLaCitaYGeneraEnlacesConSusIdentificadoresReales() {
        // IDs distintos a los ejemplos del contrato para detectar valores fijos.
        Mascota mascota = new Mascota();
        mascota.setId(25L);
        Cita cita = Cita.builder().id(18L).mascota(mascota).build();
        var modelo = assembler.toModel(cita);
        assertSame(cita, modelo.getContent());
        assertEquals(4, modelo.getLinks().toList().size());
        assertEquals(
                "https://api.petsalud.test/api/citas/18", modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/mascotas/25",
                modelo.getRequiredLink("mascota").getHref());
        assertEquals(
                "https://api.petsalud.test/api/citas/mascota/25",
                modelo.getRequiredLink("citas-mascota").getHref());
        assertEquals(
                "https://api.petsalud.test/api/expedientes/mascota/25",
                modelo.getRequiredLink("expedientes-mascota").getHref());
    }

    @Test
    void sinMascotaConservaSelfSinInventarRelaciones() {
        var modelo = assembler.toModel(Cita.builder().id(6L).build());
        assertEquals(
                "https://api.petsalud.test/api/citas/6", modelo.getRequiredLink("self").getHref());
        assertEquals(1, modelo.getLinks().toList().size());
    }

    @Test
    void mascotaSinIdentificadorNoGeneraRutasIncompletas() {
        var modelo = assembler.toModel(Cita.builder().id(6L).mascota(new Mascota()).build());
        assertTrue(modelo.hasLink("self"));
        assertEquals(1, modelo.getLinks().toList().size());
        assertFalse(modelo.hasLink("mascota"));
        assertFalse(modelo.hasLink("citas-mascota"));
        assertFalse(modelo.hasLink("expedientes-mascota"));
    }
}
