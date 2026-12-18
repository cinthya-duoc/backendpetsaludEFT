package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Contrasta el patrón ECMAScript con las letras conocidas por Java, usando Node si está instalado. */
class PatronUnicodeJavascriptTest {
    @TempDir Path temporal;
    @Test
    void patronJavascriptCoincideConJavaParaTodoUnicode() throws Exception {
        try {
            int estado = new ProcessBuilder("node", "--version").redirectErrorStream(true).start().waitFor();
            Assumptions.assumeTrue(estado == 0, "Node.js no está disponible");
        } catch (java.io.IOException noInstalado) {
            Assumptions.abort("Node.js no está instalado; ejecutar esta comprobación donde esté disponible");
        }
        byte[] letras = new byte[Character.MAX_CODE_POINT + 1];
        for (int i = 0; i < letras.length; i++) letras[i] = (byte) (Character.isLetter(i) ? 1 : 0);
        Path esperado = temporal.resolve("letras.bin"); Files.write(esperado, letras);
        Path patron = temporal.resolve("patron.json");
        Files.writeString(patron, new ObjectMapper().writeValueAsString(PatronUnicodePortable.NOMBRE));
        Path script = temporal.resolve("comparar.js");
        Files.writeString(script, """
            const fs = require('fs');
            const expresion = new RegExp(JSON.parse(fs.readFileSync(process.argv[2], 'utf8')));
            const letras = fs.readFileSync(process.argv[3]);
            for (let i = 0; i < letras.length; i++) {
              if (expresion.test(String.fromCodePoint(i)) !== Boolean(letras[i])) {
                console.error('Diferencia Unicode:', i.toString(16)); process.exit(1);
              }
            }
            for (const [valor, esperado] of [['Ángela-María',true],['中文',true],['𐐀',true],
                  ['A1',false],['A--B',false],['🐶',false]]) {
              if (expresion.test(valor) !== esperado) process.exit(2);
            }
            """);
        Process proceso = new ProcessBuilder("node", script.toString(), patron.toString(), esperado.toString())
                .redirectErrorStream(true).start();
        String salida = new String(proceso.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, proceso.waitFor(), salida);
    }
}
