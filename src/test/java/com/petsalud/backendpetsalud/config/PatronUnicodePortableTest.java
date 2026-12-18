package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Comprueba el patrón publicado en muestras del plano básico Unicode. */
class PatronUnicodePortableTest {
    @Test
    void coincideConJavaEnMuestrasDeNombresYEntradasInvalidas() {
        Pattern servidor = Pattern.compile(com.petsalud.backendpetsalud.validation.Patrones.NOMBRE);
        Pattern portable = Pattern.compile(PatronUnicodePortable.NOMBRE);
        for (String valor : new String[]{"Alimentos", "Ángela-María", "Ñandú", "中文", "A B", "", "A1", " A", "A--B", "A_B", "🐶"}) {
            assertEquals(servidor.matcher(valor).matches(), portable.matcher(valor).matches(), valor);
        }
    }
}
