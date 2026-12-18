package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** La base se elige antes de ejecutar cada migración: ningún script cambia de esquema. */
class ScriptsPortablesTest {
    @Test
    void lasMigracionesNoSeleccionanUnEsquemaDelEquipo() throws Exception {
        var seleccionDeBase = Pattern.compile("(?im)^\\s*USE\\s+");
        try (var archivos = Files.list(Path.of("src/main/resources/db"))) {
            var scripts = archivos.filter(p -> p.toString().endsWith(".sql")).toList();
            assertFalse(scripts.isEmpty());
            for (Path script : scripts) {
                assertFalse(seleccionDeBase.matcher(Files.readString(script)).find(), script.toString());
            }
        }
    }
}
