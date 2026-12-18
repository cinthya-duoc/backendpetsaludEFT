-- Migracion EFT: catalogo, atenciones y puntos por servicios.
-- Ejecutar una sola vez, con la aplicacion detenida.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

CREATE TABLE servicios_clinica (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(100) NOT NULL,
    descripcion VARCHAR(500) NULL,
    precio DECIMAL(9, 2) NOT NULL,
    activo BIT(1) NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT uk_servicio_clinica_nombre
        UNIQUE (nombre),

    CONSTRAINT chk_servicio_clinica_precio
        CHECK (precio > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE servicios_realizados (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cita_id BIGINT NOT NULL,
    servicio_id BIGINT NOT NULL,
    usuario_id BIGINT NOT NULL,
    importe_aplicado DECIMAL(9, 2) NOT NULL,
    fecha_atencion DATETIME(6) NOT NULL,
    fecha_registro DATETIME(6) NOT NULL,

    PRIMARY KEY (id),

    -- Impide registrar el mismo servicio dos veces en una cita.
    CONSTRAINT uk_servicio_realizado_cita_servicio
        UNIQUE (cita_id, servicio_id),

    -- Facilita consultar el historial del titular.
    INDEX idx_servicio_realizado_usuario_fecha (
        usuario_id,
        fecha_atencion,
        id
    ),

    -- Facilita los reportes por periodo.
    INDEX idx_servicio_realizado_fecha (fecha_atencion),

    CONSTRAINT fk_servicio_realizado_cita
        FOREIGN KEY (cita_id)
        REFERENCES citas (id),

    CONSTRAINT fk_servicio_realizado_catalogo
        FOREIGN KEY (servicio_id)
        REFERENCES servicios_clinica (id),

    CONSTRAINT fk_servicio_realizado_usuario
        FOREIGN KEY (usuario_id)
        REFERENCES usuarios (id),

    CONSTRAINT chk_servicio_realizado_importe
        CHECK (importe_aplicado > 0)
) ENGINE = InnoDB;

ALTER TABLE recompensas
    -- NULL conserva recompensas manuales y por ventas.
    ADD COLUMN servicio_realizado_id BIGINT NULL,

    -- Una atencion puede originar como maximo una recompensa.
    ADD CONSTRAINT uk_recompensa_servicio_realizado
        UNIQUE (servicio_realizado_id),

    ADD CONSTRAINT fk_recompensa_servicio_realizado
        FOREIGN KEY (servicio_realizado_id)
        REFERENCES servicios_realizados (id),

    -- Una recompensa puede ser manual o tener una sola fuente.
    ADD CONSTRAINT chk_recompensa_origen
        CHECK (
            venta_id IS NULL
            OR servicio_realizado_id IS NULL
        );