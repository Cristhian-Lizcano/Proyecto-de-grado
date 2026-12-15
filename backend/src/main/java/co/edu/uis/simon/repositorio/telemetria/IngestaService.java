package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.grupos.Estudiante;
import co.edu.uis.simon.repositorio.grupos.EstudianteRepository;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoDato;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.Variable;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Núcleo común de almacenamiento de partidas, usado tanto por la API de recepción (PUSH) como por la lectura de
 * las APIs de los videojuegos (API). Resuelve al estudiante, guarda la partida con sus datos libres en JSONB y
 * descubre las variables nuevas para el esquema del videojuego.
 */
@Service
@RequiredArgsConstructor
public class IngestaService {

    private final PartidaRepository partidas;
    private final EstudianteRepository estudiantes;
    private final VideojuegoRepository videojuegos;

    public record Resultado(UUID partidaId, boolean nueva, boolean sinAsignar, int eventos, List<String> advertencias) {
    }

    /**
     * Registra una partida de forma idempotente (si el identificador ya existe no se duplica).
     *
     * @param estricto   si es verdadero, rechaza valores cuyo tipo no coincide con el declarado en el esquema
     * @param acumulador si no es nulo, las variables observadas se acumulan para aplicarlas al final de un lote;
     *                   si es nulo, se agregan al esquema en esta misma transacción
     */
    @Transactional
    public Resultado registrar(Integer videojuegoId, PartidaEntrante p, OrigenPartida origen, boolean estricto,
                               DescubridorEsquema acumulador) {
        Optional<Partida> existente = partidas.findById(p.partidaId());
        if (existente.isPresent()) {
            if (!existente.get().getVideojuego().getId().equals(videojuegoId)) {
                throw new ReglaNegocioException(HttpStatus.CONFLICT, "El identificador de partida ya está en uso");
            }
            return new Resultado(p.partidaId(), false, existente.get().getEstudiante().getGrupo() == null,
                    existente.get().getEventos().size(), List.of());
        }

        Videojuego videojuego = videojuegos.findById(videojuegoId).orElseThrow();
        String codigo = p.codigoEstudiantil() == null ? "" : p.codigoEstudiantil().trim();
        if (codigo.isEmpty() || codigo.length() > 30) {
            throw new ReglaNegocioException("El código estudiantil es obligatorio y admite máximo 30 caracteres");
        }
        if (p.iniciadaEl() == null) {
            throw new ReglaNegocioException("La fecha de inicio de la partida es obligatoria");
        }
        if (p.finalizadaEl() != null && p.finalizadaEl().isBefore(p.iniciadaEl())) {
            throw new ReglaNegocioException("La fecha de fin no puede ser anterior a la de inicio");
        }

        List<String> advertencias = new ArrayList<>();
        Map<String, Object> metricas = p.metricas() == null ? new HashMap<>() : p.metricas();
        if (estricto) {
            List<String> errores = new ArrayList<>();
            validarTipos(videojuego.getEsquemaVariables(), metricas, p.eventos(), errores);
            if (!errores.isEmpty()) {
                throw new ReglaNegocioException(HttpStatus.UNPROCESSABLE_CONTENT,
                        "Los datos no cumplen el esquema del videojuego: " + String.join("; ", errores));
            }
        }

        // Estudiante: inscrito en un grupo que usa el videojuego, o "sin asignar" a la espera de un grupo.
        List<Estudiante> inscritos = estudiantes.buscarInscritoEnVideojuego(codigo, videojuegoId);
        boolean sinAsignar = inscritos.isEmpty();
        Estudiante estudiante = sinAsignar ? estudianteSinAsignar(codigo, p.nombreEstudiante()) : inscritos.getFirst();
        if (sinAsignar) {
            advertencias.add("El estudiante " + codigo + " no está inscrito en un grupo de este videojuego: "
                    + "la partida queda pendiente de asignación");
        }

        Partida partida = new Partida();
        partida.setId(p.partidaId());
        partida.setIdOrigen(p.idOrigen());
        partida.setOrigen(origen);
        partida.setEstudiante(estudiante);
        partida.setVideojuego(videojuego);
        partida.setIniciadaEl(p.iniciadaEl());
        partida.setFinalizadaEl(p.finalizadaEl());
        partida.setDuracionSegundos(p.duracionSegundos() != null ? p.duracionSegundos()
                : p.finalizadaEl() != null ? (int) Duration.between(p.iniciadaEl(), p.finalizadaEl()).toSeconds() : null);
        partida.setEstado(p.estado() == null ? EstadoPartida.COMPLETADA : p.estado());
        partida.setMetricasResumen(new HashMap<>(metricas));
        partida.setRecibidaEl(OffsetDateTime.now());
        if (p.eventos() != null) {
            for (PartidaEntrante.Evento e : p.eventos()) {
                EventoTelemetria ev = new EventoTelemetria();
                ev.setTipoEvento(e.tipoEvento());
                ev.setOcurridoEl(e.ocurridoEl() != null ? e.ocurridoEl() : p.iniciadaEl());
                ev.setDatosEvento(e.datos() == null ? new HashMap<>() : new HashMap<>(e.datos()));
                partida.agregarEvento(ev);
            }
        }
        partidas.save(partida);

        if (acumulador != null) {
            acumulador.observar(p);
        } else {
            DescubridorEsquema d = new DescubridorEsquema();
            d.observar(p);
            int nuevas = aplicar(videojuego, d);
            if (nuevas > 0) {
                advertencias.add(nuevas + " variable(s) nueva(s) agregada(s) automáticamente al esquema del videojuego");
            }
        }
        return new Resultado(partida.getId(), true, sinAsignar, partida.getEventos().size(), advertencias);
    }

