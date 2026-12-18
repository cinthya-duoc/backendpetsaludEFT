package com.petsalud.backendpetsalud.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Convierte las letras Unicode que reconoce Java en rangos de unidades UTF-16 compatibles con
 * expresiones ECMAScript sin banderas. Incluye pares sustitutos para letras fuera del plano BMP.
 * La versión Unicode es la del JDK que genera la especificación; el servidor conserva @Pattern.
 */
final class PatronUnicodePortable {
    static final String NOMBRE = construir();
    private PatronUnicodePortable() {}

    private static String construir() {
        String bmp = rangos(0, 0xffff, Character::isLetter);
        List<String> astrales = new ArrayList<>();
        int inicio = -1;
        String anterior = null;
        for (int alto = 0xd800; alto <= 0xdbff + 1; alto++) {
            final int h = alto;
            String bajos = alto <= 0xdbff
                    ? rangos(0xdc00, 0xdfff,
                            bajo -> Character.isLetter(Character.toCodePoint((char) h, (char) bajo)))
                    : "";
            if (!bajos.equals(anterior)) {
                if (anterior != null && !anterior.isEmpty()) {
                    astrales.add(clase(inicio, alto - 1) + "[" + anterior + "]");
                }
                inicio = alto;
                anterior = bajos;
            }
        }
        String letra = "(?:[" + bmp + "]" + (astrales.isEmpty() ? "" : "|" + String.join("|", astrales)) + ")";
        return "^" + letra + "+(?:[ -]" + letra + "+)*$";
    }

    private static String rangos(int desde, int hasta, java.util.function.IntPredicate cumple) {
        StringBuilder salida = new StringBuilder();
        int inicio = -1;
        for (int n = desde; n <= hasta + 1; n++) {
            boolean valido = n <= hasta && cumple.test(n);
            if (valido && inicio < 0) inicio = n;
            if (!valido && inicio >= 0) {
                salida.append(unidad(inicio));
                if (n - 1 > inicio) salida.append('-').append(unidad(n - 1));
                inicio = -1;
            }
        }
        return salida.toString();
    }
    private static String clase(int desde, int hasta) {
        return "[" + unidad(desde) + (desde == hasta ? "" : "-" + unidad(hasta)) + "]";
    }
    private static String unidad(int c) { return String.format("\\u%04X", c); }
}
