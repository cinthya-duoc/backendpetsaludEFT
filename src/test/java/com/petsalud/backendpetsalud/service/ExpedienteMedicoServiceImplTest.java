package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@ExtendWith(MockitoExtension.class)
class ExpedienteMedicoServiceImplTest {

    // Simulamos la persistencia para probar el servicio sin usar MySQL.
    @Mock private ExpedienteMedicoRepository expedienteMedicoRepository;

    @Mock private MascotaRepository mascotaRepository;

    @Mock private UsuarioRepository usuarioRepository;

    // Mockito inyecta los repositorios simulados en el servicio real.
    @InjectMocks private ExpedienteMedicoServiceImpl expedienteMedicoService;

    @Test
    void guardaUnRegistroCompletoConMascotaEmpleadoYFecha() {
        // Preparación: existen la mascota y el empleado asignado.
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        Usuario empleado = new Usuario();
        empleado.setId(4L);
        empleado.setRol(com.petsalud.backendpetsalud.entity.Rol.VETERINARIO);

        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));
        when(usuarioRepository.findById(4L)).thenReturn(Optional.of(empleado));

        // El repositorio devuelve el mismo registro que recibe para guardar.
        when(expedienteMedicoRepository.save(any(ExpedienteMedico.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        // Delimitamos el momento de ejecución sin depender de una hora exacta.
        LocalDateTime antes = LocalDateTime.now();

        ExpedienteMedico resultado = expedienteMedicoService.agregarRegistro(2L, 4L, registro);

        LocalDateTime despues = LocalDateTime.now();

        // Capturamos lo enviado al repositorio para comprobar sus datos.
        ArgumentCaptor<ExpedienteMedico> captor = ArgumentCaptor.forClass(ExpedienteMedico.class);

        verify(expedienteMedicoRepository).save(captor.capture());

        ExpedienteMedico guardado = captor.getValue();

        assertAll(
                () -> assertSame(registro, resultado),
                () -> assertSame(mascota, guardado.getMascota()),
                () -> assertSame(empleado, guardado.getVeterinario()),
                () -> assertEquals("Control general", guardado.getDescripcion()),
                () -> assertEquals("Paciente saludable", guardado.getDiagnostico()),
                () -> assertEquals("Mantener controles preventivos", guardado.getTratamiento()),
                () -> assertNotNull(guardado.getFecha()));

        assertFalse(guardado.getFecha().isBefore(antes));
        assertFalse(guardado.getFecha().isAfter(despues));
    }

    @Test
    void rechazaElRegistroCuandoLaMascotaNoExiste() {
        // La mascota solicitada no está registrada.
        when(mascotaRepository.findById(99L)).thenReturn(Optional.empty());

        ExpedienteMedico registro = new ExpedienteMedico();

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> expedienteMedicoService.agregarRegistro(99L, 4L, registro));

        assertEquals("Mascota no encontrada", error.getMessage());

        // Debe detenerse antes de consultar al empleado o guardar el expediente.
        verifyNoInteractions(usuarioRepository, expedienteMedicoRepository);
    }

    @Test
    void rechazaElRegistroCuandoElEmpleadoNoExiste() {
        // La mascota existe, pero el empleado solicitado no.
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        ExpedienteMedico registro = new ExpedienteMedico();

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> expedienteMedicoService.agregarRegistro(2L, 99L, registro));

        // Conservamos el mensaje que actualmente utiliza el servicio.
        assertEquals("Veterinario no encontrado", error.getMessage());

        // Un expediente sin empleado existente nunca debe guardarse.
        verifyNoInteractions(expedienteMedicoRepository);
    }

    @Test
    void rechazaElRegistroCuandoElUsuarioAsignadoEsCliente() {
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        Usuario cliente = new Usuario();
        cliente.setId(3L);
        cliente.setRol(com.petsalud.backendpetsalud.entity.Rol.CLIENTE);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(cliente));

        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");

        // Aunque la cuenta exista, un cliente no puede ser el profesional asignado.
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> expedienteMedicoService.agregarRegistro(2L, 3L, registro));

        assertEquals("El usuario asignado debe tener rol VETERINARIO", error.getMessage());

        verifyNoInteractions(expedienteMedicoRepository);
    }

    @ParameterizedTest(name = "Rechaza profesional asignado con rol {0}")
    @EnumSource(
            value = Rol.class,
            names = {"ADMIN"})
    @NullSource
    void rechazaElRegistroConRolGerenteONulo(Rol rol) {
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        Usuario usuario = new Usuario();
        usuario.setId(4L);
        usuario.setRol(rol);

        when(mascotaRepository.findById(2L)).thenReturn(Optional.of(mascota));
        when(usuarioRepository.findById(4L)).thenReturn(Optional.of(usuario));

        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");

        // Cada ejecución comprueba un rol que no puede actuar como profesional.
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> expedienteMedicoService.agregarRegistro(2L, 4L, registro));

        assertEquals("El usuario asignado debe tener rol VETERINARIO", error.getMessage());

        // El rechazo debe ocurrir antes de guardar o asignar relaciones.
        verifyNoInteractions(expedienteMedicoRepository);
        assertNull(registro.getMascota());
        assertNull(registro.getVeterinario());
        assertNull(registro.getFecha());
    }

    @Test
    void obtieneUnRegistroExistente() {
        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setId(10L);

        when(expedienteMedicoRepository.findById(10L)).thenReturn(Optional.of(registro));

        Optional<ExpedienteMedico> resultado = expedienteMedicoService.obtenerRegistroPorId(10L);

        assertTrue(resultado.isPresent());
        assertSame(registro, resultado.orElseThrow());
        verify(expedienteMedicoRepository).findById(10L);
    }

    @Test
    void devuelveOptionalVacioCuandoElRegistroNoExiste() {
        when(expedienteMedicoRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<ExpedienteMedico> resultado = expedienteMedicoService.obtenerRegistroPorId(99L);

        assertTrue(resultado.isEmpty());
        verify(expedienteMedicoRepository).findById(99L);
    }

    @Test
    void listaLosRegistrosDeLaMascotaSolicitada() {
        Mascota mascota = new Mascota();
        mascota.setId(2L);

        ExpedienteMedico primero = new ExpedienteMedico();
        primero.setId(10L);
        primero.setMascota(mascota);

        ExpedienteMedico segundo = new ExpedienteMedico();
        segundo.setId(11L);
        segundo.setMascota(mascota);

        when(expedienteMedicoRepository.findByMascotaId(2L)).thenReturn(List.of(primero, segundo));

        List<ExpedienteMedico> resultado = expedienteMedicoService.listarRegistrosPorMascota(2L);

        // Comprobamos la respuesta y el identificador enviado al repositorio.
        assertEquals(List.of(primero, segundo), resultado);
        verify(expedienteMedicoRepository).findByMascotaId(2L);
    }

    @Test
    void devuelveListaVaciaCuandoLaMascotaNoTieneRegistros() {
        when(expedienteMedicoRepository.findByMascotaId(2L)).thenReturn(List.of());

        List<ExpedienteMedico> resultado = expedienteMedicoService.listarRegistrosPorMascota(2L);

        assertTrue(resultado.isEmpty());
        verify(expedienteMedicoRepository).findByMascotaId(2L);
    }

    @Test
    void delegaLaEliminacionDelRegistroAlRepositorio() {
        when(expedienteMedicoRepository.existsById(10L)).thenReturn(true);
        expedienteMedicoService.eliminarRegistro(10L);

        // Verifica la delegación; no demuestra un borrado real en MySQL.
        verify(expedienteMedicoRepository).deleteById(10L);
        verifyNoInteractions(mascotaRepository, usuarioRepository);
    }
}
