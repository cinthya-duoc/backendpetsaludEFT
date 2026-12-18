package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Comprueba persistencia, relaciones y consultas de reposición.
 *
 * <p>Utiliza H2 en memoria y repositorios reales. Cada prueba se revierte automáticamente al
 * terminar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ConfiguracionReposicionRepositoryTest {

    @Autowired private ConfiguracionReposicionRepository configuracionRepository;

    @Autowired private TestEntityManager entityManager;

    private Sucursal santiago;
    private Sucursal valparaiso;
    private Proveedor proveedor;
    private InventarioSucursal inventarioSantiago;
    private InventarioSucursal inventarioValparaiso;

    @BeforeEach
    void prepararDatos() {
        santiago = guardarSucursal("PetSalud Santiago", "Santiago");

        valparaiso = guardarSucursal("PetSalud Valparaiso", "Valparaiso");

        Producto producto =
                entityManager.persist(
                        Producto.builder()
                                .nombre("Alimento")
                                .descripcion("Producto de prueba")
                                .precio(new BigDecimal("1000.00"))
                                .stock(50)
                                .categoria("Alimentos")
                                .build());

        proveedor =
                entityManager.persist(
                        Proveedor.builder()
                                .nombre("Distribuidora Central")
                                .email("ventas@ejemplo.cl")
                                .telefono("+56912345678")
                                .build());

        /*
         * El mismo producto tiene inventarios diferentes
         * porque pertenece a dos sucursales.
         */
        inventarioSantiago = guardarInventario(santiago, producto);

        inventarioValparaiso = guardarInventario(valparaiso, producto);
    }

    @Test
    void guardaYRecuperaLaConfiguracionConSusRelaciones() {
        ConfiguracionReposicion guardada =
                configuracionRepository.saveAndFlush(nuevaConfiguracion(inventarioSantiago, 20));

        Long configuracionId = guardada.getId();
        Long inventarioId = inventarioSantiago.getId();
        Long proveedorId = proveedor.getId();

        assertNotNull(configuracionId);

        // Evita que la lectura se resuelva solo desde la caché.
        entityManager.clear();

        ConfiguracionReposicion recuperada =
                configuracionRepository.findById(configuracionId).orElseThrow();

        assertEquals(inventarioId, recuperada.getInventario().getId());

        assertEquals(proveedorId, recuperada.getProveedor().getId());

        assertEquals(Integer.valueOf(20), recuperada.getCantidadReposicion());
    }

    @Test
    void encuentraLaConfiguracionDelInventarioIndicado() {
        ConfiguracionReposicion santiagoGuardada =
                configuracionRepository.save(nuevaConfiguracion(inventarioSantiago, 20));

        configuracionRepository.save(nuevaConfiguracion(inventarioValparaiso, 30));

        entityManager.flush();
        entityManager.clear();

        ConfiguracionReposicion encontrada =
                configuracionRepository
                        .findByInventario_Id(inventarioSantiago.getId())
                        .orElseThrow();

        assertEquals(santiagoGuardada.getId(), encontrada.getId());

        assertEquals(Integer.valueOf(20), encontrada.getCantidadReposicion());
    }

    @Test
    void devuelveOptionalVacioSiElInventarioNoTieneConfiguracion() {
        Optional<ConfiguracionReposicion> resultado =
                configuracionRepository.findByInventario_Id(inventarioSantiago.getId());

        assertTrue(resultado.isEmpty());
    }

    @Test
    void detectaQueInventarioTieneConfiguracion() {
        configuracionRepository.saveAndFlush(nuevaConfiguracion(inventarioSantiago, 20));

        entityManager.clear();

        assertTrue(configuracionRepository.existsByInventario_Id(inventarioSantiago.getId()));

        assertFalse(configuracionRepository.existsByInventario_Id(inventarioValparaiso.getId()));
    }

    @Test
    void listaSoloLasConfiguracionesDeLaSucursalSolicitada() {
        ConfiguracionReposicion esperada =
                configuracionRepository.save(nuevaConfiguracion(inventarioSantiago, 20));

        /*
         * Un proveedor puede abastecer varios inventarios.
         * La configuración de la otra sede no debe aparecer
         * al consultar Santiago.
         */
        configuracionRepository.save(nuevaConfiguracion(inventarioValparaiso, 30));

        entityManager.flush();
        entityManager.clear();

        List<ConfiguracionReposicion> resultado =
                configuracionRepository.findByInventario_Sucursal_Id(santiago.getId());

        assertEquals(1, resultado.size());
        assertEquals(esperada.getId(), resultado.get(0).getId());

        assertEquals(santiago.getId(), resultado.get(0).getInventario().getSucursal().getId());
    }

    @Test
    void devuelveListaVaciaParaUnaSucursalSinConfiguraciones() {
        configuracionRepository.saveAndFlush(nuevaConfiguracion(inventarioSantiago, 20));

        List<ConfiguracionReposicion> resultado =
                configuracionRepository.findByInventario_Sucursal_Id(valparaiso.getId());

        assertTrue(resultado.isEmpty());
    }

    @Test
    void laBaseImpideConfigurarDosVecesElMismoInventario() {
        configuracionRepository.saveAndFlush(nuevaConfiguracion(inventarioSantiago, 20));

        ConfiguracionReposicion duplicada = nuevaConfiguracion(inventarioSantiago, 40);

        /*
         * No pasamos por el servicio.
         * La restricción única de inventario_id debe impedir
         * la segunda configuración.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> configuracionRepository.saveAndFlush(duplicada));
    }

    @ParameterizedTest(name = "Stock {0}, umbral {1}: candidato = {2}")
    @CsvSource({"0, 0, false", "0, 1, true", "4, 5, true", "5, 5, false", "6, 5, false"})
    void seleccionaSoloInventariosConfiguradosBajoUmbral(
            int stock, int umbral, boolean debeSeleccionarse) {
        /*
         * Configuramos únicamente Santiago.
         * Valparaíso también tiene stock bajo, pero no tiene
         * configuración y debe quedar fuera de la consulta.
         */
        inventarioSantiago.setStock(stock);
        inventarioSantiago.setUmbralReposicion(umbral);

        configuracionRepository.save(nuevaConfiguracion(inventarioSantiago, 20));

        Long inventarioId = inventarioSantiago.getId();

        // Ejecuta las escrituras y obliga a consultar datos persistidos.
        entityManager.flush();
        entityManager.clear();

        List<Long> resultado = configuracionRepository.buscarInventariosQueRequierenReposicion();

        if (debeSeleccionarse) {
            assertEquals(List.of(inventarioId), resultado);
        } else {
            assertTrue(resultado.isEmpty());
        }
    }

    @Test
    void noSeleccionaInventariosSinConfiguracionAunqueTenganStockBajo() {
        /*
         * La preparación común crea ambos inventarios con stock 4
         * y umbral 5, pero aquí no registramos configuraciones.
         */
        entityManager.flush();
        entityManager.clear();

        List<Long> resultado = configuracionRepository.buscarInventariosQueRequierenReposicion();

        assertTrue(resultado.isEmpty());
    }

    @Test
    void seleccionaCandidatosDeDistintasSucursalesOrdenadosPorInventario() {
        /*
         * Ambos inventarios tienen stock bajo.
         * Guardamos las configuraciones en orden inverso para
         * comprobar que el resultado se ordena por ID de inventario,
         * no por el orden de creación de las configuraciones.
         */
        configuracionRepository.save(nuevaConfiguracion(inventarioValparaiso, 30));

        configuracionRepository.save(nuevaConfiguracion(inventarioSantiago, 20));

        List<Long> idsEsperados =
                List.of(inventarioSantiago.getId(), inventarioValparaiso.getId()).stream()
                        .sorted()
                        .toList();

        entityManager.flush();
        entityManager.clear();

        List<Long> resultado = configuracionRepository.buscarInventariosQueRequierenReposicion();

        assertEquals(idsEsperados, resultado);
    }

    // Métodos auxiliares para crear entidades válidas.

    private Sucursal guardarSucursal(String nombre, String ciudad) {
        return entityManager.persist(
                Sucursal.builder()
                        .nombre(nombre)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build());
    }

    private InventarioSucursal guardarInventario(Sucursal sucursal, Producto producto) {
        return entityManager.persist(
                InventarioSucursal.builder()
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(4)
                        .umbralReposicion(5)
                        .build());
    }

    private ConfiguracionReposicion nuevaConfiguracion(
            InventarioSucursal inventario, int cantidad) {
        return ConfiguracionReposicion.builder()
                .inventario(inventario)
                .proveedor(proveedor)
                .cantidadReposicion(cantidad)
                .build();
    }
}
