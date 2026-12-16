package com.petsalud.backendpetsalud.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Proveedor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;

/**
 * Comprueba la persistencia y las consultas de proveedores.
 *
 * <p>Usa H2 en memoria y repositorios reales, sin Mockito. Cada prueba se revierte automáticamente
 * al finalizar.
 */
@DataJpaTest(
        properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class ProveedorRepositoryTest {

    @Autowired private ProveedorRepository proveedorRepository;

    @Autowired private TestEntityManager entityManager;

    @Test
    void guardaYRecuperaLosDatosDelProveedor() {
        Proveedor guardado =
                proveedorRepository.saveAndFlush(
                        nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        Long id = guardado.getId();
        assertNotNull(id);

        /*
         * Vaciamos la caché de entidades para que la consulta
         * recupere los datos almacenados en la base de pruebas.
         */
        entityManager.clear();

        Proveedor recuperado = proveedorRepository.findById(id).orElseThrow();

        assertEquals(id, recuperado.getId());
        assertEquals("Distribuidora Central", recuperado.getNombre());
        assertEquals("ventas@ejemplo.cl", recuperado.getEmail());
        assertEquals("+56912345678", recuperado.getTelefono());
    }

    @Test
    void buscaPorEmailSinDistinguirMayusculas() {
        Proveedor guardado =
                proveedorRepository.saveAndFlush(
                        nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        entityManager.clear();

        Optional<Proveedor> resultado =
                proveedorRepository.findByEmailIgnoreCase("VENTAS@EJEMPLO.CL");

        assertTrue(resultado.isPresent());
        assertEquals(guardado.getId(), resultado.orElseThrow().getId());
    }

    @Test
    void buscaPorEmailAunqueElRegistroTengaMayusculas() {
        /*
         * Guardamos directamente en el repositorio para comprobar
         * IgnoreCase en ambas direcciones.
         *
         * En el flujo normal, el servicio guarda el email
         * convertido a minúsculas.
         */
        Proveedor guardado =
                proveedorRepository.saveAndFlush(
                        nuevoProveedor("Distribuidora Central", "Ventas@Ejemplo.cl"));

        entityManager.clear();

        Proveedor encontrado =
                proveedorRepository.findByEmailIgnoreCase("ventas@ejemplo.cl").orElseThrow();

        assertEquals(guardado.getId(), encontrado.getId());
    }

    @Test
    void devuelveOptionalVacioCuandoElEmailNoExiste() {
        proveedorRepository.saveAndFlush(
                nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        Optional<Proveedor> resultado =
                proveedorRepository.findByEmailIgnoreCase("otro@ejemplo.cl");

        assertTrue(resultado.isEmpty());
    }

    @Test
    void detectaEmailExistenteSinDistinguirMayusculas() {
        proveedorRepository.saveAndFlush(
                nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        entityManager.clear();

        assertTrue(proveedorRepository.existsByEmailIgnoreCase("VENTAS@EJEMPLO.CL"));
    }

    @Test
    void indicaQueUnEmailDiferenteNoEstaRegistrado() {
        proveedorRepository.saveAndFlush(
                nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        assertFalse(proveedorRepository.existsByEmailIgnoreCase("contacto@costa.cl"));
    }

    @Test
    void laBaseRechazaDosProveedoresConElMismoEmail() {
        proveedorRepository.saveAndFlush(
                nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        Proveedor duplicado = nuevoProveedor("Otra Distribuidora", "ventas@ejemplo.cl");

        /*
         * No pasamos por el servicio: la propia base debe rechazar
         * el duplicado mediante la restricción uk_proveedor_email.
         *
         * saveAndFlush fuerza la escritura dentro de assertThrows.
         */
        assertThrows(
                DataIntegrityViolationException.class,
                () -> proveedorRepository.saveAndFlush(duplicado));
    }

    @Test
    void permiteRegistrarProveedoresConEmailsDiferentes() {
        Proveedor primero =
                proveedorRepository.saveAndFlush(
                        nuevoProveedor("Distribuidora Central", "ventas@ejemplo.cl"));

        Proveedor segundo =
                proveedorRepository.saveAndFlush(
                        nuevoProveedor("Distribuidora Costa", "contacto@costa.cl"));

        entityManager.clear();

        assertNotEquals(primero.getId(), segundo.getId());

        assertTrue(proveedorRepository.findById(primero.getId()).isPresent());

        assertTrue(proveedorRepository.findById(segundo.getId()).isPresent());
    }

    // Prepara una entidad nueva con los demás campos válidos.
    private Proveedor nuevoProveedor(String nombre, String email) {
        return Proveedor.builder().nombre(nombre).email(email).telefono("+56912345678").build();
    }
}
