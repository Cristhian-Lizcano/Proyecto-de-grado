package co.edu.uis.simon.repositorio.grupos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class GrupoDtos {

    private GrupoDtos() {
    }

    public record GuardarGrupo(
            @NotBlank @Size(max = 150) String nombre,
            @NotBlank @Size(max = 20) String periodoAcademico,
            @NotNull Integer tutorId,
            @NotNull Integer videojuegoId) {
    }

    public record GrupoRespuesta(Integer id, String nombre, String periodoAcademico, Integer tutorId,
                                 String tutorNombre, Integer videojuegoId, String videojuegoNombre,
                                 long cantidadEstudiantes) {
    }

    public record GuardarEstudiante(
            @NotBlank @Size(max = 30) String codigoEstudiantil,
            @NotBlank @Size(max = 150) String nombreCompleto) {
    }

    public record EstudianteRespuesta(Integer id, String codigoEstudiantil, String nombreCompleto, Integer grupoId) {
        public static EstudianteRespuesta de(Estudiante e) {
            return new EstudianteRespuesta(e.getId(), e.getCodigoEstudiantil(), e.getNombreCompleto(),
                    e.getGrupo() == null ? null : e.getGrupo().getId());
        }
    }

    /** Estudiante inscrito en un grupo, con el resumen de sus partidas para la lista del grupo. */
    public record EstudianteDelGrupo(Integer id, String codigoEstudiantil, String nombreCompleto, Integer grupoId,
                                     long cantidadPartidas, java.time.OffsetDateTime ultimaPartida) {
    }

    /** Estudiante que llegó desde un videojuego sin estar inscrito en un grupo. */
    public record EstudianteSinAsignar(Integer id, String codigoEstudiantil, String nombreCompleto,
                                       long cantidadPartidas, java.time.OffsetDateTime primeraPartida,
                                       java.time.OffsetDateTime ultimaPartida, String videojuegos,
                                       List<Integer> videojuegoIds) {
    }

    public record AsignarEstudiante(@NotNull Integer grupoId, @Size(max = 150) String nombreCompleto) {
    }

    public record ImportarEstudiantes(@NotEmpty @Valid List<GuardarEstudiante> estudiantes) {
    }

    public record ResultadoImportacion(int creados, int omitidos, List<String> codigosOmitidos) {
    }
}
