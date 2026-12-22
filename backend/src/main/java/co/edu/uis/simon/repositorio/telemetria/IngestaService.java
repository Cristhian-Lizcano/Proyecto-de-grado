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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Núcleo común de almacenamiento de partidas, usado tanto por la API de recepción (PUSH) como por la lectura de
 * las APIs de los videojuegos (API). Resuelve al estudiante, guarda la partida con sus datos libres en JSONB y
 * descubre las variables nuevas para el esquema del videojuego.
 *
 * <p>Las transacciones se manejan aquí mismo (y no con {@code @Transactional}) para poder repetirlas: cuando dos
 * peticiones simultáneas chocan, la que pierde se reintenta y encuentra lo que guardó la otra, en lugar de fallar.
 */
@Service
@RequiredArgsConstructor
public class IngestaService {

    private final PartidaRepository partidas;
    private final EstudianteRepository estudiantes;
    private final VideojuegoRepository videojuegos;
    private final TransactionTemplate tx;

    private static final Logger log = LoggerFactory.getLogger(IngestaService.class);
    static final int MAX_INTENTOS_PARTIDA = 3;
    static final int MAX_INTENTOS_ESQUEMA = 5;

    public record Resultado(UUID partidaId, boolean nueva, boolean sinAsignar, int eventos, List<String> advertencias) {
    }

    /**
     * Registra una partida de forma idempotente (si el identificador ya existe no se duplica).
     *
     * @param estricto   si es verdadero, rechaza valores cuyo tipo no coincide con el declarado en el esquema
     * @param acumulador si no es nulo, las variables observadas se acumulan para aplicarlas al final de un lote;
     *                   si es nulo, se agregan al esquema en esta misma transacción
     */
    public Resultado registrar(Integer videojuegoId, PartidaEntrante p, OrigenPartida origen, boolean estricto,
                               DescubridorEsquema acumulador) {
        Resultado r = guardarConReintentos(videojuegoId, p, origen, estricto);
        if (!r.nueva()) {
            return r;
        }
        if (acumulador != null) {
            acumulador.observar(p);
            return r;
        }
        // El esquema se actualiza aparte de la partida: si falla, la partida ya quedó guardada.
        DescubridorEsquema d = new DescubridorEsquema();
        d.observar(p);
        try {
            int nuevas = aplicarEsquema(videojuegoId, d);
            if (nuevas > 0) {
                List<String> advertencias = new ArrayList<>(r.advertencias());
                advertencias.add(nuevas + " variable(s) nueva(s) agregada(s) automáticamente al esquema del videojuego");
                return new Resultado(r.partidaId(), true, r.sinAsignar(), r.eventos(), advertencias);
            }
        } catch (RuntimeException e) {
            log.error("No se pudo actualizar el esquema del videojuego {}", videojuegoId, e);
        }
        return r;
    }

    /**
     * Guarda la partida en su propia transacción. Si choca con otra petición simultánea (la misma partida enviada
     * dos veces a la vez, o dos partidas del mismo estudiante aún sin registrar), se repite: en el segundo intento
     * la partida o el estudiante ya existen y la operación termina como un reintento normal.
     */
    private Resultado guardarConReintentos(Integer videojuegoId, PartidaEntrante p, OrigenPartida origen, boolean estricto) {
        for (int intento = 1; ; intento++) {
            try {
                return tx.execute(s -> guardar(videojuegoId, p, origen, estricto));
            } catch (DataIntegrityViolationException e) {
                if (intento >= MAX_INTENTOS_PARTIDA) {
                    throw e;
                }
            }
        }
    }

    private Resultado guardar(Integer videojuegoId, PartidaEntrante p, OrigenPartida origen, boolean estricto) {
        Optional<Partida> existente = partidas.findById(p.partidaId());
        if (existente.isPresent() && !existente.get().getVideojuego().getId().equals(videojuegoId)) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "El identificador de partida ya está en uso");
        }
        if (existente.isEmpty() && p.idOrigen() != null) {
            // Misma partida del juego registrada con otro identificador interno (p. ej. llegó por las dos vías).
            existente = partidas.findFirstByVideojuegoIdAndIdOrigen(videojuegoId, p.idOrigen());
        }
        if (existente.isPresent()) {
            Partida ya = existente.get();
            return new Resultado(ya.getId(), false, ya.getEstudiante().getGrupo() == null,
                    (int) partidas.contarEventos(ya.getId()), List.of());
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
        partida.marcarNueva();
        partidas.saveAndFlush(partida);
        return new Resultado(partida.getId(), true, sinAsignar, partida.getEventos().size(), advertencias);
    }

    /**
     * Agrega al esquema del videojuego las variables observadas. Devuelve cuántas son nuevas.
     *
     * <p>Lo normal es que no haya nada nuevo, y entonces no se bloquea ni se escribe nada. Si lo hay, el
     * videojuego se bloquea mientras se combina: las ingestas simultáneas hacen fila y ninguna borra las
     * variables de otra. Si aun así una edición manual lo modificó a la vez, se vuelve a leer y a combinar.
     */
    public int aplicarEsquema(Integer videojuegoId, DescubridorEsquema d) {
        Boolean hayNuevas = tx.execute(s -> d.combinar(
                videojuegos.findById(videojuegoId).orElseThrow().getEsquemaVariables()).variablesNuevas() > 0);
        if (!Boolean.TRUE.equals(hayNuevas)) {
            return 0;
        }
        for (int intento = 1; ; intento++) {
            try {
                Integer nuevas = tx.execute(s -> {
                    Videojuego v = videojuegos.bloquear(videojuegoId).orElseThrow();
                    DescubridorEsquema.Combinacion c = d.combinar(v.getEsquemaVariables());
                    if (c.variablesNuevas() > 0) {
                        v.setEsquemaVariables(c.esquema());
                    }
                    return c.variablesNuevas();
                });
                return nuevas == null ? 0 : nuevas;
            } catch (OptimisticLockingFailureException e) {
                if (intento >= MAX_INTENTOS_ESQUEMA) {
                    throw e;
                }
            }
        }
    }

    private Estudiante estudianteSinAsignar(String codigo, String nombre) {
        return estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull(codigo).orElseGet(() -> {
            String n = nombre == null || nombre.isBlank() ? "Estudiante " + codigo : nombre.trim();
            estudiantes.crearSinAsignarSiNoExiste(codigo, n.length() > 150 ? n.substring(0, 150) : n);
            return estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull(codigo).orElseThrow();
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
