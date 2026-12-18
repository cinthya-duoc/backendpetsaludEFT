package com.petsalud.backendpetsalud.repository;

import com.petsalud.backendpetsalud.dto.ProductoVendidoResumen;
import com.petsalud.backendpetsalud.dto.TendenciaCompraResumen;
import com.petsalud.backendpetsalud.entity.DetalleVenta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Consultas de persistencia y análisis de detalles de venta. */
public interface DetalleVentaRepository extends JpaRepository<DetalleVenta, Long> {

    /**
     * Agrupa las ventas por producto durante un intervalo.
     *
     * <p>desde: incluido. hastaExclusivo: excluido. sucursalId: si es null, considera todas las
     * sucursales.
     *
     * <p>Ordena primero por unidades vendidas y utiliza el ID del producto para resolver empates de
     * forma estable.
     */
    @Query(
            """
            SELECT
                detalle.producto.id AS productoId,
                detalle.producto.nombre AS nombre,
                SUM(detalle.cantidad) AS unidadesVendidas,
                COUNT(DISTINCT venta.id) AS numeroVentas,
                SUM(detalle.subtotal) AS importeVendido
            FROM DetalleVenta detalle
            JOIN detalle.venta venta
            WHERE venta.fecha >= :desde
              AND venta.fecha < :hastaExclusivo
              AND (
                  :sucursalId IS NULL
                  OR venta.sucursal.id = :sucursalId
              )
            GROUP BY detalle.producto.id, detalle.producto.nombre
            ORDER BY SUM(detalle.cantidad) DESC, detalle.producto.id ASC
            """)
    List<ProductoVendidoResumen> resumirProductosVendidos(
            @Param("desde") LocalDateTime desde,
            @Param("hastaExclusivo") LocalDateTime hastaExclusivo,
            @Param("sucursalId") Long sucursalId);

    /**
     * Agrupa las compras por día, en orden cronológico.
     *
     * <p>El inicio está incluido y el final está excluido. Si sucursalId es null, considera todas
     * las sucursales.
     *
     * <p>COUNT DISTINCT evita contar varias veces una venta que contiene más de un detalle.
     */
    @Query(
            """
            SELECT
                YEAR(venta.fecha) AS anio,
                MONTH(venta.fecha) AS mes,
                DAY(venta.fecha) AS dia,
                COUNT(DISTINCT venta.id) AS numeroVentas,
                SUM(detalle.cantidad) AS unidadesVendidas,
                SUM(detalle.subtotal) AS importeVendido
            FROM DetalleVenta detalle
            JOIN detalle.venta venta
            WHERE venta.fecha >= :desde
              AND venta.fecha < :hastaExclusivo
              AND (
                  :sucursalId IS NULL
                  OR venta.sucursal.id = :sucursalId
              )
            GROUP BY
                YEAR(venta.fecha),
                MONTH(venta.fecha),
                DAY(venta.fecha)
            ORDER BY
                YEAR(venta.fecha),
                MONTH(venta.fecha),
                DAY(venta.fecha)
            """)
    List<TendenciaCompraResumen> resumirTendenciaDiaria(
            @Param("desde") LocalDateTime desde,
            @Param("hastaExclusivo") LocalDateTime hastaExclusivo,
            @Param("sucursalId") Long sucursalId);
}
