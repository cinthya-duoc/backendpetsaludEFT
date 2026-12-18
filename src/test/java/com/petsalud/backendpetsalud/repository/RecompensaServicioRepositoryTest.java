package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Comprueba la relación entre recompensa y servicio realizado en H2. Cada prueba se revierte
 * automáticamente al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class RecompensaServicioRepositoryTest {

    @Autowired private RecompensaRepository recompensas;

    @Autowired private ServicioRealizadoRepository realizados;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private ServicioRealizado atencion;

    @BeforeEach
    void prepararDatos() {
        propietario =
                entityManager.persist(
                        Usuario.builder()
                                .nombre("Cliente")
                                .apellido("Prueba")
                                .email("puntos.servicio@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        Mascota mascota =
                entityManager.persist(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        Cita cita =
                entityManager.persist(
                        Cita.builder()
                                .mascota(mascota)
                                .fechaHora(LocalDateTime.of(2020, 1, 1, 10, 0))
                                .estado("Completada")
                                .motivo("Consulta general")
                                .build());

        ServicioClinica servicio =
                entityManager.persist(
                        ServicioClinica.builder()
                                .nombre("Consulta general")
                                .precio(new BigDecimal("15000.00"))
                                .activo(true)
                                .build());

        atencion =
                realizados.saveAndFlush(
                        ServicioRealizado.builder()
                                .cita(cita)
                                .servicio(servicio)
                                .usuario(propietario)
                                .importeAplicado(new BigDecimal("15000.00"))
                                .fechaAtencion(cita.getFechaHora())
                                .fechaRegistro(LocalDateTime.now())
                                .build());
    }

    @Test
    void guardaYConsultaLaRecompensaPorServicioRealizado() {
        Recompensa guardada = recompensas.saveAndFlush(nuevaRecompensa(atencion));

        Long recompensaId = guardada.getId();
        Long atencionId = atencion.getId();
        Long propietarioId = propietario.getId();

        // Obliga a recuperar los datos desde la base.
        entityManager.clear();

        Recompensa recuperada = recompensas.findByServicioRealizado_Id(atencionId).orElseThrow();

        assertAll(
                () -> assertEquals(recompensaId, recuperada.getId()),
                () -> assertEquals(atencionId, recuperada.getServicioRealizado().getId()),
                () -> assertEquals(propietarioId, recuperada.getUsuario().getId()),
                () -> assertEquals(15, recuperada.getPuntos()),
                () -> assertNull(recuperada.getVenta()),
                () -> assertTrue(recompensas.existsByServicioRealizado_Id(atencionId)));
    }

    @Test
    void atencionSinRecompensaDevuelveAusencia() {
        Long atencionId = atencion.getId();
        entityManager.clear();

        assertAll(
                () -> assertFalse(recompensas.existsByServicioRealizado_Id(atencionId)),
                () -> assertTrue(recompensas.findByServicioRealizado_Id(atencionId).isEmpty()));
    }

    @Test
    void laBaseRechazaDosRecompensasParaLaMismaAtencion() {
        recompensas.saveAndFlush(nuevaRecompensa(atencion));

        Recompensa duplicada = nuevaRecompensa(atencion);

        /*
         * La restricción única debe actuar incluso sin
         * comprobar previamente los duplicados en el servicio.
         */
        assertThrows(
                DataIntegrityViolationException.class, () -> recompensas.saveAndFlush(duplicada));
    }

    @Test
    void permiteVariasRecompensasManualesSinAtencion() {
        Recompensa primera = recompensas.saveAndFlush(nuevaRecompensa(null));

        Recompensa segunda = recompensas.saveAndFlush(nuevaRecompensa(null));

        Long primeraId = primera.getId();
        Long segundaId = segunda.getId();

        entityManager.clear();

        assertNotEquals(primeraId, segundaId);

        assertAll(
                () ->
                        assertNull(
                                recompensas
                                        .findById(primeraId)
                                        .orElseThrow()
                                        .getServicioRealizado()),
                () ->
                        assertNull(
                                recompensas
                                        .findById(segundaId)
                                        .orElseThrow()
                                        .getServicioRealizado()));
    }

    @Test
    void eliminarRecompensaNoEliminaLaAtencion() {
        Recompensa recompensa = recompensas.saveAndFlush(nuevaRecompensa(atencion));

        Long recompensaId = recompensa.getId();
        Long atencionId = atencion.getId();

        recompensas.delete(recompensa);
        recompensas.flush();
        entityManager.clear();

        // La relación no tiene cascada de eliminación hacia la atención.
        assertAll(
                () -> assertFalse(recompensas.existsById(recompensaId)),
                () -> assertTrue(realizados.existsById(atencionId)),
                () -> assertFalse(recompensas.existsByServicioRealizado_Id(atencionId)));
    }

    // Construye una recompensa automática o manual.
    private Recompensa nuevaRecompensa(ServicioRealizado servicioRealizado) {
        return Recompensa.builder()
                .usuario(propietario)
                .servicioRealizado(servicioRealizado)
                .puntos(15)
                .descripcion("Puntos por servicio realizado")
                .fecha(LocalDateTime.now())
                .build();
    }
}
