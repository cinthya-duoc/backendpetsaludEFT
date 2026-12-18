package com.petsalud.backendpetsalud.entity;

import com.petsalud.backendpetsalud.validation.Patrones;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDate;

/**
 * Registra el resultado de un examen en el historial médico.
 *
 * <p>El expediente identifica la mascota y el veterinario. Esta versión almacena resultados
 * textuales, sin archivos adjuntos.
 */
@Entity
@Table(name = "resultados_laboratorio")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "resultado-laboratorio", collectionRelation = "resultados-laboratorio")
public class ResultadoLaboratorio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * No usamos cascada: guardar o eliminar un resultado
     * no debe crear ni eliminar el expediente.
     */
    @NotNull(message = "El expediente es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "expediente_id", nullable = false)
    private ExpedienteMedico expediente;

    @NotBlank(message = "El nombre del examen es obligatorio")
    @Size(max = 150)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El examen contiene caracteres no permitidos")
    @Column(nullable = false, length = 150)
    private String examen;

    @NotBlank(message = "El laboratorio es obligatorio")
    @Size(max = 150)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El laboratorio contiene caracteres no permitidos")
    @Column(nullable = false, length = 150)
    private String laboratorio;

    @NotNull(message = "La fecha de toma de muestra es obligatoria")
    @PastOrPresent(message = "La fecha de toma de muestra no puede ser futura")
    @Column(name = "fecha_muestra", nullable = false)
    private LocalDate fechaMuestra;

    @NotNull(message = "La fecha del resultado es obligatoria")
    @PastOrPresent(message = "La fecha del resultado no puede ser futura")
    @Column(name = "fecha_resultado", nullable = false)
    private LocalDate fechaResultado;

    @NotBlank(message = "El resultado es obligatorio")
    @Size(max = 2000)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "El resultado contiene caracteres no permitidos")
    @Column(nullable = false, length = 2000)
    private String resultado;

    @Size(max = 1000)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "Las observaciones contienen caracteres no permitidos")
    @Column(length = 1000)
    private String observaciones;
}
