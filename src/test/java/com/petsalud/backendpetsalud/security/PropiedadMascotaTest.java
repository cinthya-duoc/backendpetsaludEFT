package com.petsalud.backendpetsalud.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.MascotaRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class PropiedadMascotaTest {

    @Mock private MascotaRepository mascotaRepository;

    // Ejecutamos Propiedad real con el repositorio simulado.
    @InjectMocks private Propiedad propiedad;

    @Test
    void reconoceAlPropietarioDeLaMascota() {
        Mascota mascota = mascotaConPropietario(3L);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        assertTrue(propiedad.esDuenoDeMascota(2L, autenticacionDe(3L)));
        verify(mascotaRepository).findById(2L);
    }

    @Test
    void rechazaAUnClienteDistintoDelPropietario() {
        Mascota mascota = mascotaConPropietario(3L);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        assertFalse(propiedad.esDuenoDeMascota(2L, autenticacionDe(5L)));
    }

    @Test
    void rechazaUnaMascotaInexistente() {
        when(mascotaRepository.findById(99L)).thenReturn(Optional.empty());

        assertFalse(propiedad.esDuenoDeMascota(99L, autenticacionDe(3L)));
    }

    @Test
    void rechazaUnaMascotaSinPropietario() {
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        assertFalse(propiedad.esDuenoDeMascota(2L, autenticacionDe(3L)));
    }

    @Test
    void rechazaUnaSolicitudSinIdentidad() {
        assertFalse(propiedad.esDuenoDeMascota(2L, null));

        // Sin identidad, no debe consultar datos de mascotas.
        verifyNoInteractions(mascotaRepository);
    }

    private Mascota mascotaConPropietario(Long propietarioId) {
        Usuario propietario = new Usuario();
        propietario.setId(propietarioId);

        Mascota mascota = new Mascota();
        mascota.setId(2L);
        mascota.setPropietario(propietario);

        return mascota;
    }

    private Authentication autenticacionDe(Long usuarioId) {
        Usuario usuario = new Usuario();
        usuario.setId(usuarioId);
        usuario.setRol(Rol.CLIENTE);

        // Usamos el mismo tipo de identidad que reconoce Propiedad.
        UsuarioDetails identidad = new UsuarioDetails(usuario);

        return UsernamePasswordAuthenticationToken.authenticated(
                identidad, null, identidad.getAuthorities());
    }
}
