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
 * Pruebas de persistencia y consultas de vacunaciones con H2. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class RegistroVacunacionRepositoryTest {

    @Autowired private RegistroVacunacionRepository repositorio;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private Usuario veterinario;
    private Mascota luna;
    private ExpedienteMedico expedienteLuna;
    private ExpedienteMedico otroExpedienteLuna;
    private ExpedienteMedico expedienteToby;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.vacunas@ejemplo.cl", Rol.CLIENTE);
        veterinario = guardarUsuario("veterinario.vacunas@ejemplo.cl", Rol.VETERINARIO);

        luna = guardarMascota("Luna");
        Mascota toby = guardarMascota("Toby");

        expedienteLuna = guardarExpediente(luna);
        otroExpedienteLuna = guardarExpediente(luna);
        expedienteToby = guardarExpediente(toby);
    }

    @Test
    void guardaYRecuperaLaVacunaConSuExpediente() {
        RegistroVacunacion guardada =
                guardarVacuna(expedienteLuna, LocalDate.of(2020, 1, 1), LocalDate.of(2021, 1, 1));

        Long id = guardada.getId();
        Long expedienteId = expedienteLuna.getId();
        Long mascotaId = luna.getId();

        limpiarCache();

        RegistroVacunacion recuperada = repositorio.findById(id).orElseThrow();

        assertAll(
                () -> assertEquals("Antirrabica", recuperada.getVacuna()),
                () -> assertEquals(expedienteId, recuperada.getExpediente().getId()),
                () -> assertEquals(mascotaId, recuperada.getExpediente().getMascota().getId()),
                () -> assertEquals(LocalDate.of(2020, 1, 1), recuperada.getFechaAplicacion()),
                () -> assertEquals(LocalDate.of(2021, 1, 1), recuperada.getProximaDosis()));
    }

    @Test
    void consultaSoloLasVacunasDelExpedienteSolicitado() {
        RegistroVacunacion esperada = guardarVacuna(expedienteLuna, LocalDate.of(2020, 1, 1), null);

        guardarVacuna(otroExpedienteLuna, LocalDate.of(2020, 2, 1), null);

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_IdOrderByFechaAplicacionDescIdDesc(
                        expedienteLuna.getId());

        assertEquals(
                List.of(esperada.getId()),
                resultado.stream().map(RegistroVacunacion::getId).toList());
    }

    @Test
    void reuneLosExpedientesDeUnaMascotaSinIncluirOtra() {
        RegistroVacunacion primera = guardarVacuna(expedienteLuna, LocalDate.of(2020, 1, 1), null);
        RegistroVacunacion segunda =
                guardarVacuna(otroExpedienteLuna, LocalDate.of(2020, 2, 1), null);

        guardarVacuna(expedienteToby, LocalDate.of(2020, 3, 1), null);

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_Mascota_IdOrderByFechaAplicacionDescIdDesc(
                        luna.getId());

        // La fecha más reciente debe aparecer primero.
        assertEquals(
                List.of(segunda.getId(), primera.getId()),
                resultado.stream().map(RegistroVacunacion::getId).toList());
    }

    @Test
    void utilizaElIdDescendenteCuandoCoincidenLasFechas() {
        LocalDate fecha = LocalDate.of(2020, 1, 1);

        RegistroVacunacion primera = guardarVacuna(expedienteLuna, fecha, null);

        RegistroVacunacion segunda = guardarVacuna(expedienteLuna, fecha, null);

        limpiarCache();

        var resultado =
                repositorio.findByExpediente_IdOrderByFechaAplicacionDescIdDesc(
                        expedienteLuna.getId());

        assertEquals(
                List.of(segunda.getId(), primera.getId()),
                resultado.stream().map(RegistroVacunacion::getId).toList());
    }

    @Test
    void proximasDosisIncluyeAmbosLimitesYExcluyeNulosYFechasExternas() {
        LocalDate desde = LocalDate.of(2027, 1, 10);
        LocalDate hasta = LocalDate.of(2027, 1, 20);
        LocalDate aplicacion = LocalDate.of(2020, 1, 1);

        guardarVacuna(expedienteLuna, aplicacion, desde.minusDays(1));
        RegistroVacunacion inicio = guardarVacuna(expedienteLuna, aplicacion, desde);
        RegistroVacunacion finalPeriodo = guardarVacuna(expedienteLuna, aplicacion, hasta);
        guardarVacuna(expedienteLuna, aplicacion, hasta.plusDays(1));
        guardarVacuna(expedienteLuna, aplicacion, null);

        limpiarCache();

        var resultado = repositorio.buscarProximasDosis(desde, hasta);

        assertEquals(
                List.of(inicio.getId(), finalPeriodo.getId()),
                resultado.stream().map(RegistroVacunacion::getId).toList());
    }

    @Test
    void proximasDosisResuelveEmpatesPorIdAscendente() {
        LocalDate dosis = LocalDate.of(2027, 1, 10);

        RegistroVacunacion primera = guardarVacuna(expedienteLuna, LocalDate.of(2020, 1, 1), dosis);
        RegistroVacunacion segunda = guardarVacuna(expedienteToby, LocalDate.of(2020, 1, 1), dosis);

        limpiarCache();

        var resultado = repositorio.buscarProximasDosis(dosis, dosis);

        assertEquals(
                List.of(primera.getId(), segunda.getId()),
                resultado.stream().map(RegistroVacunacion::getId).toList());
    }

    @Test
    void devuelveListaVaciaCuandoNoHayProximasDosis() {
        guardarVacuna(expedienteLuna, LocalDate.of(2020, 1, 1), null);

        limpiarCache();

        assertTrue(
                repositorio
                        .buscarProximasDosis(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31))
                        .isEmpty());
    }

    // Preparación de entidades relacionadas válidas.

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

    private RegistroVacunacion guardarVacuna(
            ExpedienteMedico expediente, LocalDate aplicacion, LocalDate proximaDosis) {
        return repositorio.saveAndFlush(
                RegistroVacunacion.builder()
                        .expediente(expediente)
                        .vacuna("Antirrabica")
                        .fechaAplicacion(aplicacion)
                        .proximaDosis(proximaDosis)
                        .build());
    }

    private void limpiarCache() {
        // Fuerza escrituras y evita comprobar solo objetos en memoria.
        entityManager.flush();
        entityManager.clear();
    }
}
