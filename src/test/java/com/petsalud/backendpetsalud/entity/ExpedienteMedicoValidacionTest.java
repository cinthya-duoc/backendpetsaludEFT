package com.petsalud.backendpetsalud.entity;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

class ExpedienteMedicoValidacionTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void prepararValidador() {
        // Usamos las restricciones reales declaradas en la entidad.
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        factory.close();
    }

    @Test
    void aceptaLosCamposClinicosCompletos() {
        ExpedienteMedico registro = registroValido();

        assertTrue(
                validator.validate(registro).isEmpty(),
                "Un registro con campos clínicos válidos no debe tener infracciones");
    }

    @ParameterizedTest(name = "{0}: rechaza valor [{1}]")
    @MethodSource("camposObligatoriosInvalidos")
    void rechazaCamposClinicosAusentesOVacios(String campo, String valor) {
        ExpedienteMedico registro = registroValido();

        // Modificamos un solo campo para identificar la causa del rechazo.
        switch (campo) {
            case "descripcion" -> registro.setDescripcion(valor);
            case "diagnostico" -> registro.setDiagnostico(valor);
            case "tratamiento" -> registro.setTratamiento(valor);
            default -> throw new IllegalArgumentException("Campo desconocido");
        }

        var infracciones = validator.validate(registro);

        assertFalse(infracciones.isEmpty());

        assertTrue(
                infracciones.stream()
                        .anyMatch(
                                infraccion ->
                                        infraccion.getPropertyPath().toString().equals(campo)
                                                && infraccion
                                                        .getConstraintDescriptor()
                                                        .getAnnotation()
                                                        .annotationType()
                                                        .equals(
                                                                jakarta.validation.constraints
                                                                        .NotBlank.class)),
                "Debe detectarse la restricción NotBlank en " + campo);
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> camposObligatoriosInvalidos() {
        // Cada campo se prueba con null, cadena vacía y espacios.
        return Stream.of("descripcion", "diagnostico", "tratamiento")
                .flatMap(
                        campo ->
                                Stream.of(
                                        org.junit.jupiter.params.provider.Arguments.of(
                                                campo, (String) null),
                                        org.junit.jupiter.params.provider.Arguments.of(campo, ""),
                                        org.junit.jupiter.params.provider.Arguments.of(
                                                campo, "   ")));
    }

    private static ExpedienteMedico registroValido() {
        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");
        return registro;
    }

    @ParameterizedTest(name = "{0}: acepta exactamente 1000 caracteres")
    @MethodSource("camposClinicos")
    void aceptaElLimiteDeMilCaracteres(String campo) {
        ExpedienteMedico registro = registroValido();
        asignarCampo(registro, campo, "a".repeat(1000));

        assertTrue(
                validator.validate(registro).isEmpty(),
                "El límite de 1000 caracteres debe aceptarse en " + campo);
    }

    @ParameterizedTest(name = "{0}: rechaza 1001 caracteres")
    @MethodSource("camposClinicos")
    void rechazaTextosQueSuperanElLimite(String campo) {
        ExpedienteMedico registro = registroValido();
        asignarCampo(registro, campo, "a".repeat(1001));

        // Identificamos la restricción exacta que debe detectar el exceso.
        assertTrue(
                validator.validate(registro).stream()
                        .anyMatch(
                                infraccion ->
                                        infraccion.getPropertyPath().toString().equals(campo)
                                                && infraccion
                                                        .getConstraintDescriptor()
                                                        .getAnnotation()
                                                        .annotationType()
                                                        .equals(
                                                                jakarta.validation.constraints.Size
                                                                        .class)),
                "Debe detectarse la restricción Size en " + campo);
    }

    @ParameterizedTest(name = "{0}: rechaza etiquetas HTML")
    @MethodSource("camposClinicos")
    void rechazaTextoConEtiquetasHtml(String campo) {
        ExpedienteMedico registro = registroValido();
        asignarCampo(registro, campo, "<script>alert(1)</script>");

        // Comprobamos la lista de caracteres permitidos de la entidad.
        assertTrue(
                validator.validate(registro).stream()
                        .anyMatch(
                                infraccion ->
                                        infraccion.getPropertyPath().toString().equals(campo)
                                                && infraccion
                                                        .getConstraintDescriptor()
                                                        .getAnnotation()
                                                        .annotationType()
                                                        .equals(
                                                                jakarta.validation.constraints
                                                                        .Pattern.class)),
                "Debe detectarse la restricción Pattern en " + campo);
    }

    static Stream<String> camposClinicos() {
        return Stream.of("descripcion", "diagnostico", "tratamiento");
    }

    // Método auxiliar: permite cambiar un campo sin repetir la preparación.
    private static void asignarCampo(ExpedienteMedico registro, String campo, String valor) {

        switch (campo) {
            case "descripcion" -> registro.setDescripcion(valor);
            case "diagnostico" -> registro.setDiagnostico(valor);
            case "tratamiento" -> registro.setTratamiento(valor);
            default -> throw new IllegalArgumentException("Campo desconocido");
        }
    }
}
