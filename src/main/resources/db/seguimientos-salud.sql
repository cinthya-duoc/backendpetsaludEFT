-- Migracion EFT: seguimientos de salud y sus recordatorios.
-- Ejecutar una sola vez, con la aplicacion detenida.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

CREATE TABLE seguimientos_salud (
    id BIGINT NOT NULL AUTO_INCREMENT,
    expediente_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    fecha_programada DATE NOT NULL,
    motivo VARCHAR(500) NOT NULL,
    fecha_creacion DATETIME(6) NOT NULL,

    PRIMARY KEY (id),

    -- Facilita las consultas ordenadas por expediente.
    INDEX idx_seguimiento_expediente_fecha (
        expediente_id,
        fecha_programada,
        id
    ),

    -- Facilita localizar las atenciones proximas.
    INDEX idx_seguimiento_fecha (fecha_programada),

    -- El seguimiento debe pertenecer a un expediente existente.
    -- No elimina automaticamente registros relacionados.
    CONSTRAINT fk_seguimiento_expediente
        FOREIGN KEY (expediente_id)
        REFERENCES expedientes_medicos (id),

    CONSTRAINT chk_seguimiento_tipo
        CHECK (tipo IN ('CONTROL_MEDICO', 'DESPARASITACION'))
) ENGINE = InnoDB;

ALTER TABLE notificaciones
    ADD COLUMN seguimiento_id BIGINT NULL,

    -- Impide dos avisos para el mismo seguimiento.
    ADD CONSTRAINT uk_notificacion_seguimiento
        UNIQUE (seguimiento_id),

    ADD CONSTRAINT fk_notificacion_seguimiento
        FOREIGN KEY (seguimiento_id)
        REFERENCES seguimientos_salud (id),

    -- Admite avisos manuales o asociados a una sola fuente.
    ADD CONSTRAINT chk_notificacion_origen
        CHECK (
            vacunacion_id IS NULL
            OR seguimiento_id IS NULL
        );