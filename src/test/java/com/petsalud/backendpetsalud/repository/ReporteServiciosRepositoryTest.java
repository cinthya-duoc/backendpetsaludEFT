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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Verifica la consulta agrupada con datos reales en H2. */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ReporteServiciosRepositoryTest {
    private static final LocalDateTime DESDE = LocalDateTime.of(2026, 11, 1, 0, 0);
    private static final LocalDateTime HASTA = LocalDateTime.of(2026, 12, 1, 0, 0);
    @Autowired private ServicioRealizadoRepository repositorio;
    @Autowired private TestEntityManager em;
    private Usuario usuario;
    private Mascota mascota;
    private ServicioClinica consulta;
    private ServicioClinica vacuna;

    @BeforeEach
    void preparar() {
        usuario =
                em.persist(
                        Usuario.builder()
                                .nombre("Usuario")
                                .apellido("Prueba")
                                .email("reporte.servicios@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());
        mascota =
                em.persist(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(usuario)
                                .build());
        consulta = catalogo("Consulta general");
        vacuna = catalogo("Vacunacion");
    }

    @Test
    void agrupaCuentaCitasYSumaImportesHistoricos() {
        Cita compartida = cita(DESDE.plusDays(1));
        realizado(compartida, consulta, "15000.00");
        realizado(compartida, vacuna, "12000.00");
        realizado(cita(DESDE.plusDays(2)), consulta, "18000.00");
        limpiar();
        var filas = repositorio.resumirServiciosDemandados(DESDE, HASTA);
        assertEquals(2, filas.size());
        assertAll(
                () -> assertEquals(consulta.getId(), filas.get(0).getServicioId()),
                () -> assertEquals(2L, filas.get(0).getCantidadRealizada()),
                () -> assertEquals(2L, filas.get(0).getNumeroCitas()),
                () ->
                        assertEquals(
                                0,
                                new BigDecimal("33000.00")
                                        .compareTo(filas.get(0).getImporteTotal())),
                () -> assertEquals(vacuna.getId(), filas.get(1).getServicioId()),
                () -> assertEquals(1L, filas.get(1).getNumeroCitas()));
    }

    @Test
    void incluyeInicioYExcluyeFin() {
        realizado(cita(DESDE.minusSeconds(1)), consulta, "1000.00");
        realizado(cita(DESDE), consulta, "2000.00");
        realizado(cita(HASTA.minusSeconds(1)), consulta, "3000.00");
        realizado(cita(HASTA), consulta, "4000.00");
        limpiar();
        var filas = repositorio.resumirServiciosDemandados(DESDE, HASTA);
        assertEquals(1, filas.size());
        assertEquals(2L, filas.get(0).getCantidadRealizada());
        assertEquals(0, new BigDecimal("5000.00").compareTo(filas.get(0).getImporteTotal()));
    }

    @Test
    void usaFechaAtencionAunqueElRegistroSeaPosterior() {
        // El helper asigna fecha de registro en diciembre y atención en noviembre.
        realizado(cita(DESDE.plusDays(19)), consulta, "15000.00");
        limpiar();
        assertEquals(1, repositorio.resumirServiciosDemandados(DESDE, HASTA).size());
        assertTrue(repositorio.resumirServiciosDemandados(HASTA, HASTA.plusMonths(1)).isEmpty());
    }

    @Test
    void servicioInactivoMantieneImporteHistoricoEnElReporte() {
        realizado(cita(DESDE.plusDays(1)), consulta, "15000.00");
        consulta.setPrecio(new BigDecimal("25000.00"));
        consulta.setActivo(false);
        limpiar();
        var filas = repositorio.resumirServiciosDemandados(DESDE, HASTA);
        assertEquals(1, filas.size());
        assertEquals(0, new BigDecimal("15000.00").compareTo(filas.get(0).getImporteTotal()));
    }

    @Test
    void empateSeOrdenaPorIdentificador() {
        realizado(cita(DESDE.plusDays(1)), vacuna, "12000.00");
        realizado(cita(DESDE.plusDays(2)), consulta, "15000.00");
        limpiar();
        var filas = repositorio.resumirServiciosDemandados(DESDE, HASTA);
        assertEquals(
                List.of(
                        Math.min(consulta.getId(), vacuna.getId()),
                        Math.max(consulta.getId(), vacuna.getId())),
                filas.stream().map(f -> f.getServicioId()).toList());
    }

    @Test
    void sinAtencionesDevuelveListaVacia() {
        assertTrue(repositorio.resumirServiciosDemandados(DESDE, HASTA).isEmpty());
    }

    private ServicioClinica catalogo(String nombre) {
        return em.persist(
                ServicioClinica.builder()
                        .nombre(nombre)
                        .precio(new BigDecimal("15000.00"))
                        .activo(true)
                        .build());
    }

    private Cita cita(LocalDateTime fecha) {
        return em.persist(
                Cita.builder()
                        .mascota(mascota)
                        .fechaHora(fecha)
                        .estado("Completada")
                        .motivo("Atencion de prueba")
                        .build());
    }

    private void realizado(Cita cita, ServicioClinica servicio, String importe) {
        em.persist(
                ServicioRealizado.builder()
                        .cita(cita)
                        .servicio(servicio)
                        .usuario(usuario)
                        .importeAplicado(new BigDecimal(importe))
                        .fechaAtencion(cita.getFechaHora())
                        .fechaRegistro(LocalDateTime.of(2026, 12, 15, 10, 0))
                        .build());
    }

    private void limpiar() {
        em.flush();
        em.clear();
    }
}
