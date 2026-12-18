-- Relacion opcional entre notificacion y vacunacion.
-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

ALTER TABLE notificaciones
    ADD COLUMN vacunacion_id BIGINT NULL,

    -- Una vacunacion no puede tener dos avisos asociados.
    ADD CONSTRAINT uk_notificacion_vacunacion
        UNIQUE (vacunacion_id),

    -- La vacunacion relacionada debe existir.
    ADD CONSTRAINT fk_notificacion_vacunacion
        FOREIGN KEY (vacunacion_id)
        REFERENCES registros_vacunacion (id);