    /** Agrega al esquema del videojuego las variables acumuladas en un lote. Devuelve cuántas son nuevas. */
    @Transactional
    public int aplicarEsquema(Integer videojuegoId, DescubridorEsquema d) {
        return aplicar(videojuegos.findById(videojuegoId).orElseThrow(), d);
    }

    private int aplicar(Videojuego v, DescubridorEsquema d) {
        DescubridorEsquema.Combinacion c = d.combinar(v.getEsquemaVariables());
        if (c.variablesNuevas() > 0) {
            v.setEsquemaVariables(c.esquema());
        }
        return c.variablesNuevas();
    }

    private Estudiante estudianteSinAsignar(String codigo, String nombre) {
        return estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull(codigo).orElseGet(() -> {
            Estudiante e = new Estudiante();
            e.setCodigoEstudiantil(codigo);
            String n = nombre == null || nombre.isBlank() ? "Estudiante " + codigo : nombre.trim();
            e.setNombreCompleto(n.length() > 150 ? n.substring(0, 150) : n);
            return estudiantes.save(e);
        });
    }

    /** Verifica que los valores de las variables declaradas tengan el tipo declarado. */
    private void validarTipos(EsquemaVariables esquema, Map<String, Object> metricas,
                              List<PartidaEntrante.Evento> eventos, List<String> errores) {
        if (esquema == null) return;
        Map<String, Variable> declaradas = esquema.metricas().stream()
                .collect(Collectors.toMap(Variable::clave, v -> v, (a, b) -> a));
        metricas.forEach((clave, valor) -> {
            Variable var = declaradas.get(clave);
            if (var != null && !tipoValido(var.tipo(), valor)) {
                errores.add("La métrica '" + clave + "' debe ser " + var.tipo());
            }
        });
        if (eventos == null) return;
        Map<String, Map<String, Variable>> tipos = new HashMap<>();
        esquema.eventos().forEach(t -> tipos.put(t.tipo(),
                t.campos().stream().collect(Collectors.toMap(Variable::clave, v -> v, (a, b) -> a))));
        Set<String> reportados = new HashSet<>();
        for (PartidaEntrante.Evento e : eventos) {
            Map<String, Variable> campos = tipos.get(e.tipoEvento());
            if (campos == null || e.datos() == null) continue;
            e.datos().forEach((clave, valor) -> {
                Variable var = campos.get(clave);
                if (var != null && !tipoValido(var.tipo(), valor) && reportados.add(e.tipoEvento() + "." + clave)) {
                    errores.add("El campo '" + clave + "' del evento '" + e.tipoEvento() + "' debe ser " + var.tipo());
                }
            });
        }
    }

    private static boolean tipoValido(TipoDato tipo, Object valor) {
        if (valor == null) return true;
        return switch (tipo) {
            case NUMERO -> valor instanceof Number;
            case BOOLEANO -> valor instanceof Boolean;
            case TEXTO -> valor instanceof String;
        };
    }
}
