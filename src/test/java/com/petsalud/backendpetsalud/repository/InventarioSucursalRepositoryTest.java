package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.entity.Sucursal;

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
 * Pruebas de persistencia y consultas del inventario.
 *
 * <p>Se ejecutan contra H2 en memoria, sin utilizar MySQL. Cada prueba se revierte automáticamente
 * al terminar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class InventarioSucursalRepositoryTest {

    @Autowired private InventarioSucursalRepository inventarioRepository;

    @Autowired private TestEntityManager entityManager;

    private Sucursal santiago;
    private Sucursal valparaiso;
    private Producto alimento;
    private Producto juguete;

    @BeforeEach
    void prepararDatos() {
        /*
         * Guardamos entidades relacionadas reales.
         * Sus identificadores los genera la base de pruebas.
         */
        santiago = guardarSucursal("PetSalud Santiago", "Santiago");

        valparaiso = guardarSucursal("PetSalud Valparaiso", "Valparaiso");

        alimento = guardarProducto("Alimento");
        juguete = guardarProducto("Juguete");
    }

    @Test
    void guardaYRecuperaInventarioConSusRelaciones() {
        InventarioSucursal guardado = guardarInventario(santiago, alimento, 20, 5);

        Long inventarioId = guardado.getId();
        Long sucursalId = santiago.getId();
        Long productoId = alimento.getId();

        /*
         * Enviamos los cambios a la base y vaciamos la caché
         * de entidades para comprobar una lectura posterior.
         */
        entityManager.flush();
        entityManager.clear();

        InventarioSucursal recuperado = inventarioRepository.findById(inventarioId).orElseThrow();

        assertEquals(sucursalId, recuperado.getSucursal().getId());

        assertEquals(productoId, recuperado.getProducto().getId());

        assertEquals(Integer.valueOf(20), recuperado.getStock());

        assertEquals(Integer.valueOf(5), recuperado.getUmbralReposicion());

        // Hibernate inicializa el campo administrado por @Version.
        assertNotNull(recuperado.getVersion());
    }

    @Test
    void buscaLaCombinacionExactaDeSucursalYProducto() {
        guardarInventario(santiago, alimento, 20, 5);
        guardarInventario(valparaiso, alimento, 8, 3);

        entityManager.flush();
        entityManager.clear();

        InventarioSucursal resultado =
                inventarioRepository
                        .findBySucursal_IdAndProducto_Id(valparaiso.getId(), alimento.getId())
                        .orElseThrow();

        assertEquals(valparaiso.getId(), resultado.getSucursal().getId());

        assertEquals(Integer.valueOf(8), resultado.getStock());
    }

    @Test
    void devuelveOptionalVacioCuandoNoExisteLaCombinacion() {
        guardarInventario(santiago, alimento, 20, 5);

        Optional<InventarioSucursal> resultado =
                inventarioRepository.findBySucursal_IdAndProducto_Id(
                        santiago.getId(), juguete.getId());

        assertTrue(resultado.isEmpty());
    }

    @Test
    void listaSoloElInventarioDeLaSucursalSolicitada() {
        InventarioSucursal primero = guardarInventario(santiago, alimento, 20, 5);

        InventarioSucursal segundo = guardarInventario(santiago, juguete, 10, 3);

        guardarInventario(valparaiso, alimento, 8, 3);

        entityManager.flush();
        entityManager.clear();

        List<InventarioSucursal> resultado =
                inventarioRepository.findBySucursal_Id(santiago.getId());

        assertEquals(2, resultado.size());

        /*
         * No suponemos un orden porque la consulta no declara
         * ORDER BY. Comparamos los identificadores encontrados.
         */
        List<Long> ids = resultado.stream().map(InventarioSucursal::getId).toList();

        assertTrue(ids.contains(primero.getId()));
        assertTrue(ids.contains(segundo.getId()));

        assertTrue(
                resultado.stream()
                        .allMatch(
                                inventario ->
                                        inventario.getSucursal().getId().equals(santiago.getId())));
    }

    @Test
    void consultaUnProductoEnDistintasSucursales() {
        guardarInventario(santiago, alimento, 20, 5);
        guardarInventario(valparaiso, alimento, 8, 3);
        guardarInventario(santiago, juguete, 10, 3);

        entityManager.flush();
        entityManager.clear();

        List<InventarioSucursal> resultado =
                inventarioRepository.findByProducto_Id(alimento.getId());

        assertEquals(2, resultado.size());

        assertTrue(
                resultado.stream()
                        .allMatch(
                                inventario ->
                                        inventario.getProducto().getId().equals(alimento.getId())));

        // El mismo producto conserva stock diferente en cada sede.
        assertTrue(
                resultado.stream()
                        .anyMatch(
                                inventario ->
                                        inventario.getSucursal().getId().equals(santiago.getId())
                                                && inventario.getStock() == 20));

        assertTrue(
                resultado.stream()
                        .anyMatch(
                                inventario ->
                                        inventario.getSucursal().getId().equals(valparaiso.getId())
                                                && inventario.getStock() == 8));
    }

    @Test
    void detectaSiLaCombinacionYaEstaRegistrada() {
        guardarInventario(santiago, alimento, 20, 5);
        entityManager.flush();

        assertTrue(
                inventarioRepository.existsBySucursal_IdAndProducto_Id(
                        santiago.getId(), alimento.getId()));

        assertFalse(
                inventarioRepository.existsBySucursal_IdAndProducto_Id(
                        santiago.getId(), juguete.getId()));
    }

    @Test
    void laBaseRechazaUnInventarioDuplicado() {
        guardarInventario(santiago, alimento, 20, 5);
        entityManager.flush();

        InventarioSucursal duplicado =
                InventarioSucursal.builder()
                        .sucursal(santiago)
                        .producto(alimento)
                        .stock(7)
                        .umbralReposicion(2)
                        .build();

        /*
         * Se intenta guardar directamente, sin pasar por el servicio.
         * La restricción única de la tabla debe impedir el duplicado.
         *
         * saveAndFlush fuerza la escritura dentro de assertThrows.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> inventarioRepository.saveAndFlush(duplicado));
    }

    @ParameterizedTest(name = "Stock {0}, umbral {1}: requiere reposición = {2}")
    @CsvSource({"0, 0, false", "0, 1, true", "4, 5, true", "5, 5, false", "6, 5, false"})
    void filtraPorUmbralYRespetaLaSucursal(int stock, int umbral, boolean requiereReposicion) {
        InventarioSucursal objetivo = guardarInventario(santiago, alimento, stock, umbral);

        /*
         * Esta otra sede también tiene stock bajo.
         * Nunca debe aparecer al consultar Santiago.
         */
        guardarInventario(valparaiso, alimento, 0, 5);

        entityManager.flush();
        entityManager.clear();

        List<InventarioSucursal> resultado =
                inventarioRepository.buscarBajoUmbralPorSucursal(santiago.getId());

        if (requiereReposicion) {
            assertEquals(1, resultado.size());
            assertEquals(objetivo.getId(), resultado.get(0).getId());
        } else {
            assertTrue(resultado.isEmpty());
        }
    }

    // Métodos auxiliares para guardar datos válidos de prueba.

    private Sucursal guardarSucursal(String nombre, String ciudad) {
        Sucursal sucursal =
                Sucursal.builder()
                        .nombre(nombre)
                        .direccion("Avenida Central 123")
                        .ciudad(ciudad)
                        .build();

        return entityManager.persist(sucursal);
    }

    private Producto guardarProducto(String nombre) {
        Producto producto =
                Producto.builder()
                        .nombre(nombre)
                        .descripcion("Producto de prueba")
                        .precio(new BigDecimal("1000.00"))
                        .stock(50)
                        .categoria("Prueba")
                        .build();

        return entityManager.persist(producto);
    }

    private InventarioSucursal guardarInventario(
            Sucursal sucursal, Producto producto, int stock, int umbral) {
        InventarioSucursal inventario =
                InventarioSucursal.builder()
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(stock)
                        .umbralReposicion(umbral)
                        .build();

        return inventarioRepository.save(inventario);
    }
}
