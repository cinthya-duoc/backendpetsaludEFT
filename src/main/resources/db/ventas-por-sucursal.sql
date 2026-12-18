-- Migracion EFT: ventas con sucursal y detalles.
-- Ejecutar una sola vez, con la aplicacion detenida.
-- Las ventas historicas se conservan sin asignarles una sucursal.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

-- La columna admite NULL para conservar las ventas anteriores.
ALTER TABLE ventas
    ADD COLUMN sucursal_id BIGINT NULL,
    ADD CONSTRAINT fk_ventas_sucursal
        FOREIGN KEY (sucursal_id)
        REFERENCES sucursales (id);

-- Cada detalle conserva el producto, la cantidad y el precio
-- utilizado en el momento de registrar la venta.
CREATE TABLE detalles_venta (
    id BIGINT NOT NULL AUTO_INCREMENT,
    venta_id BIGINT NOT NULL,
    producto_id BIGINT NOT NULL,
    cantidad INT NOT NULL,
    precio_unitario DECIMAL(9, 2) NOT NULL,
    subtotal DECIMAL(14, 2) NOT NULL,

    PRIMARY KEY (id),

    -- Un producto aparece una sola vez por venta.
    -- Las unidades compradas se expresan en cantidad.
    CONSTRAINT uk_detalle_venta_producto
        UNIQUE (venta_id, producto_id),

    CONSTRAINT fk_detalles_venta
        FOREIGN KEY (venta_id)
        REFERENCES ventas (id),

    CONSTRAINT fk_detalles_producto
        FOREIGN KEY (producto_id)
        REFERENCES productos (id),

    -- Defensa adicional a las validaciones del servicio.
    CONSTRAINT chk_detalles_cantidad
        CHECK (cantidad BETWEEN 1 AND 100000),

    CONSTRAINT chk_detalles_precio
        CHECK (precio_unitario > 0),

    CONSTRAINT chk_detalles_subtotal
        CHECK (subtotal > 0)
) ENGINE = InnoDB;