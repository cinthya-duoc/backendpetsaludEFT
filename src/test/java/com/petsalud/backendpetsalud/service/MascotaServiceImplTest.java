package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class MascotaServiceImplTest {

    @Mock private MascotaRepository mascotaRepository;

    @Mock private UsuarioRepository usuarioRepository;

    // Probamos el servicio real con persistencia simulada.
    @InjectMocks private MascotaServiceImpl mascotaService;

    @Test
    void registraLaMascotaConElPropietarioSolicitado() {
        Usuario propietario = new Usuario();
        propietario.setId(3L);
        propietario.setRol(Rol.CLIENTE);

        Mascota mascota = new Mascota();
        mascota.setNombre("Luna");
        mascota.setEspecie("Canino");

        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(propietario));

        when(mascotaRepository.save(any(Mascota.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Mascota resultado = mascotaService.registrarMascota(mascota, 3L);

        // Inspeccionamos la asociación enviada al repositorio.
        ArgumentCaptor<Mascota> captor = ArgumentCaptor.forClass(Mascota.class);

        verify(mascotaRepository).save(captor.capture());

        Mascota guardada = captor.getValue();

        assertAll(
                () -> assertSame(mascota, resultado),
                () -> assertSame(propietario, guardada.getPropietario()),
                () -> assertEquals("Luna", guardada.getNombre()),
                () -> assertEquals("Canino", guardada.getEspecie()));

        verify(usuarioRepository).findById(3L);
    }

    @Test
    void rechazaElRegistroCuandoElPropietarioNoExiste() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        Mascota mascota = new Mascota();
        mascota.setNombre("Luna");
        mascota.setEspecie("Canino");

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> mascotaService.registrarMascota(mascota, 99L));

        assertEquals("Propietario no encontrado", error.getMessage());

        // Sin propietario existente, no debe guardar ni asignar la relación.
        verifyNoInteractions(mascotaRepository);
        assertNull(mascota.getPropietario());
    }

    @Test
    void actualizaLosDatosSinCambiarPropietarioNiRelaciones() {
        Usuario propietario = new Usuario();
        propietario.setId(3L);

        Mascota existente = new Mascota();
        existente.setId(2L);
        existente.setNombre("Luna");
        existente.setEspecie("Canino");
        existente.setPropietario(propietario);

        Cita cita = new Cita();
        cita.setMascota(existente);

        ExpedienteMedico expediente = new ExpedienteMedico();
        expediente.setMascota(existente);

        List<Cita> citas = List.of(cita);
        List<ExpedienteMedico> expedientes = List.of(expediente);

        existente.setCitas(citas);
        existente.setExpedientesMedicos(expedientes);

        Mascota cambios = new Mascota();
        cambios.setNombre("Lunita");
        cambios.setEspecie("Canino");
        cambios.setRaza("Mestizo");
        cambios.setFechaNacimiento(LocalDate.of(2020, 5, 10));
        cambios.setSexo("Hembra");

        // Intentamos incluir otro propietario en los datos recibidos.
        Usuario otroPropietario = new Usuario();
        otroPropietario.setId(5L);
        cambios.setPropietario(otroPropietario);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(existente));
        when(mascotaRepository.save(any(Mascota.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Mascota resultado = mascotaService.actualizarMascota(2L, cambios);

        ArgumentCaptor<Mascota> captor = ArgumentCaptor.forClass(Mascota.class);

        verify(mascotaRepository).save(captor.capture());
        Mascota guardada = captor.getValue();

        assertAll(
                () -> assertSame(existente, resultado),
                () -> assertEquals(2L, guardada.getId()),
                () -> assertEquals("Lunita", guardada.getNombre()),
                () -> assertEquals("Canino", guardada.getEspecie()),
                () -> assertEquals("Mestizo", guardada.getRaza()),
                () -> assertEquals(LocalDate.of(2020, 5, 10), guardada.getFechaNacimiento()),
                () -> assertEquals("Hembra", guardada.getSexo()),
                () -> assertSame(propietario, guardada.getPropietario()),
                () -> assertSame(citas, guardada.getCitas()),
                () -> assertSame(expedientes, guardada.getExpedientesMedicos()),
                () -> assertSame(guardada, cita.getMascota()),
                () -> assertSame(guardada, expediente.getMascota()));
    }

    @Test
    void rechazaLaActualizacionDeUnaMascotaInexistente() {
        when(mascotaRepository.findById(99L)).thenReturn(Optional.empty());

        Mascota cambios = new Mascota();
        cambios.setNombre("Lunita");
        cambios.setEspecie("Canino");

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> mascotaService.actualizarMascota(99L, cambios));

        assertEquals("Mascota no encontrada", error.getMessage());

        // Una actualización sin mascota existente no debe guardar datos.
        verify(mascotaRepository, never()).save(any(Mascota.class));
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void obtieneUnaMascotaExistente() {
        Mascota mascota = new Mascota();
        mascota.setId(2L);
        mascota.setNombre("Luna");

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));

        Optional<Mascota> resultado = mascotaService.obtenerMascotaPorId(2L);

        assertTrue(resultado.isPresent());
        assertSame(mascota, resultado.orElseThrow());
        verify(mascotaRepository).findById(2L);
    }

    @Test
    void devuelveOptionalVacioCuandoLaMascotaNoExiste() {
        when(mascotaRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<Mascota> resultado = mascotaService.obtenerMascotaPorId(99L);

        assertTrue(resultado.isEmpty());
        verify(mascotaRepository).findById(99L);
    }

    @Test
    void listaLasMascotasDelPropietarioSolicitado() {
        Usuario propietario = new Usuario();
        propietario.setId(3L);

        Mascota primera = new Mascota();
        primera.setId(2L);
        primera.setPropietario(propietario);

        Mascota segunda = new Mascota();
        segunda.setId(6L);
        segunda.setPropietario(propietario);

        List<Mascota> mascotas = List.of(primera, segunda);

        when(mascotaRepository.findByPropietarioId(3L)).thenReturn(mascotas);

        List<Mascota> resultado = mascotaService.listarMascotasPorPropietario(3L);

        // El servicio debe consultar usando el propietario solicitado.
        assertSame(mascotas, resultado);
        assertEquals(2, resultado.size());
        verify(mascotaRepository).findByPropietarioId(3L);
    }

    @Test
    void devuelveListaVaciaCuandoElPropietarioNoTieneMascotas() {
        when(mascotaRepository.findByPropietarioId(3L)).thenReturn(List.of());

        List<Mascota> resultado = mascotaService.listarMascotasPorPropietario(3L);

        assertTrue(resultado.isEmpty());
        verify(mascotaRepository).findByPropietarioId(3L);
    }

    @Test
    void delegaLaEliminacionDeLaMascotaAlRepositorio() {
        when(mascotaRepository.existsById(2L)).thenReturn(true);
        mascotaService.eliminarMascota(2L);

        // Comprueba la delegación; no ejecuta un borrado real ni sus cascadas.
        verify(mascotaRepository).deleteById(2L);
        verifyNoInteractions(usuarioRepository);
    }
}
