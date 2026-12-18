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
 * Verifica la relación entre recompensa y venta en H2. Cada prueba utiliza una transacción que se
 * revierte al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class RecompensaVentaRepositoryTest {

    @Autowired private RecompensaRepository recompensaRepository;

    @Autowired private TestEntityManager entityManager;

    private Usuario usuario;
    private Venta venta;

    @BeforeEach
    void prepararDatos() {
        usuario =
                entityManager.persist(
                        Usuario.builder()
                                .nombre("Cliente")
                                .apellido("Prueba")
                                .email("recompensa.venta@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        Sucursal sucursal =
                entityManager.persist(
                        Sucursal.builder()
                                .nombre("PetSalud Santiago")
                                .direccion("Avenida Central 123")
                                .ciudad("Santiago")
                                .build());

        venta =
                entityManager.persist(
                        Venta.builder()
                                .usuario(usuario)
                                .sucursal(sucursal)
                                .fecha(LocalDateTime.now())
                                .total(new BigDecimal("2000.00"))
                                .build());

        entityManager.flush();
    }

    @Test
    void guardaYConsultaLaRecompensaPorVenta() {
        Recompensa guardada = recompensaRepository.saveAndFlush(nuevaRecompensa(venta));

        Long recompensaId = guardada.getId();
        Long ventaId = venta.getId();
        Long usuarioId = usuario.getId();

        // Obliga a recuperar los datos desde la base.
        entityManager.clear();

        assertTrue(recompensaRepository.existsByVenta_Id(ventaId));

        Recompensa recuperada = recompensaRepository.findByVenta_Id(ventaId).orElseThrow();

        assertAll(
                () -> assertEquals(recompensaId, recuperada.getId()),
                () -> assertEquals(ventaId, recuperada.getVenta().getId()),
                () -> assertEquals(usuarioId, recuperada.getUsuario().getId()),
                () -> assertEquals(2, recuperada.getPuntos()));
    }

    @Test
    void ventaSinRecompensaDevuelveAusencia() {
        Long ventaId = venta.getId();
        entityManager.clear();

        assertFalse(recompensaRepository.existsByVenta_Id(ventaId));
        assertTrue(recompensaRepository.findByVenta_Id(ventaId).isEmpty());
    }

    @Test
    void laBaseImpideDosRecompensasParaLaMismaVenta() {
        recompensaRepository.saveAndFlush(nuevaRecompensa(venta));

        Recompensa duplicada = nuevaRecompensa(venta);

        /*
         * Guardamos directamente por repositorio, sin una consulta
         * previa del servicio. La restricción única debe impedirlo.
         *
         * saveAndFlush fuerza la escritura dentro de assertThrows.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> recompensaRepository.saveAndFlush(duplicada));
    }

    @Test
    void permiteVariasRecompensasManualesSinVenta() {
        Recompensa primera = recompensaRepository.saveAndFlush(nuevaRecompensa(null));

        Recompensa segunda = recompensaRepository.saveAndFlush(nuevaRecompensa(null));

        Long primeraId = primera.getId();
        Long segundaId = segunda.getId();

        entityManager.clear();

        assertNotEquals(primeraId, segundaId);

        assertNull(recompensaRepository.findById(primeraId).orElseThrow().getVenta());

        assertNull(recompensaRepository.findById(segundaId).orElseThrow().getVenta());
    }

    @Test
    void eliminarRecompensaNoEliminaLaVenta() {
        Recompensa recompensa = recompensaRepository.saveAndFlush(nuevaRecompensa(venta));

        Long ventaId = venta.getId();

        recompensaRepository.delete(recompensa);
        recompensaRepository.flush();
        entityManager.clear();

        // La relación no tiene cascada de eliminación hacia Venta.
        assertNotNull(entityManager.find(Venta.class, ventaId));
        assertFalse(recompensaRepository.existsByVenta_Id(ventaId));
    }

    // Construye una recompensa válida, automática o manual.
    private Recompensa nuevaRecompensa(Venta ventaAsociada) {
        return Recompensa.builder()
                .usuario(usuario)
                .venta(ventaAsociada)
                .puntos(2)
                .descripcion("Puntos de prueba")
                .fecha(LocalDateTime.now())
                .build();
    }
}
