package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.petsalud.backendpetsalud.dto.DetalleVentaRequest;
import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.repository.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.math.BigDecimal;
import java.util.List;

/**
 * Integración del servicio de ventas por sucursal con MySQL.
 *
 * <p>La prueba no tiene una transacción exterior: el servicio debe confirmar o revertir su propia
 * transacción.
 *
 * <p>ATENCION: utiliza exclusivamente una base aislada para pruebas.
 */
@DataJpaTest(
        properties = {
            "spring.jpa.hibernate.ddl-auto=create-drop",
            "spring.sql.init.mode=never",
            "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"
        })
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
    VentaSucursalServiceImpl.class,
    AsignacionPuntosVentaService.class,
    CalculadoraPuntos.class,
    VentaSucursalMysqlIT.Configuracion.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class VentaSucursalMysqlIT {

    @TestConfiguration
    static class Configuracion {

        // El servicio necesita un validador real para revisar el DTO.
        @Bean
        LocalValidatorFactoryBean validator() {
            return new LocalValidatorFactoryBean();
        }
    }

    @DynamicPropertySource
    static void configurarMysql(DynamicPropertyRegistry registry) {
        String url = System.getenv("MYSQL_IT_URL");
        String usuario = System.getenv("MYSQL_IT_USER");
        String password = System.getenv("MYSQL_IT_PASSWORD");

        /*
         * La prueba crea y elimina tablas.
         * Solo permitimos la base aislada acordada.
         */
        if (url == null
                || !url.matches(
                        "jdbc:mysql://localhost:3306/" + "petsalud_it_feedback_s6(?:\\?.*)?")) {
            throw new IllegalStateException(
                    "MYSQL_IT_URL debe apuntar a " + "petsalud_it_feedback_s6 en localhost");
        }

        if (usuario == null || usuario.isBlank() || password == null) {
            throw new IllegalStateException("Configura MYSQL_IT_USER y MYSQL_IT_PASSWORD");
        }

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> usuario);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired private VentaSucursalServiceImpl servicio;

    @Autowired private UsuarioRepository usuarios;

    @Autowired private ProductoRepository productos;

    @Autowired private SucursalRepository sucursales;

    @Autowired private InventarioSucursalRepository inventarios;

    /*
     * Conserva el repositorio real y permite intervenir justo
     * antes de guardar la venta en el escenario de fallo.
     */
    @SpyBean private VentaRepository ventas;

    // Repositorio real; permite provocar un fallo de escritura en MySQL.
    @SpyBean private RecompensaRepository recompensas;

    @Autowired private EntityManager entityManager;

    @Autowired private JdbcTemplate jdbc;

    private Usuario usuario;
    private Sucursal santiago;
    private Producto producto;
    private InventarioSucursal inventarioSantiago;
    private InventarioSucursal inventarioValparaiso;

    @BeforeEach
    void prepararDatos() {
        // Limpieza exclusiva de la base aislada, respetando las relaciones.
        recompensas.deleteAll();
        jdbc.update("DELETE FROM detalles_venta");
        jdbc.update("DELETE FROM venta_productos");
        ventas.deleteAll();
        inventarios.deleteAll();
        productos.deleteAll();
        sucursales.deleteAll();
        usuarios.deleteAll();

        usuario =
                usuarios.saveAndFlush(
                        Usuario.builder()
                                .nombre("Ana")
                                .apellido("Prueba")
                                .email("venta.sucursal@ejemplo.cl")
                                .password("Prueba1234")
                                .direccion("Avenida Central 123")
                                .rol(Rol.CLIENTE)
                                .build());

        santiago = sucursales.saveAndFlush(nuevaSucursal("PetSalud Santiago", "Santiago"));

        Sucursal valparaiso =
                sucursales.saveAndFlush(nuevaSucursal("PetSalud Valparaiso", "Valparaiso"));

        producto =
                productos.saveAndFlush(
                        Producto.builder()
                                .nombre("Alimento")
                                .descripcion("Producto para integracion")
                                .categoria("Alimentos")
                                .precio(new BigDecimal("1200.50"))
                                .stock(50)
                                .build());

        inventarioSantiago = inventarios.saveAndFlush(nuevoInventario(santiago, 10));

        inventarioValparaiso = inventarios.saveAndFlush(nuevoInventario(valparaiso, 8));
    }

    @Test
    void confirmaVentaDetallesYDescuentoSoloEnLaSucursalElegida() {
        Venta resultado = servicio.realizarVenta(solicitud());

        assertNotNull(resultado.getId());

        // Consultas SQL posteriores al retorno del servicio:
        // comprobamos los datos confirmados en MySQL.
        assertAll(
                () -> assertEquals(7, stock(inventarioSantiago)),
                () -> assertEquals(8, stock(inventarioValparaiso)),
                () -> assertEquals(1, cantidadVentas()),
                () -> assertEquals(1, cantidadDetalles()),
                () ->
                        assertEquals(
                                50,
                                jdbc.queryForObject(
                                        "SELECT stock FROM productos WHERE id = ?",
                                        Integer.class,
                                        producto.getId())),
                () ->
                        assertEquals(
                                santiago.getId(),
                                jdbc.queryForObject(
                                        "SELECT sucursal_id FROM ventas WHERE id = ?",
                                        Long.class,
                                        resultado.getId())),
                () ->
                        assertEquals(
                                3,
                                jdbc.queryForObject(
                                        "SELECT cantidad FROM detalles_venta "
                                                + "WHERE venta_id = ?",
                                        Integer.class,
                                        resultado.getId())));

        BigDecimal total =
                jdbc.queryForObject(
                        "SELECT total FROM ventas WHERE id = ?",
                        BigDecimal.class,
                        resultado.getId());

        BigDecimal precioHistorico =
                jdbc.queryForObject(
                        "SELECT precio_unitario FROM detalles_venta " + "WHERE venta_id = ?",
                        BigDecimal.class,
                        resultado.getId());

        BigDecimal subtotal =
                jdbc.queryForObject(
                        "SELECT subtotal FROM detalles_venta WHERE venta_id = ?",
                        BigDecimal.class,
                        resultado.getId());

        assertEquals(0, new BigDecimal("3601.50").compareTo(total));
        assertEquals(0, new BigDecimal("1200.50").compareTo(precioHistorico));
        assertEquals(0, new BigDecimal("3601.50").compareTo(subtotal));

        // La recompensa confirmada debe corresponder a esta compra y titular.
        assertEquals(1, cantidadRecompensas());
        assertEquals(
                3,
                jdbc.queryForObject(
                        "SELECT puntos FROM recompensas WHERE venta_id = ?",
                        Integer.class,
                        resultado.getId()));
        assertEquals(
                usuario.getId(),
                jdbc.queryForObject(
                        "SELECT usuario_id FROM recompensas WHERE venta_id = ?",
                        Long.class,
                        resultado.getId()));
    }

    @Test
    void revierteStockCuandoMysqlRechazaLaVentaDespuesDelDescuento() {
        /*
         * Restricción temporal: cualquier venta positiva será rechazada.
         * Solo se añade en la base aislada.
         */
        jdbc.execute(
                """
                ALTER TABLE ventas
                ADD CONSTRAINT rechazar_venta_sucursal_it
                CHECK (total < 0)
                """);

        try {
            doAnswer(
                            invocacion -> {
                                /*
                                 * Fuerza el UPDATE del inventario antes de intentar
                                 * insertar la venta. El descuento llega a MySQL,
                                 * aunque todavía no está confirmado.
                                 */
                                entityManager.flush();

                                assertEquals(7, stock(inventarioSantiago));
                                assertEquals(8, stock(inventarioValparaiso));

                                // MySQL rechazará este INSERT por la restricción temporal.
                                Venta venta = invocacion.getArgument(0);
                                entityManager.persist(venta);
                                entityManager.flush();
                                return venta;
                            })
                    .when(ventas)
                    .save(any(Venta.class));

            RuntimeException error =
                    assertThrows(RuntimeException.class, () -> servicio.realizarVenta(solicitud()));

            // Confirmamos que falló por la restricción prevista.
            Throwable causa = error;
            while (causa.getCause() != null) {
                causa = causa.getCause();
            }

            assertTrue(
                    String.valueOf(causa.getMessage()).contains("rechazar_venta_sucursal_it"),
                    "El fallo debe proceder de la restricción de MySQL");

            /*
             * Ya salimos del servicio y su transacción fue revertida.
             * Nuevas consultas deben observar el stock original.
             */
            assertAll(
                    () -> assertEquals(10, stock(inventarioSantiago)),
                    () -> assertEquals(8, stock(inventarioValparaiso)),
                    () -> assertEquals(0, cantidadVentas()),
                    () -> assertEquals(0, cantidadDetalles()),
                    () -> assertEquals(0, cantidadRecompensas()),
                    () ->
                            assertEquals(
                                    0,
                                    jdbc.queryForObject(
                                            "SELECT COUNT(*) FROM venta_productos",
                                            Integer.class)));
        } finally {
            // Retira la restricción incluso si falla una aserción.
            jdbc.execute(
                    """
                    ALTER TABLE ventas
                    DROP CHECK rechazar_venta_sucursal_it
                    """);
        }
    }

    @Test
    void revierteVentaEInventarioCuandoMysqlRechazaLosPuntos() {
        // Restricción temporal exclusiva de la base aislada.
        jdbc.execute(
                """
                ALTER TABLE recompensas
                ADD CONSTRAINT rechazar_puntos_venta_it
                CHECK (puntos < 0)
                """);

        try {
            doAnswer(
                            invocacion -> {
                                // Comprueba escrituras reales antes del INSERT fallido.
                                entityManager.flush();
                                assertEquals(7, stock(inventarioSantiago));
                                assertEquals(8, stock(inventarioValparaiso));
                                assertEquals(1, cantidadVentas());
                                assertEquals(1, cantidadDetalles());

                                Recompensa recompensa = invocacion.getArgument(0);
                                entityManager.persist(recompensa);
                                entityManager.flush();
                                return recompensa;
                            })
                    .when(recompensas)
                    .saveAndFlush(any(Recompensa.class));

            RuntimeException error =
                    assertThrows(RuntimeException.class, () -> servicio.realizarVenta(solicitud()));

            Throwable causa = error;
            while (causa.getCause() != null) {
                causa = causa.getCause();
            }
            assertTrue(
                    String.valueOf(causa.getMessage()).contains("rechazar_puntos_venta_it"),
                    "El fallo debe proceder de la restricción de puntos");

            // Nuevas consultas después de finalizar la transacción fallida.
            assertAll(
                    () -> assertEquals(10, stock(inventarioSantiago)),
                    () -> assertEquals(8, stock(inventarioValparaiso)),
                    () -> assertEquals(0, cantidadVentas()),
                    () -> assertEquals(0, cantidadDetalles()),
                    () -> assertEquals(0, cantidadRecompensas()),
                    () ->
                            assertEquals(
                                    0,
                                    jdbc.queryForObject(
                                            "SELECT COUNT(*) FROM venta_productos",
                                            Integer.class)));
        } finally {
            jdbc.execute(
                    """
                    ALTER TABLE recompensas
                    DROP CHECK rechazar_puntos_venta_it
                    """);
        }
    }

    private int cantidadRecompensas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM recompensas", Integer.class);
    }

    // Datos comunes de la compra: tres unidades en Santiago.
    private VentaRequest solicitud() {
        return new VentaRequest(
                usuario.getId(),
                santiago.getId(),
                List.of(new DetalleVentaRequest(producto.getId(), 3)));
    }

    private Sucursal nuevaSucursal(String nombre, String ciudad) {
        return Sucursal.builder()
                .nombre(nombre)
                .direccion("Avenida Central 123")
                .ciudad(ciudad)
                .build();
    }

    private InventarioSucursal nuevoInventario(Sucursal sucursal, int stock) {
        return InventarioSucursal.builder()
                .sucursal(sucursal)
                .producto(producto)
                .stock(stock)
                .umbralReposicion(5)
                .build();
    }

    private int stock(InventarioSucursal inventario) {
        return jdbc.queryForObject(
                "SELECT stock FROM inventarios_sucursal WHERE id = ?",
                Integer.class,
                inventario.getId());
    }

    private int cantidadVentas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ventas", Integer.class);
    }

    private int cantidadDetalles() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM detalles_venta", Integer.class);
    }
}
