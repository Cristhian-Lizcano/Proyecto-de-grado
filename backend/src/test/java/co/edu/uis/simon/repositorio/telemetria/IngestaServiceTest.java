package co.edu.uis.simon.repositorio.telemetria;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import co.edu.uis.simon.repositorio.grupos.Estudiante;
import co.edu.uis.simon.repositorio.grupos.EstudianteRepository;
import co.edu.uis.simon.repositorio.telemetria.TelemetriaDtos.RegistrarPartida;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Comportamiento de la ingesta cuando dos operaciones chocan: debe reintentar en vez de fallar o perder datos. */
class IngestaServiceTest {

    private static final OffsetDateTime INICIO = OffsetDateTime.parse("2026-11-03T10:00:00-05:00");

    private PartidaRepository partidas;
    private EstudianteRepository estudiantes;
    private VideojuegoRepository videojuegos;
    private PlatformTransactionManager transacciones;
    private IngestaService servicio;
    private Videojuego videojuego;

    @BeforeEach
    void preparar() {
        partidas = mock(PartidaRepository.class);
        estudiantes = mock(EstudianteRepository.class);
        videojuegos = mock(VideojuegoRepository.class);
        transacciones = mock(PlatformTransactionManager.class);
        servicio = new IngestaService(partidas, estudiantes, videojuegos, new TransactionTemplate(transacciones));

        videojuego = new Videojuego();
        videojuego.setId(7);
        videojuego.setEsquemaVariables(EsquemaVariables.vacio());
        when(videojuegos.findById(7)).thenReturn(Optional.of(videojuego));
        Estudiante e = new Estudiante();
        e.setCodigoEstudiantil("2191050");
        when(estudiantes.buscarInscritoEnVideojuego("2191050", 7)).thenReturn(List.of());
        when(estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull("2191050")).thenReturn(Optional.of(e));
    }

    private static PartidaEntrante partida(UUID id) {
        return new PartidaEntrante(id, id.toString(), "2191050", "Ana", INICIO, INICIO.plusMinutes(5), null,
                EstadoPartida.COMPLETADA, Map.of("puntaje", 10), List.of());
    }

    @Test
    void laMismaPartidaEnviadaDosVecesALaVezNoFalla() {
        UUID id = UUID.randomUUID();
        Partida guardada = new Partida();
        guardada.setId(id);
        guardada.setVideojuego(videojuego);
        guardada.setEstudiante(new Estudiante());
        // Primer intento: aún no existe, pero al guardar ya la insertó la otra petición. Segundo: ya existe.
        when(partidas.findById(id)).thenReturn(Optional.empty(), Optional.of(guardada));
        when(partidas.findFirstByVideojuegoIdAndIdOrigen(7, id.toString())).thenReturn(Optional.empty());
        when(partidas.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("partida_pkey"));
        when(partidas.contarEventos(id)).thenReturn(3L);

        IngestaService.Resultado r = servicio.registrar(7, partida(id), OrigenPartida.PUSH, true, null);

        assertFalse(r.nueva(), "debe responder como un reintento, no como un error");
        assertEquals(id, r.partidaId());
        assertEquals(3, r.eventos());
        verify(partidas, times(1)).saveAndFlush(any());
    }

    @Test
    void unaViolacionQuePersisteSePropaga() {
        UUID id = UUID.randomUUID();
        when(partidas.findById(id)).thenReturn(Optional.empty());
        when(partidas.findFirstByVideojuegoIdAndIdOrigen(any(), any())).thenReturn(Optional.empty());
        when(partidas.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("valor demasiado largo"));

        assertThrows(DataIntegrityViolationException.class,
                () -> servicio.registrar(7, partida(id), OrigenPartida.PUSH, true, null));
        verify(partidas, times(IngestaService.MAX_INTENTOS_PARTIDA)).saveAndFlush(any());
    }

    @Test
    void laPartidaConElMismoIdDeOrigenNoSeDuplica() {
        UUID nuevoId = UUID.randomUUID();
        Partida guardada = new Partida();
        guardada.setId(UUID.randomUUID());
        guardada.setVideojuego(videojuego);
        guardada.setEstudiante(new Estudiante());
        when(partidas.findById(nuevoId)).thenReturn(Optional.empty());
        when(partidas.findFirstByVideojuegoIdAndIdOrigen(7, nuevoId.toString())).thenReturn(Optional.of(guardada));

        IngestaService.Resultado r = servicio.registrar(7, partida(nuevoId), OrigenPartida.API, false, null);

        assertFalse(r.nueva());
        assertEquals(guardada.getId(), r.partidaId());
        verify(partidas, never()).saveAndFlush(any());
    }

    @Test
    void elEsquemaSeVuelveACombinarSiOtraOperacionLoModificoALaVez() {
        DescubridorEsquema d = new DescubridorEsquema();
        d.observar(partida(UUID.randomUUID()));
        // La primera confirmación choca con otra escritura del mismo videojuego; la segunda entra.
        // (antes hay una lectura sin bloqueo, que solo comprueba si hay algo nuevo).
        doNothing().doThrow(new OptimisticLockingFailureException("versión")).doNothing().when(transacciones).commit(any());
        // Cada intento lee el videojuego de nuevo (la transacción anterior se revirtió).
        java.util.List<Videojuego> leidos = new java.util.ArrayList<>();
        when(videojuegos.bloquear(7)).thenAnswer(x -> {
            Videojuego v = new Videojuego();
            v.setEsquemaVariables(EsquemaVariables.vacio());
            leidos.add(v);
            return Optional.of(v);
        });

        int nuevas = servicio.aplicarEsquema(7, d);

        assertEquals(1, nuevas);
        assertEquals(2, leidos.size());
        assertEquals("puntaje", leidos.getLast().getEsquemaVariables().metricas().getFirst().clave());
    }

    @Test
    void siNoHayVariablesNuevasNoSeBloqueaElVideojuego() {
        assertEquals(0, servicio.aplicarEsquema(7, new DescubridorEsquema()));
        verify(videojuegos, never()).bloquear(any());
    }

    @Test
    void sinIdentificadorElReenvioDeLaMismaPartidaDaElMismoId() {
        RegistrarPartida a = new RegistrarPartida(null, " 2191050 ", null, INICIO, null, null,
                EstadoPartida.COMPLETADA, null, null);
        RegistrarPartida mismoInstanteOtraZona = new RegistrarPartida(null, "2191050", null,
                OffsetDateTime.parse("2026-11-03T15:00:00Z"), INICIO.plusMinutes(9), 540, EstadoPartida.COMPLETADA, null, null);
        RegistrarPartida otra = new RegistrarPartida(null, "2191050", null, INICIO.plusSeconds(1), null, null,
                EstadoPartida.COMPLETADA, null, null);

        assertEquals(TelemetriaService.idDeducido(7, a), TelemetriaService.idDeducido(7, mismoInstanteOtraZona));
        assertNotEquals(TelemetriaService.idDeducido(7, a), TelemetriaService.idDeducido(7, otra));
        assertNotEquals(TelemetriaService.idDeducido(7, a), TelemetriaService.idDeducido(8, a));
    }
}
