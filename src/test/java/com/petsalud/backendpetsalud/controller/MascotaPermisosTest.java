package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.MascotaModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.MascotaService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

@SpringJUnitConfig(MascotaPermisosTest.Config.class)
class MascotaPermisosTest {

    @Configuration
    @EnableMethodSecurity
    @Import({MascotaController.class, MascotaModelAssembler.class})
    static class Config {}

    // Activamos las reglas reales de @PreAuthorize.
    @Autowired private MascotaController controlador;

    @MockBean private MascotaService mascotaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeActualizarSuMascota() {
        Mascota cambios = mascotaValida();

        when(propiedad.esDuenoDeMascota(eq(2L), any())).thenReturn(true);
        when(mascotaService.actualizarMascota(2L, cambios)).thenReturn(cambios);

        var respuesta = controlador.actualizarMascota(2L, cambios);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertSame(cambios, respuesta.getBody().getContent());

        verify(propiedad).esDuenoDeMascota(eq(2L), any());
        verify(mascotaService).actualizarMascota(2L, cambios);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeActualizarUnaMascotaAjena() {
        Mascota cambios = mascotaValida();

        when(propiedad.esDuenoDeMascota(eq(2L), any())).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controlador.actualizarMascota(2L, cambios));

        // La solicitud debe rechazarse antes de modificar datos.
        verifyNoInteractions(mascotaService);
        verify(propiedad).esDuenoDeMascota(eq(2L), any());
    }

    private Mascota mascotaValida() {
        Mascota mascota = new Mascota();

        // Representa una mascota persistida, necesaria para construir sus enlaces.
        mascota.setId(2L);
        mascota.setNombre("Luna");
        mascota.setEspecie("Canino");

        return mascota;
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeEliminarUnaMascota() {
        assertThrows(AccessDeniedException.class, () -> controlador.eliminarMascota(2L));

        // Incluso el dueño debe respetar la restricción de eliminación.
        verifyNoInteractions(mascotaService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoNoPuedeEliminarUnaMascota() {
        assertThrows(AccessDeniedException.class, () -> controlador.eliminarMascota(2L));

        verifyNoInteractions(mascotaService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeEliminarUnaMascota() {
        var respuesta = controlador.eliminarMascota(2L);

        assertEquals(HttpStatus.NO_CONTENT, respuesta.getStatusCode());
        assertNull(respuesta.getBody());

        // Verificamos que la operación autorizada llegue al servicio.
        verify(mascotaService).eliminarMascota(2L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeRegistrarUnaMascotaASuNombre() {
        Mascota mascota = mascotaValida();

        // La comprobación de identidad reconoce al propietario solicitado.
        when(propiedad.esUsuario(eq(3L), any())).thenReturn(true);
        when(mascotaService.registrarMascota(mascota, 3L)).thenReturn(mascota);

        var respuesta = controlador.registrarMascota(3L, mascota);

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertSame(mascota, respuesta.getBody().getContent());

        verify(propiedad).esUsuario(eq(3L), any());
        verify(mascotaService).registrarMascota(mascota, 3L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarUnaMascotaParaOtraPersona() {
        Mascota mascota = mascotaValida();

        when(propiedad.esUsuario(eq(5L), any())).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controlador.registrarMascota(5L, mascota));

        // No debe registrarse la mascota tras el rechazo.
        verifyNoInteractions(mascotaService);
        verify(propiedad).esUsuario(eq(5L), any());
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoPuedeConsultarUnaMascotaExistente() {
        Mascota mascota = mascotaValida();
        mascota.setId(2L);

        when(mascotaService.obtenerMascotaPorId(2L)).thenReturn(Optional.of(mascota));

        var respuesta = controlador.obtenerMascotaPorId(2L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertSame(mascota, respuesta.getBody().getContent());
        verify(mascotaService).obtenerMascotaPorId(2L);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoRecibeNotFoundParaUnaMascotaInexistente() {
        when(mascotaService.obtenerMascotaPorId(99L)).thenReturn(Optional.empty());

        var respuesta = controlador.obtenerMascotaPorId(99L);

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        assertNull(respuesta.getBody());
        verify(mascotaService).obtenerMascotaPorId(99L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeListarSusMascotas() {
        List<Mascota> mascotas = List.of(mascotaValida());

        when(propiedad.esUsuario(eq(3L), any())).thenReturn(true);
        when(mascotaService.listarMascotasPorPropietario(3L)).thenReturn(mascotas);

        var respuesta = controlador.listarMascotasPorPropietario(3L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());

        // La colección contiene modelos HAL; comparamos sus datos con los del servicio.
        var datos =
                respuesta.getBody().getContent().stream()
                        .map(modelo -> modelo.getContent())
                        .toList();
        assertEquals(mascotas, datos);
        assertTrue(respuesta.getBody().hasLink("self"));

        verify(propiedad).esUsuario(eq(3L), any());
        verify(mascotaService).listarMascotasPorPropietario(3L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeListarLasMascotasDeOtraPersona() {
        when(propiedad.esUsuario(eq(5L), any())).thenReturn(false);

        assertThrows(
                AccessDeniedException.class, () -> controlador.listarMascotasPorPropietario(5L));

        // No deben consultarse los datos del propietario ajeno.
        verifyNoInteractions(mascotaService);
        verify(propiedad).esUsuario(eq(5L), any());
    }

    @BeforeEach
    void prepararContextoHttp() {
        // Los enlaces necesitan una petición para determinar servidor y ruta base.
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarContextoHttp() {
        // Evita compartir la petición simulada entre pruebas.
        RequestContextHolder.resetRequestAttributes();
    }
}
