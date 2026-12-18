-- Migracion EFT: resultados de laboratorio del historial medico.
-- Ejecutar una sola vez, con la aplicacion detenida.

-- Antes de ejecutar: selecciona explícitamente la base de destino con USE.

CREATE TABLE resultados_laboratorio (
    id BIGINT NOT NULL AUTO_INCREMENT,
    expediente_id BIGINT NOT NULL,
    examen VARCHAR(150) NOT NULL,
    laboratorio VARCHAR(150) NOT NULL,
    fecha_muestra DATE NOT NULL,
    fecha_resultado DATE NOT NULL,
    resultado VARCHAR(2000) NOT NULL,
    observaciones VARCHAR(1000) NULL,

    PRIMARY KEY (id),

    -- Facilita la consulta y ordenacion dentro de un expediente.
    INDEX idx_resultado_expediente_fecha (
        expediente_id,
        fecha_resultado,
        id
    ),

    -- El resultado debe pertenecer a un expediente existente.
    -- No elimina automaticamente el historial clinico.
    CONSTRAINT fk_resultado_laboratorio_expediente
        FOREIGN KEY (expediente_id)
        REFERENCES expedientes_medicos (id),

    -- Admite resultado y muestra del mismo dia.
    CONSTRAINT chk_resultado_laboratorio_fechas
        CHECK (fecha_resultado >= fecha_muestra)
) ENGINE = InnoDB;