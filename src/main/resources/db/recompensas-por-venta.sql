-- Migracion EFT: relacion entre recompensa y venta.
-- Ejecutar una sola vez, con la aplicacion detenida.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

-- NULL permite conservar recompensas historicas y manuales.
ALTER TABLE recompensas
    ADD COLUMN venta_id BIGINT NULL,

    -- Una venta puede tener como maximo una recompensa asociada.
    -- MySQL permite varias filas con NULL en esta columna unica.
    ADD CONSTRAINT uk_recompensa_venta
        UNIQUE (venta_id),

    -- Una recompensa solo puede referenciar una venta existente.
    -- No eliminamos recompensas automaticamente al borrar una venta.
    ADD CONSTRAINT fk_recompensa_venta
        FOREIGN KEY (venta_id)
        REFERENCES ventas (id);