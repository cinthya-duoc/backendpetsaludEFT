package com.petsalud.backendpetsalud.service;

import com.petsalud.backendpetsalud.dto.DetalleVentaRequest;
import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;
import com.petsalud.backendpetsalud.repository.VentaRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Registra compras con cantidades y existencias por sucursal.
 *
 * <p>La venta, sus detalles y los descuentos de inventario se confirman dentro de una misma
 * transacción.
 */
@Service
public class VentaSucursalServiceImpl implements VentaSucursalService {

    private final VentaRepository ventaRepository;
    private final UsuarioRepository usuarioRepository;
    private final SucursalRepository sucursalRepository;
    private final InventarioSucursalRepository inventarioRepository;
    private final Validator validator;
    // Asigna los puntos dentro de la misma transacción de la compra.
    private final AsignacionPuntosVentaService asignacionPuntosVentaService;

    public VentaSucursalServiceImpl(
            VentaRepository ventaRepository,
            UsuarioRepository usuarioRepository,
            SucursalRepository sucursalRepository,
            InventarioSucursalRepository inventarioRepository,
            Validator validator,
            AsignacionPuntosVentaService asignacionPuntosVentaService) {
        this.ventaRepository = ventaRepository;
        this.usuarioRepository = usuarioRepository;
        this.sucursalRepository = sucursalRepository;
        this.inventarioRepository = inventarioRepository;
        this.validator = validator;
        this.asignacionPuntosVentaService = asignacionPuntosVentaService;
    }

    @Override
    @Transactional
    public Venta realizarVenta(VentaRequest solicitud) {
        validarSolicitud(solicitud);

        /*
         * TreeMap ordena los productos por ID.
         * Todas las ventas adquieren los bloqueos en ese orden,
         * reduciendo el riesgo de interbloqueos entre compras.
         */
        Map<Long, Integer> cantidades = new TreeMap<>();

        for (DetalleVentaRequest detalle : solicitud.detalles()) {
            Integer anterior = cantidades.putIfAbsent(detalle.productoId(), detalle.cantidad());

            if (anterior != null) {
                throw new IllegalArgumentException(
                        "El producto " + detalle.productoId() + " está repetido en la venta");
            }
        }

        Usuario usuario =
                usuarioRepository
                        .findById(solicitud.usuarioId())
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Usuario no encontrado"));

        validarDatosUsuario(usuario);

        Sucursal sucursal =
                sucursalRepository
                        .findById(solicitud.sucursalId())
                        .orElseThrow(
                                () -> new RecursoNoEncontradoException("Sucursal no encontrada"));

        Map<Long, InventarioSucursal> inventarios = new LinkedHashMap<>();

        /*
         * Primera etapa: bloquear y comprobar TODAS las líneas.
         * No descontamos existencias mientras haya productos
         * pendientes de validación.
         */
        for (Map.Entry<Long, Integer> linea : cantidades.entrySet()) {
            Long productoId = linea.getKey();
            Integer cantidad = linea.getValue();

            InventarioSucursal inventario =
                    inventarioRepository
                            .buscarParaVenta(sucursal.getId(), productoId)
                            .orElseThrow(
                                    () ->
                                            new RecursoNoEncontradoException(
                                                    "El producto "
                                                            + productoId
                                                            + " no tiene inventario "
                                                            + "en la sucursal indicada"));

            if (inventario.getStock() == null || inventario.getStock() < 0) {
                throw new IllegalStateException("El inventario tiene un stock inválido");
            }

            if (inventario.getStock() < cantidad) {
                throw new IllegalArgumentException(
                        "Stock insuficiente para el producto " + productoId);
            }

            // Comprueba también el precio antes de modificar inventarios.
            precioAplicado(inventario.getProducto());

            inventarios.put(productoId, inventario);
        }

        Venta venta =
                Venta.builder()
                        .usuario(usuario)
                        .sucursal(sucursal)
                        .fecha(LocalDateTime.now())
                        .build();

        BigDecimal total = new BigDecimal("0.00");

        /*
         * Segunda etapa: todos los productos están disponibles.
         * Construimos los detalles y descontamos exclusivamente
         * del inventario de la sucursal elegida.
         */
        for (Map.Entry<Long, Integer> linea : cantidades.entrySet()) {
            Long productoId = linea.getKey();
            Integer cantidad = linea.getValue();

            InventarioSucursal inventario = inventarios.get(productoId);

            Producto producto = inventario.getProducto();
            BigDecimal precioUnitario = precioAplicado(producto);

            BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(cantidad));

            DetalleVenta detalle =
                    DetalleVenta.builder()
                            .producto(producto)
                            .cantidad(cantidad)
                            .precioUnitario(precioUnitario)
                            .subtotal(subtotal)
                            .build();

            // Mantiene venta → detalle y detalle → venta.
            venta.agregarDetalle(detalle);

            inventario.setStock(inventario.getStock() - cantidad);

            inventarioRepository.save(inventario);
            total = total.add(subtotal);
        }

        venta.setTotal(total);

        /*
         * Conservamos temporalmente la relación anterior para
         * los enlaces y consumidores que todavía la utilizan.
         * Los detalles son los que registran cantidades y precios.
         */
        venta.setProductos(
                new ArrayList<>(
                        inventarios.values().stream()
                                .map(InventarioSucursal::getProducto)
                                .toList()));

        /*
         * CascadeType.ALL guarda los detalles junto con la venta.
         * No modificamos Producto.stock.
         */
        // Guarda la venta y sus detalles antes de calcular su recompensa.
        Venta guardada = ventaRepository.save(venta);

        /*
         * Esta llamada pasa por otro servicio de Spring y comparte
         * la transacción iniciada por realizarVenta.
         *
         * Si falla la asignación, se revierten también la venta,
         * sus detalles y el descuento de inventario.
         */
        asignacionPuntosVentaService.asignarPorVenta(guardada.getId());

        return guardada;
    }

    private void validarSolicitud(VentaRequest solicitud) {
        if (solicitud == null) {
            throw new IllegalArgumentException("Los datos de la venta son obligatorios");
        }

        /*
         * Ejecuta también las validaciones de cada detalle.
         * Protege llamadas directas al servicio, sin HTTP.
         */
        var errores = validator.validate(solicitud);

        if (!errores.isEmpty()) {
            String mensaje =
                    errores.stream()
                            .map(this::describirError)
                            .sorted()
                            .collect(Collectors.joining("; "));

            throw new IllegalArgumentException(mensaje);
        }
    }

    private void validarDatosUsuario(Usuario usuario) {
        if (!StringUtils.hasText(usuario.getNombre())
                || !StringUtils.hasText(usuario.getApellido())
                || !StringUtils.hasText(usuario.getEmail())
                || !StringUtils.hasText(usuario.getDireccion())) {

            throw new IllegalArgumentException("El usuario tiene datos incompletos");
        }
    }

    private BigDecimal precioAplicado(Producto producto) {
        BigDecimal precio = producto.getPrecio();

        if (precio == null || precio.signum() <= 0) {
            throw new IllegalStateException("El producto tiene un precio inválido");
        }

        /*
         * Conservamos dos decimales sin redondear silenciosamente.
         * El catálogo ya limita sus precios a dos decimales.
         */
        return precio.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String describirError(ConstraintViolation<VentaRequest> error) {
        return error.getPropertyPath() + ": " + error.getMessage();
    }
}
