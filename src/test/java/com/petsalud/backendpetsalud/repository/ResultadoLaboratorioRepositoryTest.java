package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Comprueba la persistencia y las consultas con H2. Cada prueba se revierte automáticamente al
 * finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ResultadoLaboratorioRepositoryTest {

    @Autowired private ResultadoLaboratorioRepository repositorio;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private Usuario veterinario;
    private Mascota luna;
    private Mascota toby;
    private ExpedienteMedico expedienteLuna;
    private ExpedienteMedico otroExpedienteLuna;
    private ExpedienteMedico expedienteToby;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.laboratorio@ejemplo.cl", Rol.CLIENTE);
        veterinario = guardarUsuario("veterinario.laboratorio@ejemplo.cl", Rol.VETERINARIO);

        luna = guardarMascota("Luna");
        toby = guardarMascota("Toby");

        expedienteLuna = guardarExpediente(luna);
        otroExpedienteLuna = guardarExpediente(luna);
        expedienteToby = guardarExpediente(toby);
    }

    @Test
    void guardaYRecuperaElResultadoConSusRelaciones() {
        ResultadoLaboratorio guardado = guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 2));

        Long resultadoId = guardado.getId();
        Long expedienteId = expedienteLuna.getId();
        Long mascotaId = luna.getId();
        Long veterinarioId = veterinario.getId();

        limpiarCache();

        ResultadoLaboratorio recuperado = repositorio.findById(resultadoId).orElseThrow();

        assertAll(
                () -> assertEquals(expedienteId, recuperado.getExpediente().getId()),
                () -> assertEquals(mascotaId, recuperado.getExpediente().getMascota().getId()),
                () ->
                        assertEquals(
                                veterinarioId, recuperado.getExpediente().getVeterinario().getId()),
                () -> assertEquals("Hemograma", recuperado.getExamen()),
                () -> assertEquals("Laboratorio Central", recuperado.getLaboratorio()),
                () -> assertEquals(LocalDate.of(2020, 1, 1), recuperado.getFechaMuestra()),
                () -> assertEquals(LocalDate.of(2020, 1, 2), recuperado.getFechaResultado()),
                () ->
                        assertEquals(
                                "Valores dentro de los rangos informados",
                                recuperado.getResultado()));
    }

    @Test
    void consultaSoloElExpedienteSolicitadoEnOrdenDescendente() {
        ResultadoLaboratorio anterior = guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 2));
        ResultadoLaboratorio reciente = guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 5));

        // No debe incluir otro expediente, aunque sea de la misma mascota.
        guardarResultado(otroExpedienteLuna, LocalDate.of(2020, 1, 10));

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_IdOrderByFechaResultadoDescIdDesc(
                        expedienteLuna.getId());

        assertEquals(
                List.of(reciente.getId(), anterior.getId()),
                resultado.stream().map(ResultadoLaboratorio::getId).toList());
    }

    @Test
    void reuneLosExpedientesDeLaMascotaSinIncluirOtraMascota() {
        ResultadoLaboratorio anterior = guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 2));
        ResultadoLaboratorio reciente =
                guardarResultado(otroExpedienteLuna, LocalDate.of(2020, 1, 5));

        guardarResultado(expedienteToby, LocalDate.of(2020, 1, 10));

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(
                        luna.getId());

        assertEquals(
                List.of(reciente.getId(), anterior.getId()),
                resultado.stream().map(ResultadoLaboratorio::getId).toList());
    }

    @Test
    void resuelveEmpatesDeFechaConIdDescendenteEnAmbasConsultas() {
        LocalDate fecha = LocalDate.of(2020, 1, 2);

        ResultadoLaboratorio primero = guardarResultado(expedienteLuna, fecha);
        ResultadoLaboratorio segundo = guardarResultado(expedienteLuna, fecha);

        limpiarCache();

        List<Long> esperado = List.of(segundo.getId(), primero.getId());

        var porExpediente =
                repositorio.findByExpediente_IdOrderByFechaResultadoDescIdDesc(
                        expedienteLuna.getId());

        var porMascota =
                repositorio.findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(
                        luna.getId());

        assertAll(
                () ->
                        assertEquals(
                                esperado,
                                porExpediente.stream().map(ResultadoLaboratorio::getId).toList()),
                () ->
                        assertEquals(
                                esperado,
                                porMascota.stream().map(ResultadoLaboratorio::getId).toList()));
    }

    @Test
    void devuelveListasVaciasParaExpedienteYMascotaSinResultados() {
        guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 2));

        limpiarCache();

        assertAll(
                () ->
                        assertTrue(
                                repositorio
                                        .findByExpediente_IdOrderByFechaResultadoDescIdDesc(
                                                expedienteToby.getId())
                                        .isEmpty()),
                () ->
                        assertTrue(
                                repositorio
                                        .findByExpediente_Mascota_IdOrderByFechaResultadoDescIdDesc(
                                                toby.getId())
                                        .isEmpty()));
    }

    @Test
    void eliminarResultadoNoEliminaElExpedienteNiLaMascota() {
        ResultadoLaboratorio registro = guardarResultado(expedienteLuna, LocalDate.of(2020, 1, 2));

        Long resultadoId = registro.getId();
        Long expedienteId = expedienteLuna.getId();
        Long mascotaId = luna.getId();

        repositorio.delete(registro);
        repositorio.flush();
        entityManager.clear();

        // La relación no tiene cascada de eliminación hacia el expediente.
        assertAll(
                () -> assertFalse(repositorio.existsById(resultadoId)),
                () -> assertNotNull(entityManager.find(ExpedienteMedico.class, expedienteId)),
                () -> assertNotNull(entityManager.find(Mascota.class, mascotaId)));
    }

    // Métodos auxiliares para preparar entidades relacionadas válidas.

    private Usuario guardarUsuario(String email, Rol rol) {
        return entityManager.persist(
                Usuario.builder()
                        .nombre("Usuario")
                        .apellido("Prueba")
                        .email(email)
                        .password("Prueba1234")
                        .direccion("Avenida Central 123")
                        .rol(rol)
                        .build());
    }

    private Mascota guardarMascota(String nombre) {
        return entityManager.persist(
                Mascota.builder()
                        .nombre(nombre)
                        .especie("Canino")
                        .propietario(propietario)
                        .build());
    }

    private ExpedienteMedico guardarExpediente(Mascota mascota) {
        return entityManager.persist(
                ExpedienteMedico.builder()
                        .mascota(mascota)
                        .veterinario(veterinario)
                        .fecha(LocalDateTime.of(2020, 1, 1, 10, 0))
                        .descripcion("Control general")
                        .diagnostico("Paciente estable")
                        .tratamiento("Mantener controles")
                        .build());
    }

    private ResultadoLaboratorio guardarResultado(
            ExpedienteMedico expediente, LocalDate fechaResultado) {
        return repositorio.saveAndFlush(
                ResultadoLaboratorio.builder()
                        .expediente(expediente)
                        .examen("Hemograma")
                        .laboratorio("Laboratorio Central")
                        .fechaMuestra(LocalDate.of(2020, 1, 1))
                        .fechaResultado(fechaResultado)
                        .resultado("Valores dentro de los rangos informados")
                        .observaciones("Revisado por el veterinario")
                        .build());
    }

    private void limpiarCache() {
        // Fuerza escrituras y comprueba lecturas desde la base.
        entityManager.flush();
        entityManager.clear();
    }
}
