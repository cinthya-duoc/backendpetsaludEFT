-- Migracion EFT: historial de vacunaciones.
-- Ejecutar una sola vez, con la aplicacion detenida.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

CREATE TABLE registros_vacunacion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    expediente_id BIGINT NOT NULL,
    vacuna VARCHAR(100) NOT NULL,
    lote VARCHAR(100) NULL,
    fecha_aplicacion DATE NOT NULL,
    proxima_dosis DATE NULL,
    observaciones VARCHAR(500) NULL,

    PRIMARY KEY (id),

    -- Facilita la consulta de vacunas por expediente.
    INDEX idx_vacunacion_expediente (expediente_id),

    -- Facilita localizar las dosis para los recordatorios.
    INDEX idx_vacunacion_proxima_dosis (proxima_dosis),

    -- Solo admite expedientes existentes.
    -- No elimina automaticamente el historial si se borra el expediente.
    CONSTRAINT fk_vacunacion_expediente
        FOREIGN KEY (expediente_id)
        REFERENCES expedientes_medicos (id),

    -- La proxima dosis es opcional, pero debe ser posterior
    -- a la aplicacion cuando se informa.
    CONSTRAINT chk_vacunacion_proxima_dosis
        CHECK (
            proxima_dosis IS NULL
            OR proxima_dosis > fecha_aplicacion
        )
) ENGINE = InnoDB;