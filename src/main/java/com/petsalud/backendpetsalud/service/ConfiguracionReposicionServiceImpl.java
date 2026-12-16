package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;
import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ConfiguracionReposicionRepository;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.ProveedorRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Valida y registra las reglas de abastecimiento por inventario.
 *
 * <p>No modifica existencias ni genera pedidos. Esas operaciones tendrán sus propias reglas y
 * servicios.
 */
@Service
@Transactional(readOnly = true)
public class ConfiguracionReposicionServiceImpl implements ConfiguracionReposicionService {

    private final ConfiguracionReposicionRepository configuracionRepository;
    private final InventarioSucursalRepository inventarioRepository;
    private final ProveedorRepository proveedorRepository;
    private final SucursalRepository sucursalRepository;

    // Inyección por constructor para facilitar las pruebas.
    public ConfiguracionReposicionServiceImpl(
            ConfiguracionReposicionRepository configuracionRepository,
            InventarioSucursalRepository inventarioRepository,
            ProveedorRepository proveedorRepository,
            SucursalRepository sucursalRepository) {
        this.configuracionRepository = configuracionRepository;
        this.inventarioRepository = inventarioRepository;
        this.proveedorRepository = proveedorRepository;
        this.sucursalRepository = sucursalRepository;
    }

    @Override
    @Transactional
    public ConfiguracionReposicion registrarConfiguracion(
            Long inventarioId, Long proveedorId, Integer cantidadReposicion) {
        /*
         * Validamos antes de consultar la base de datos.
         * Esto protege también las llamadas directas al servicio.
         */
        validarIdentificador(inventarioId, "inventarioId");
        validarIdentificador(proveedorId, "proveedorId");
        validarCantidad(cantidadReposicion);

        InventarioSucursal inventario =
                inventarioRepository
                        .findById(inventarioId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Inventario no encontrado"));

        Proveedor proveedor =
                proveedorRepository
                        .findById(proveedorId)
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Proveedor no encontrado"));

        /*
         * Cada inventario admite una sola configuración.
         * La restricción única de la tabla respalda esta regla
         * si hay solicitudes de creación simultáneas.
         */
        boolean yaConfigurado = configuracionRepository.existsByInventario_Id(inventarioId);

        if (yaConfigurado) {
            throw new IllegalArgumentException(
                    "El inventario ya tiene una configuración de reposición");
        }

        /*
         * Utilizamos las entidades recuperadas del repositorio.
         * La sucursal y el producto se obtienen mediante inventario;
         * no repetimos esas relaciones en la configuración.
         */
        ConfiguracionReposicion configuracion =
                ConfiguracionReposicion.builder()
                        .inventario(inventario)
                        .proveedor(proveedor)
                        .cantidadReposicion(cantidadReposicion)
                        .build();

        return configuracionRepository.save(configuracion);
    }

    @Override
    public ConfiguracionReposicion obtenerPorInventario(Long inventarioId) {
        validarIdentificador(inventarioId, "inventarioId");

        /*
         * Si no existe una configuración para ese ID de inventario,
         * respondemos con un recurso no encontrado.
         */
        return configuracionRepository
                .findByInventario_Id(inventarioId)
                .orElseThrow(
                        () ->
                                new RecursoNoEncontradoException(
                                        "Configuración de reposición no encontrada"));
    }

    @Override
    public List<ConfiguracionReposicion> listarPorSucursal(Long sucursalId) {
        validarIdentificador(sucursalId, "sucursalId");

        /*
         * Distinguimos una sucursal inexistente de una sede
         * que existe pero aún no tiene configuraciones.
         */
        if (!sucursalRepository.existsById(sucursalId)) {
            throw new RecursoNoEncontradoException("Sucursal no encontrada");
        }

        return configuracionRepository.findByInventario_Sucursal_Id(sucursalId);
    }

    private void validarIdentificador(Long id, String campo) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(campo + " debe ser un identificador positivo");
        }
    }

    private void validarCantidad(Integer cantidad) {
        if (cantidad == null || cantidad < 1 || cantidad > 100000) {

            throw new IllegalArgumentException(
                    "La cantidad de reposición debe estar entre 1 y 100000");
        }
    }
}
