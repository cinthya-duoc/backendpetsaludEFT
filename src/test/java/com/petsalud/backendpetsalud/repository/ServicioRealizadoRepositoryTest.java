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
import java.util.List;

/** Pruebas de persistencia con H2. Cada prueba se revierte automáticamente al finalizar. */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ServicioRealizadoRepositoryTest {

    @Autowired private ServicioRealizadoRepository realizados;

    @Autowired private CitaRepository citas;

    @Autowired private TestEntityManager entityManager;

    private Usuario propietario;
    private Usuario otroUsuario;
    private Cita primeraCita;
    private Cita segundaCita;
    private ServicioClinica consulta;
    private ServicioClinica vacunacion;

    @BeforeEach
    void prepararDatos() {
        propietario = guardarUsuario("cliente.servicios@ejemplo.cl");
        otroUsuario = guardarUsuario("otro.servicios@ejemplo.cl");

        Mascota mascota =
                entityManager.persist(
                        Mascota.builder()
                                .nombre("Luna")
                                .especie("Canino")
                                .propietario(propietario)
                                .build());

        primeraCita = guardarCita(mascota, LocalDateTime.of(2020, 1, 1, 10, 0));

        segundaCita = guardarCita(mascota, LocalDateTime.of(2020, 1, 2, 10, 0));

        consulta = guardarServicio("Consulta general", "15000.00");
        vacunacion = guardarServicio("Vacunacion", "12000.00");
    }

    @Test
    void guardaYRecuperaLasRelacionesYElImporte() {
        ServicioRealizado guardado = guardarRealizado(primeraCita, consulta, propietario);

        Long id = guardado.getId();
        Long citaId = primeraCita.getId();
        Long servicioId = consulta.getId();
        Long usuarioId = propietario.getId();

        limpiarCache();

        ServicioRealizado recuperado = realizados.findById(id).orElseThrow();

        assertAll(
                () -> assertEquals(citaId, recuperado.getCita().getId()),
                () -> assertEquals(servicioId, recuperado.getServicio().getId()),
                () -> assertEquals(usuarioId, recuperado.getUsuario().getId()),
                () -> assertEquals(new BigDecimal("15000.00"), recuperado.getImporteAplicado()),
                () ->
                        assertEquals(
                                LocalDateTime.of(2020, 1, 1, 10, 0), recuperado.getFechaAtencion()),
                () -> assertNotNull(recuperado.getFechaRegistro()));
    }

    @Test
    void conservaElImporteAunqueCambieElPrecioDelCatalogo() {
        ServicioRealizado guardado = guardarRealizado(primeraCita, consulta, propietario);

        Long id = guardado.getId();

        consulta.setPrecio(new BigDecimal("20000.00"));
        limpiarCache();

        ServicioRealizado recuperado = realizados.findById(id).orElseThrow();

        assertAll(
                () ->
                        assertEquals(
                                new BigDecimal("20000.00"), recuperado.getServicio().getPrecio()),
                () -> assertEquals(new BigDecimal("15000.00"), recuperado.getImporteAplicado()));
    }

    @Test
    void detectaLaCombinacionDeCitaYServicioRegistrada() {
        guardarRealizado(primeraCita, consulta, propietario);
        limpiarCache();

        assertAll(
                () ->
                        assertTrue(
                                realizados.existsByCita_IdAndServicio_Id(
                                        primeraCita.getId(), consulta.getId())),
                () ->
                        assertFalse(
                                realizados.existsByCita_IdAndServicio_Id(
                                        primeraCita.getId(), vacunacion.getId())),
                () ->
                        assertFalse(
                                realizados.existsByCita_IdAndServicio_Id(
                                        segundaCita.getId(), consulta.getId())));
    }

    @Test
    void laBaseRechazaElMismoServicioRepetidoEnUnaCita() {
        guardarRealizado(primeraCita, consulta, propietario);

        ServicioRealizado duplicado = nuevoRealizado(primeraCita, consulta, propietario);

        // La restricción actúa sin consultar previamente al servicio.
        assertThrows(
                DataIntegrityViolationException.class, () -> realizados.saveAndFlush(duplicado));
    }

    @Test
    void permiteServiciosDistintosEnUnaCitaYLosListaPorId() {
        ServicioRealizado primero = guardarRealizado(primeraCita, consulta, propietario);
        ServicioRealizado segundo = guardarRealizado(primeraCita, vacunacion, propietario);

        // El mismo servicio también puede realizarse en otra cita.
        guardarRealizado(segundaCita, consulta, propietario);

        limpiarCache();

        var resultado = realizados.findByCita_IdOrderByIdAsc(primeraCita.getId());

        assertEquals(
                List.of(primero.getId(), segundo.getId()),
                resultado.stream().map(ServicioRealizado::getId).toList());
    }

    @Test
    void consultaPorTitularHistoricoAunqueCambieElPropietario() {
        ServicioRealizado anterior = guardarRealizado(primeraCita, consulta, propietario);

        ServicioRealizado reciente = guardarRealizado(segundaCita, consulta, propietario);

        Long titularOriginalId = propietario.getId();

        /*
         * Cambia el propietario actual de la mascota.
         * Las atenciones deben conservar el titular de la operación.
         */
        primeraCita.getMascota().setPropietario(otroUsuario);
        limpiarCache();

        var resultado =
                realizados.findByUsuario_IdOrderByFechaAtencionDescIdDesc(titularOriginalId);

        assertEquals(
                List.of(reciente.getId(), anterior.getId()),
                resultado.stream().map(ServicioRealizado::getId).toList());

        assertTrue(
                realizados
                        .findByUsuario_IdOrderByFechaAtencionDescIdDesc(otroUsuario.getId())
                        .isEmpty());
    }

    @Test
    void consultasConBloqueoRecuperanLaCitaYLaAtencion() {
        ServicioRealizado guardado = guardarRealizado(primeraCita, consulta, propietario);

        Long citaId = primeraCita.getId();
        Long realizadoId = guardado.getId();

        limpiarCache();

        /*
         * @DataJpaTest proporciona una transacción activa.
         * Comprueba las consultas; no demuestra concurrencia
         * entre varias transacciones simultáneas.
         */
        assertAll(
                () ->
                        assertEquals(
                                citaId,
                                citas.buscarParaRegistrarServicio(citaId).orElseThrow().getId()),
                () ->
                        assertEquals(
                                realizadoId,
                                realizados
                                        .buscarParaAsignarPuntos(realizadoId)
                                        .orElseThrow()
                                        .getId()));
    }

    private Usuario guardarUsuario(String email) {
        return entityManager.persist(
                Usuario.builder()
                        .nombre("Usuario")
                        .apellido("Prueba")
                        .email(email)
                        .password("Prueba1234")
                        .direccion("Avenida Central 123")
                        .rol(Rol.CLIENTE)
                        .build());
    }

    private Cita guardarCita(Mascota mascota, LocalDateTime fecha) {
        return entityManager.persist(
                Cita.builder()
                        .mascota(mascota)
                        .fechaHora(fecha)
                        .estado("Completada")
                        .motivo("Atencion de prueba")
                        .build());
    }

    private ServicioClinica guardarServicio(String nombre, String precio) {
        return entityManager.persist(
                ServicioClinica.builder()
                        .nombre(nombre)
                        .precio(new BigDecimal(precio))
                        .activo(true)
                        .build());
    }

    private ServicioRealizado nuevoRealizado(Cita cita, ServicioClinica servicio, Usuario titular) {
        return ServicioRealizado.builder()
                .cita(cita)
                .servicio(servicio)
                .usuario(titular)
                .importeAplicado(servicio.getPrecio())
                .fechaAtencion(cita.getFechaHora())
                .fechaRegistro(LocalDateTime.now())
                .build();
    }

    private ServicioRealizado guardarRealizado(
            Cita cita, ServicioClinica servicio, Usuario titular) {
        return realizados.saveAndFlush(nuevoRealizado(cita, servicio, titular));
    }

    private void limpiarCache() {
        // Fuerza escrituras y evita comprobar solo objetos en memoria.
        entityManager.flush();
        entityManager.clear();
    }
}
