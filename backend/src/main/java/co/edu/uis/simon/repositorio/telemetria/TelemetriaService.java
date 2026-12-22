package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.telemetria.TelemetriaDtos.*;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** API de recepción (PUSH): convierte la partida recibida al formato común y la entrega a {@link IngestaService}. */
@Service
@RequiredArgsConstructor
public class TelemetriaService {

    private static final Logger log = LoggerFactory.getLogger(TelemetriaService.class);

    private final IngestaService ingesta;
    private final VideojuegoRepository videojuegos;

    @Transactional(readOnly = true)
    public InfoVideojuego info(VideojuegoAutenticado vj) {
        Videojuego v = videojuegos.findById(vj.id()).orElseThrow();
        return new InfoVideojuego(v.getId(), v.getNombre(), v.getEsquemaVariables());
    }

    public PartidaRegistrada registrar(VideojuegoAutenticado vj, RegistrarPartida d) {
        List<PartidaEntrante.Evento> eventos = d.eventos() == null ? List.of() : d.eventos().stream()
                .map(e -> new PartidaEntrante.Evento(e.tipoEvento().trim(), e.ocurridoEl(), e.datosEvento()))
                .toList();
        PartidaEntrante p = new PartidaEntrante(
                d.partidaId() != null ? d.partidaId() : idDeducido(vj.id(), d),
                d.partidaId() != null ? d.partidaId().toString() : null,
                d.codigoEstudiantil(), d.nombreEstudiante(), d.iniciadaEl(), d.finalizadaEl(), d.duracionSegundos(),
                d.estado(), d.metricasResumen(), eventos);
        IngestaService.Resultado r = ingesta.registrar(vj.id(), p, OrigenPartida.PUSH, true, null);
        if (r.nueva()) {
            log.info("Partida {} recibida de '{}' (estudiante {}, {} eventos)", r.partidaId(), vj.nombre(),
                    d.codigoEstudiantil(), r.eventos());
        }
        return new PartidaRegistrada(r.partidaId(), !r.nueva(), r.eventos(), r.sinAsignar(), r.advertencias());
    }

    /**
     * Identificador para una partida enviada sin {@code partidaId}: se deduce del estudiante y del instante de
     * inicio, de modo que reenviar la misma partida (un reintento por fallo de red) no la duplica.
     */
    static UUID idDeducido(Integer videojuegoId, RegistrarPartida d) {
        String semilla = "videojuego:" + videojuegoId + ":sin-id:" + d.codigoEstudiantil().trim() + ":"
                + d.iniciadaEl().toInstant();
        return UUID.nameUUIDFromBytes(semilla.getBytes(StandardCharsets.UTF_8));
    }
}
