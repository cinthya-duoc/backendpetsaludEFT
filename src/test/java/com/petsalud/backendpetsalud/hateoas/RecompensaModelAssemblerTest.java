package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;

/** Comprueba que los enlaces usan el servidor y los identificadores reales. */
class RecompensaModelAssemblerTest {
    private final RecompensaModelAssembler assembler = new RecompensaModelAssembler();

    @BeforeEach
    void prepararPeticion() {
        var request = new MockHttpServletRequest();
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
    void construyeEnlacesSinModificarLosPuntos() {
        var recompensa =
                Recompensa.builder()
                        .id(18L)
                        .puntos(150)
                        .usuario(Usuario.builder().id(42L).build())
                        .build();
        var modelo = assembler.toModel(recompensa);
        assertSame(recompensa, modelo.getContent());
        assertEquals(150, recompensa.getPuntos());
        assertEquals(
                "https://api.petsalud.test/api/recompensas/18",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/recompensas/usuario/42",
                modelo.getRequiredLink("recompensas-usuario").getHref());
        assertEquals(
                "https://api.petsalud.test/api/usuarios/42",
                modelo.getRequiredLink("usuario").getHref());
    }

    @Test
    void omiteEnlacesDeUsuarioAusente() {
        assertEquals(
                1,
                assembler.toModel(Recompensa.builder().id(18L).build()).getLinks().toList().size());
    }

    @Test
    void omiteEnlacesDeUsuarioSinIdentificador() {
        assertEquals(
                1,
                assembler
                        .toModel(Recompensa.builder().id(18L).usuario(new Usuario()).build())
                        .getLinks()
                        .toList()
                        .size());
    }

    @Test
    void saldoAgotadoOcultaCanje() {
        assertFalse(
                assembler
                        .toModel(Recompensa.builder().id(1L).puntos(0).build())
                        .hasLink("canjear"));
    }
}
