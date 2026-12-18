package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.*;

import java.util.List;

/** Verifica enlaces dinámicos y su adaptación al rol sin consultar una base de datos. */
class ExpedienteMedicoModelAssemblerTest {
    private final ExpedienteMedicoModelAssembler assembler = new ExpedienteMedicoModelAssembler(new com.petsalud.backendpetsalud.security.IdentidadActual());

    @BeforeEach
    void prepararPeticion() {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("api.petsalud.test");
        request.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiarContextos() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    private void autenticar(String rol) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "usuario",
                                "no-utilizada",
                                List.of(new SimpleGrantedAuthority(rol))));
    }

    private ExpedienteMedico registro() {
        Mascota mascota = new Mascota();
        mascota.setId(25L);
        return ExpedienteMedico.builder().id(18L).mascota(mascota).build();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"VETERINARIO", "ADMIN"})
    void personalRecibeCuatroEnlacesConIdsYServidorDinamicos(String rol) {
        autenticar(rol);
        var registro = registro();
        var modelo = assembler.toModel(registro);
        assertSame(registro, modelo.getContent());
        assertEquals(4, modelo.getLinks().toList().size());
        assertEquals(
                "https://api.petsalud.test/api/expedientes/18",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/mascotas/25",
                modelo.getRequiredLink("mascota").getHref());
        assertEquals(
                "https://api.petsalud.test/api/expedientes/mascota/25",
                modelo.getRequiredLink("historial-mascota").getHref());
        assertEquals(
                "https://api.petsalud.test/api/citas/mascota/25",
                modelo.getRequiredLink("citas-mascota").getHref());
    }

    @Test
    void clienteNoRecibeElEnlaceIndividualReservadoAlPersonal() {
        autenticar("CLIENTE");
        var modelo = assembler.toModel(registro());
        assertFalse(modelo.hasLink("self"));
        assertEquals(3, modelo.getLinks().toList().size());
        assertTrue(modelo.hasLink("mascota"));
        assertTrue(modelo.hasLink("historial-mascota"));
        assertTrue(modelo.hasLink("citas-mascota"));
    }

    @Test
    void sinIdentidadNoPublicaElEnlaceIndividual() {
        assertFalse(assembler.toModel(registro()).hasLink("self"));
    }

    @Test
    void sinMascotaNoInventaEnlacesRelacionados() {
        autenticar("VETERINARIO");
        var modelo = assembler.toModel(ExpedienteMedico.builder().id(18L).build());
        assertTrue(modelo.hasLink("self"));
        assertEquals(1, modelo.getLinks().toList().size());
    }

    @Test
    void idsAusentesNoGeneranRutasIncompletas() {
        autenticar("VETERINARIO");
        var modelo = assembler.toModel(ExpedienteMedico.builder().mascota(new Mascota()).build());
        assertTrue(modelo.getLinks().isEmpty());
    }
}
