package com.petsalud.backendpetsalud.entity;

import jakarta.persistence.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Registro de una venta.
 *
 * <p>Las nuevas operaciones tendrán sucursal y detalles con cantidades y precios históricos. El
 * servicio calculará el total.
 */
@Entity
@Table(name = "ventas")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "venta", collectionRelation = "ventas")
public class Venta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime fecha;

    private BigDecimal total;

    @ManyToOne
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /*
     * Sede donde se realiza la venta.
     *
     * La columna admite null para conservar las ventas antiguas,
     * cuya sucursal no fue registrada.
     * El nuevo servicio exigirá sucursal para las nuevas ventas.
     */
    @ManyToOne
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    /*
     * Relación del modelo anterior.
     * Se conserva durante la migración para mantener el historial
     * y adaptar progresivamente el servicio y sus pruebas.
     */
    @ManyToMany
    @JoinTable(
            name = "venta_productos",
            joinColumns = @JoinColumn(name = "venta_id"),
            inverseJoinColumns = @JoinColumn(name = "producto_id"))
    private List<Producto> productos;

    /*
     * Al guardar una venta, JPA guarda también sus detalles.
     * mappedBy indica que DetalleVenta.venta contiene la relación.
     */
    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<DetalleVenta> detalles = new ArrayList<>();

    /**
     * Mantiene ambos lados de la relación. No basta con añadir el detalle a la lista: el detalle
     * también debe conocer su venta.
     */
    public void agregarDetalle(DetalleVenta detalle) {
        if (detalle == null) {
            throw new IllegalArgumentException("El detalle de venta es obligatorio");
        }

        detalle.setVenta(this);
        detalles.add(detalle);
    }
}
