package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.ProductoRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gestiona las existencias de productos por sucursal.
 *
 * <p>El stock recibido corresponde exclusivamente a la sede indicada. No modifica el stock general
 * que todavía conserva Producto.
 */
@Service
@Transactional(readOnly = true)
public class InventarioSucursalServiceImpl implements InventarioSucursalService {

    private final InventarioSucursalRepository inventarioRepository;
    private final SucursalRepository sucursalRepository;
    private final ProductoRepository productoRepository;

    // Inyección por constructor para facilitar las pruebas del servicio.
    public InventarioSucursalServiceImpl(
            InventarioSucursalRepository inventarioRepository,
            SucursalRepository sucursalRepository,
            ProductoRepository productoRepository) {
        this.inventarioRepository = inventarioRepository;
        this.sucursalRepository = sucursalRepository;
        this.productoRepository = productoRepository;
    }

    @Override
    @Transactional
    public InventarioSucursal registrarInventario(
            Long sucursalId, Long productoId, Integer stock, Integer umbralReposicion) {
        /*
         * Validamos antes de consultar los repositorios.
         * Estas comprobaciones también protegen las llamadas
         * realizadas directamente desde otro servicio.
         */
        validarIdentificador(sucursalId, "sucursalId");
        validarIdentificador(productoId, "productoId");
        validarCantidad(stock, "stock");
        validarCantidad(umbralReposicion, "umbralReposicion");

        Sucursal sucursal = buscarSucursal(sucursalId);
        Producto producto = buscarProducto(productoId);

        /*
         * Una combinación existente debe consultarse o actualizarse,
         * no registrarse otra vez.
         *
         * La restricción única de la tabla también protege esta regla
         * si dos solicitudes intentan crearla simultáneamente.
         */
        boolean existe =
                inventarioRepository.existsBySucursal_IdAndProducto_Id(sucursalId, productoId);

        if (existe) {
            throw new IllegalArgumentException("El producto ya tiene inventario en esta sucursal");
        }

        /*
         * Construimos el registro con las entidades encontradas.
         * El ID y la versión quedan a cargo de JPA.
         */
        InventarioSucursal inventario =
                InventarioSucursal.builder()
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(stock)
                        .umbralReposicion(umbralReposicion)
                        .build();

        return inventarioRepository.save(inventario);
    }

    @Override
    public InventarioSucursal obtenerInventario(Long sucursalId, Long productoId) {
        validarIdentificador(sucursalId, "sucursalId");
        validarIdentificador(productoId, "productoId");

        return inventarioRepository
                .findBySucursal_IdAndProducto_Id(sucursalId, productoId)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Inventario no encontrado para la "
                                                + "sucursal y el producto indicados"));
    }

    @Override
    public List<InventarioSucursal> listarPorSucursal(Long sucursalId) {
        validarIdentificador(sucursalId, "sucursalId");

        /*
         * Distinguimos entre:
         * - Sucursal inexistente: error.
         * - Sucursal existente sin inventario: lista vacía.
         */
        buscarSucursal(sucursalId);

        return inventarioRepository.findBySucursal_Id(sucursalId);
    }

    @Override
    public List<InventarioSucursal> listarBajoUmbral(Long sucursalId) {
        validarIdentificador(sucursalId, "sucursalId");
        buscarSucursal(sucursalId);

        /*
         * Cada registro se compara con su propio umbral.
         * Esta consulta identifica necesidades de reposición;
         * la creación automática de pedidos se añadirá después.
         */
        return inventarioRepository.buscarBajoUmbralPorSucursal(sucursalId);
    }

    private Sucursal buscarSucursal(Long sucursalId) {
        return sucursalRepository
                .findById(sucursalId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
    }

    private Producto buscarProducto(Long productoId) {
        return productoRepository
                .findById(productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto no encontrado"));
    }

    private void validarIdentificador(Long id, String campo) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(campo + " debe ser un identificador positivo");
        }
    }

    private void validarCantidad(Integer cantidad, String campo) {
        if (cantidad == null || cantidad < 0 || cantidad > 100000) {

            throw new IllegalArgumentException(campo + " debe estar entre 0 y 100000");
        }
    }
}
