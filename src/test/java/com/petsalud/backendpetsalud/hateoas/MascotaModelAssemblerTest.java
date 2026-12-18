package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Mascota;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class MascotaModelAssemblerTest {

    private final MascotaModelAssembler assembler = new MascotaModelAssembler();

    @BeforeEach
    void prepararPeticion() {
        // Usamos un servidor distinto de localhost:8080 para comprobar
        // que los enlaces se construyen desde la petición actual.
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("api.petsalud.test");
        request.setServerPort(443);

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiarPeticion() {
        // Evita que una prueba deje su contexto HTTP a otra.
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void conservaLaMascotaYGeneraSusTresEnlaces() {
        Mascota mascota = new Mascota();
        mascota.setId(9L);
        mascota.setNombre("Lunita HATEOAS");

        var modelo = assembler.toModel(mascota);

        // El ensamblador conserva el recurso recibido.
        assertSame(mascota, modelo.getContent());

        // Verificamos relaciones, servidor e identificador del recurso.
        assertEquals(
                "https://api.petsalud.test/api/mascotas/9",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/citas/mascota/9",
                modelo.getRequiredLink("citas").getHref());
        assertEquals(
                "https://api.petsalud.test/api/expedientes/mascota/9",
                modelo.getRequiredLink("expedientes").getHref());

        assertEquals(3, modelo.getLinks().toList().size());
    }

    @Test
    void generaEnlacesConElIdentificadorDeOtraMascota() {
        Mascota mascota = new Mascota();
        mascota.setId(25L);

        var modelo = assembler.toModel(mascota);

        // Detecta enlaces que accidentalmente usen un ID fijo.
        assertEquals(
                "https://api.petsalud.test/api/mascotas/25",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/citas/mascota/25",
                modelo.getRequiredLink("citas").getHref());
        assertEquals(
                "https://api.petsalud.test/api/expedientes/mascota/25",
                modelo.getRequiredLink("expedientes").getHref());
    }
    @Test
    void mascotaSinIdentificadorNoPublicaRutasIncompletas() {
        Mascota mascota = new Mascota();
        var modelo = assembler.toModel(mascota);
        assertSame(mascota, modelo.getContent());
        assertTrue(modelo.getLinks().isEmpty());
    }
}
