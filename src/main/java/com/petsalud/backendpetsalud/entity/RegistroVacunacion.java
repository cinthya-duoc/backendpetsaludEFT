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
 * Registra una vacuna aplicada a la mascota de un expediente.
 *
 * <p>El expediente identifica la mascota y el veterinario. La próxima dosis permitirá generar
 * recordatorios de salud.
 */
@Entity
@Table(name = "registros_vacunacion")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Relation(itemRelation = "vacunacion", collectionRelation = "vacunaciones")
public class RegistroVacunacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*
     * No usamos cascada: guardar o eliminar una vacunación
     * no debe crear ni eliminar el expediente médico.
     */
    @NotNull(message = "El expediente es obligatorio")
    @ManyToOne(optional = false)
    @JoinColumn(name = "expediente_id", nullable = false)
    private ExpedienteMedico expediente;

    @NotBlank(message = "El nombre de la vacuna es obligatorio")
    @Size(max = 100)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "La vacuna contiene caracteres no permitidos")
    @Column(nullable = false, length = 100)
    private String vacuna;

    /*
     * Identifica el lote cuando se dispone de esa información.
     * Se mantiene opcional para admitir registros históricos.
     */
    @Size(max = 100)
    @Pattern(regexp = Patrones.TEXTO_SEGURO, message = "El lote contiene caracteres no permitidos")
    @Column(length = 100)
    private String lote;

    @NotNull(message = "La fecha de aplicación es obligatoria")
    @PastOrPresent(message = "La fecha de aplicación no puede ser futura")
    @Column(name = "fecha_aplicacion", nullable = false)
    private LocalDate fechaAplicacion;

    /*
     * Puede ser null cuando no corresponde programar otra dosis.
     * El servicio comprobará que sea posterior a la aplicación.
     *
     * No usamos @Future: un registro histórico puede conservar
     * una próxima dosis cuya fecha ya pasó.
     */
    @Column(name = "proxima_dosis")
    private LocalDate proximaDosis;

    @Size(max = 500)
    @Pattern(
            regexp = Patrones.TEXTO_SEGURO,
            message = "Las observaciones contienen caracteres no permitidos")
    @Column(length = 500)
    private String observaciones;
}
