package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.integracion.ClienteApiJuegos.Credenciales;
import co.edu.uis.simon.repositorio.integracion.ClienteApiJuegos.ErrorApi;
import co.edu.uis.simon.repositorio.integracion.FuenteDtos.*;
import co.edu.uis.simon.repositorio.integracion.MapeoApi.TipoPaginacion;
import co.edu.uis.simon.repositorio.telemetria.DescubridorEsquema;
import co.edu.uis.simon.repositorio.telemetria.IngestaService;
import co.edu.uis.simon.repositorio.telemetria.OrigenPartida;
import co.edu.uis.simon.repositorio.telemetria.PartidaEntrante;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lectura (pull) de las APIs que exponen los videojuegos: consulta las páginas, normaliza cada partida con el
 * {@link MapeadorPartidas}, la almacena con {@link IngestaService} y agrega al esquema las variables nuevas.
 * Cada partida se guarda en su propia transacción: un dato erróneo no impide registrar las demás.
 */
@Service
public class SincronizacionService {

    private static final Logger log = LoggerFactory.getLogger(SincronizacionService.class);
    static final int MAX_PAGINAS = 100;
    static final int MAX_PARTIDAS = 10_000;
    static final int MAX_ERRORES_GUARDADOS = 50;

    private final FuenteApiRepository fuentes;
    private final SincronizacionRepository sincronizaciones;
    private final VideojuegoRepository videojuegos;
    private final UsuarioRepository usuarios;
    private final IngestaService ingesta;
    private final ClienteApiJuegos cliente;
    private final CifradoCredenciales cifrado;
    private final AuditoriaService auditoria;
    private final TransactionTemplate tx;
    private final GuardiaDestinos guardia;
    private final Set<Integer> enCurso = ConcurrentHashMap.newKeySet();

    public SincronizacionService(FuenteApiRepository fuentes, SincronizacionRepository sincronizaciones,
                                 VideojuegoRepository videojuegos, UsuarioRepository usuarios, IngestaService ingesta,
                                 ClienteApiJuegos cliente, CifradoCredenciales cifrado, AuditoriaService auditoria,
                                 TransactionTemplate tx, GuardiaDestinos guardia) {
        this.guardia = guardia;
        this.fuentes = fuentes;
        this.sincronizaciones = sincronizaciones;
        this.videojuegos = videojuegos;
        this.usuarios = usuarios;
        this.ingesta = ingesta;
        this.cliente = cliente;
        this.cifrado = cifrado;
        this.auditoria = auditoria;
        this.tx = tx;
    }

    // ------------------------------------------------------------------ Configuración

    @Transactional(readOnly = true)
    public Optional<FuenteRespuesta> consultar(Integer videojuegoId) {
        return fuentes.findByVideojuegoId(videojuegoId).map(this::respuesta);
    }

    @Transactional(readOnly = true)
    public List<ResumenFuente> resumen() {
        return fuentes.findAll().stream().map(f -> {
            var ultima = sincronizaciones.findByFuenteIdOrderByIniciadaElDesc(f.getId(), PageRequest.of(0, 1))
                    .stream().findFirst();
            return new ResumenFuente(f.getVideojuego().getId(), f.getUrl(), f.getActiva(), f.getIntervaloMinutos(),
                    f.getUltimaSincronizacionEl(), ultima.map(Sincronizacion::getEstado).orElse(null),
                    ultima.map(Sincronizacion::getMensaje).orElse(null));
        }).toList();
    }

    @Transactional
    public FuenteRespuesta guardar(Integer videojuegoId, GuardarFuente d) {
        var videojuego = videojuegos.findById(videojuegoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + videojuegoId));
        validar(d);
        FuenteApi f = fuentes.findByVideojuegoId(videojuegoId).orElseGet(() -> {
            FuenteApi nueva = new FuenteApi();
            nueva.setVideojuego(videojuego);
            return nueva;
        });
        boolean cambiaUrl = f.getUrl() != null && !f.getUrl().equals(d.url().trim());
        if (d.credencial() == null && f.getCredencialCifrada() != null && f.getUrl() != null
                && !GuardiaDestinos.mismoOrigen(f.getUrl(), d.url())) {
            // La credencial guardada es del servidor anterior: nunca se envía a otro sin que se escriba de nuevo.
            if (d.tipoAutenticacion() != FuenteApi.TipoAutenticacion.NINGUNA) {
                throw new ReglaNegocioException("La URL apunta a otro servidor: escriba de nuevo la credencial");
            }
            f.setCredencialCifrada(null);
        }
        f.setUrl(d.url().trim());
        f.setTipoAutenticacion(d.tipoAutenticacion());
        f.setNombreCabecera(d.nombreCabecera());
        if (d.credencial() != null) {
            f.setCredencialCifrada(d.credencial().isBlank() ? null : cifrado.cifrar(d.credencial()));
        }
        f.setMapeo(d.mapeo() == null ? MapeoApi.porDefecto() : d.mapeo());
        f.setIntervaloMinutos(d.intervaloMinutos() == null ? 60 : d.intervaloMinutos());
        f.setActiva(d.activa() == null || d.activa());
        if (cambiaUrl) {
            f.setCursorDesde(null); // otra API: se vuelve a leer desde el principio
        }
        fuentes.save(f);
        auditoria.registrar("CONFIGURAR_FUENTE_API", "FuenteApi", Map.of(
                "videojuegoId", videojuegoId, "url", f.getUrl(), "autenticacion", f.getTipoAutenticacion().name(),
                "activa", f.getActiva(), "intervaloMinutos", f.getIntervaloMinutos()));
        return respuesta(f);
    }

    @Transactional
    public void eliminar(Integer videojuegoId) {
        FuenteApi f = fuentes.findByVideojuegoId(videojuegoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El videojuego no tiene API configurada"));
        fuentes.delete(f);
        auditoria.registrar("ELIMINAR_FUENTE_API", "FuenteApi", Map.of("videojuegoId", videojuegoId));
    }

    /** Reinicia la lectura incremental: la próxima sincronización pedirá todas las partidas. */
    @Transactional
    public FuenteRespuesta reiniciarCursor(Integer videojuegoId) {
        FuenteApi f = fuentes.findByVideojuegoId(videojuegoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El videojuego no tiene API configurada"));
        f.setCursorDesde(null);
        auditoria.registrar("REINICIAR_LECTURA_API", "FuenteApi", Map.of("videojuegoId", videojuegoId));
        return respuesta(f);
    }

    @Transactional(readOnly = true)
    public List<SincronizacionRespuesta> historial(Integer videojuegoId, int cantidad) {
        return fuentes.findByVideojuegoId(videojuegoId)
                .map(f -> sincronizaciones.findByFuenteIdOrderByIniciadaElDesc(f.getId(),
                        PageRequest.of(0, Math.min(Math.max(cantidad, 1), 100))).stream().map(this::respuesta).toList())
                .orElse(List.of());
    }

    // ------------------------------------------------------------------ Prueba

    /** Consulta la primera página con la configuración indicada (sin guardar nada) y muestra cómo se interpreta. */
    public PruebaFuente probar(Integer videojuegoId, GuardarFuente d) {
        validar(d);
        String credencial = credencialDePrueba(videojuegoId, d);
        MapeadorPartidas mapeador = new MapeadorPartidas(d.mapeo(), videojuegoId);
        MapeoApi m = mapeador.mapeo();
        String url = m.paginacion() == TipoPaginacion.PAGINA
                ? ClienteApiJuegos.conParametro(d.url().trim(), m.parametroPagina(), "1") : d.url().trim();
        try {
            var r = cliente.obtener(url, new Credenciales(d.tipoAutenticacion(), d.nombreCabecera(), credencial));
            var res = mapeador.mapear(r.cuerpo());
            DescubridorEsquema descubridor = new DescubridorEsquema();
            res.partidas().forEach(descubridor::observar);
            boolean ok = !res.partidas().isEmpty() || (res.elementos() == 0 && res.errores().isEmpty());
            String mensaje = res.elementos() == 0 && !res.errores().isEmpty()
                    ? "Conexión correcta, pero la respuesta no tiene el formato esperado"
                    : res.elementos() == 0
                    ? "Conexión correcta, pero la API no devolvió partidas"
                    : "Se interpretaron " + res.partidas().size() + " de " + res.elementos() + " partida(s)";
            return new PruebaFuente(ok, mensaje, url, res.elementos(), res.partidas().size(),
                    res.errores().stream().limit(20).toList(),
                    res.originales().isEmpty() ? r.cuerpo() : res.originales().getFirst(),
                    res.partidas().isEmpty() ? null : res.partidas().getFirst(),
                    descubridor.comoEsquema(), res.siguiente() != null);
        } catch (ErrorApi e) {
            return new PruebaFuente(false, e.getMessage(), url, 0, 0, List.of(), null, null, null, false);
        }
    }

    /** Credencial para una consulta de prueba: la escrita en el formulario o, si no se escribió, la guardada. */
    private String credencialDePrueba(Integer videojuegoId, GuardarFuente d) {
        if (d.credencial() != null || d.tipoAutenticacion() == FuenteApi.TipoAutenticacion.NINGUNA) {
            return d.credencial();
        }
        // La credencial guardada solo se reutiliza contra el mismo servidor para el que se configuró:
        // de lo contrario, «probar» con otra URL serviría para extraerla.
        return tx.execute(s -> fuentes.findByVideojuegoId(videojuegoId)
                .filter(f -> f.getCredencialCifrada() != null)
                .map(f -> {
                    if (!GuardiaDestinos.mismoOrigen(f.getUrl(), d.url())) {
                        throw new ReglaNegocioException("La URL apunta a otro servidor: escriba de nuevo la credencial");
                    }
                    return descifrar(f);
                }).orElse(null));
    }

    // ------------------------------------------------------------------ Detección del formato

    /**
     * Consulta la API y propone el mapeo: reconoce dónde está cada dato y devuelve los campos encontrados para
     * elegir de una lista lo que no se reconozca. No guarda nada.
     */
    public DeteccionFuente detectar(Integer videojuegoId, GuardarFuente d, boolean soloCampos) {
        validar(d);
        Credenciales cred = new Credenciales(d.tipoAutenticacion(), d.nombreCabecera(), credencialDePrueba(videojuegoId, d));
        String url = d.url().trim();
        try {
            Object cuerpo = cliente.obtener(url, cred).cuerpo();
            var r = DetectorMapeo.detectar(cuerpo, url, soloCampos ? null : sonda -> {
                try {
                    return cliente.obtener(sonda, cred).cuerpo();
                } catch (ErrorApi e) {
                    return null;
                }
            });
            boolean ok = r.partidasAnalizadas() > 0;
            String mensaje = r.partidasAnalizadas() < 0
                    ? "Conexión correcta, pero no se encontró una lista de partidas en la respuesta"
                    : r.partidasAnalizadas() == 0
                    ? "Conexión correcta, pero la API no devolvió partidas: sin datos no se puede reconocer el formato"
                    : r.faltantes().isEmpty()
                    ? "Se reconoció el formato a partir de " + r.partidasAnalizadas() + " partida(s). Revise la vista previa y guarde"
                    : "Se reconoció parte del formato: elija de la lista los datos marcados";
            return new DeteccionFuente(ok, mensaje, url, r.mapeo(), r.detectados(), r.faltantes(), r.camposRespuesta(),
                    r.camposPartida(), r.camposEvento(), r.valoresEstado(), r.partidasAnalizadas());
        } catch (ErrorApi e) {
            return new DeteccionFuente(false, e.getMessage(), url, null, List.of(), List.of(), List.of(), List.of(),
                    List.of(), List.of(), 0);
        }
    }

    // ------------------------------------------------------------------ Sincronización

    private record Configuracion(Integer fuenteId, Integer videojuegoId, String url, Credenciales credenciales,
                                 MapeoApi mapeo, OffsetDateTime cursor, String errorCredencial) {
    }

    /** Resultado de una lectura: sus contadores y, si corresponde avanzar, el nuevo cursor. */
    private record Ejecucion(Sincronizacion resumen, boolean avanzarCursor, OffsetDateTime cursor) {
    }

    static final String INTERRUMPIDA = "La lectura se interrumpió porque el servidor se detuvo; la siguiente "
            + "lectura retoma desde el mismo punto";

    /**
     * Al arrancar no puede haber lecturas en curso: las que quedaron así se cortaron al detenerse el servidor.
     * Se cierran como fallidas para que no figuren «en curso» para siempre.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void cerrarInterrumpidas() {
        Integer cerradas = tx.execute(s -> sincronizaciones.cerrarEnCurso(OffsetDateTime.now(), INTERRUMPIDA));
        if (cerradas != null && cerradas > 0) {
            log.warn("{} sincronización(es) que quedaron en curso se marcaron como fallidas", cerradas);
        }
    }

    private static final String CREDENCIAL_ILEGIBLE = "No se pudo descifrar la credencial guardada (¿cambió "
            + "APP_CLAVE_CIFRADO?): escríbala de nuevo en la configuración de la API";

    private String descifrar(FuenteApi f) {
        try {
            return cifrado.descifrar(f.getCredencialCifrada());
        } catch (IllegalStateException e) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, CREDENCIAL_ILEGIBLE);
        }
    }

    /** IDs de videojuegos cuya API está activa y le corresponde sincronizarse. */
    @Transactional(readOnly = true)
    public List<Integer> pendientesDeSincronizar() {
        OffsetDateTime ahora = OffsetDateTime.now();
        return fuentes.findByActivaTrue().stream()
                .filter(f -> f.getUltimaSincronizacionEl() == null
                        || !f.getUltimaSincronizacionEl().plusMinutes(f.getIntervaloMinutos()).isAfter(ahora))
                .map(f -> f.getVideojuego().getId())
                .toList();
    }

    /**
     * Lee la API del videojuego y registra las partidas nuevas.
     *
     * @param usuarioId usuario que la lanza, o nulo si es automática
     */
    public SincronizacionRespuesta sincronizar(Integer videojuegoId, Integer usuarioId) {
        Configuracion cfg = tx.execute(s -> {
            FuenteApi f = fuentes.findByVideojuegoId(videojuegoId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("El videojuego no tiene API configurada"));
            String credencial = null;
            String errorCredencial = null;
            try {
                credencial = cifrado.descifrar(f.getCredencialCifrada());
            } catch (IllegalStateException e) {
                // Se registra como lectura fallida (y no como error del servidor) para que quede en el historial
                // y el programador respete el intervalo en vez de reintentar cada minuto.
                errorCredencial = CREDENCIAL_ILEGIBLE;
            }
            return new Configuracion(f.getId(), videojuegoId, f.getUrl(),
                    new Credenciales(f.getTipoAutenticacion(), f.getNombreCabecera(), credencial),
                    f.getMapeo(), f.getCursorDesde(), errorCredencial);
        });
        if (!enCurso.add(cfg.fuenteId())) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "Ya hay una sincronización en curso para este videojuego");
        }
        try {
            Long sincId = tx.execute(s -> {
                Sincronizacion sinc = new Sincronizacion();
                sinc.setFuente(fuentes.getReferenceById(cfg.fuenteId()));
                if (usuarioId != null) sinc.setUsuario(usuarios.getReferenceById(usuarioId));
                sinc.setIniciadaEl(OffsetDateTime.now());
                sinc.setEstado(Sincronizacion.Estado.EN_CURSO);
                return sincronizaciones.save(sinc).getId();
            });
            Ejecucion ejecucion;
            try {
                ejecucion = cfg.errorCredencial() != null ? fallida(cfg.errorCredencial()) : ejecutar(cfg);
            } catch (RuntimeException e) {
                // Pase lo que pase, la lectura se cierra: nunca debe quedar «en curso».
                log.error("Error inesperado al sincronizar el videojuego {}", videojuegoId, e);
                ejecucion = fallida(ERROR_INESPERADO);
            }
            SincronizacionRespuesta r;
            try {
                r = cerrar(sincId, cfg, ejecucion);
            } catch (RuntimeException e) {
                log.error("No se pudo guardar el resultado de la sincronización {}", sincId, e);
                r = cerrar(sincId, cfg, fallida("No se pudo guardar el resultado de la lectura (consulte el "
                        + "registro del servidor)"));
            }
            if (usuarioId != null) {
                auditoria.registrarComo(usuarioId, "SINCRONIZAR_API", "FuenteApi", Map.of(
                        "videojuegoId", videojuegoId, "estado", r.estado().name(),
                        "nuevas", r.partidasNuevas(), "errores", r.partidasConError()));
            }
            log.info("Sincronización de videojuego {}: {} ({} nuevas, {} existentes, {} con error)", videojuegoId,
                    r.estado(), r.partidasNuevas(), r.partidasExistentes(), r.partidasConError());
            return r;
        } finally {
            enCurso.remove(cfg.fuenteId());
        }
    }

    /** Guarda el resultado de la lectura y, si corresponde, avanza la lectura incremental. */
    private SincronizacionRespuesta cerrar(Long sincId, Configuracion cfg, Ejecucion ejecucion) {
        Sincronizacion resultado = ejecucion.resumen();
        return tx.execute(s -> {
            Sincronizacion sinc = sincronizaciones.findById(sincId).orElseThrow();
            copiar(resultado, sinc);
            FuenteApi f = fuentes.findById(cfg.fuenteId()).orElseThrow();
            f.setUltimaSincronizacionEl(OffsetDateTime.now());
            // El cursor solo avanza (nunca retrocede ni se borra) y solo si la configuración sigue siendo la
            // misma con la que se leyó: si alguien la cambió o reinició la lectura entretanto, manda ese cambio.
            if (resultado.getEstado() != Sincronizacion.Estado.FALLIDA
                    && ejecucion.avanzarCursor() && ejecucion.cursor() != null
                    && !cfg.mapeo().conDefectos().parametroDesde().isBlank()
                    && Objects.equals(f.getUrl(), cfg.url()) && Objects.equals(f.getCursorDesde(), cfg.cursor())
                    && (f.getCursorDesde() == null || ejecucion.cursor().isAfter(f.getCursorDesde()))) {
                f.setCursorDesde(ejecucion.cursor());
            }
            return respuesta(sinc);
        });
    }

    private static final String ERROR_INESPERADO =
            "Error inesperado al procesar la respuesta de la API (consulte el registro del servidor)";

    /** Lectura que no llegó a hacerse (p. ej. la credencial guardada no se puede descifrar). */
    private static Ejecucion fallida(String mensaje) {
        Sincronizacion s = new Sincronizacion();
        s.setEstado(Sincronizacion.Estado.FALLIDA);
        s.setMensaje(mensaje);
        s.setDetalles(new HashMap<>(Map.of("errores", List.of(mensaje))));
        return new Ejecucion(s, false, null);
    }

    private Ejecucion ejecutar(Configuracion cfg) {
        Sincronizacion s = new Sincronizacion();
        MapeadorPartidas mapeador = new MapeadorPartidas(cfg.mapeo(), cfg.videojuegoId());
        MapeoApi m = mapeador.mapeo();
        DescubridorEsquema descubridor = new DescubridorEsquema();
        List<String> errores = new ArrayList<>();
        OffsetDateTime maxFecha = cfg.cursor();
        OffsetDateTime anterior = null;
        boolean ordenadas = true;     // las partidas llegaron de la más antigua a la más reciente
        int pendientes = 0;           // partidas que no se guardaron por un fallo pasajero: hay que releerlas
        boolean truncada = false;
        String fatal = null;

        String base = cfg.url();
        if (!m.parametroDesde().isBlank() && cfg.cursor() != null) {
            base = ClienteApiJuegos.conParametro(base, m.parametroDesde(), cfg.cursor().toInstant().toString());
        }
        int pagina = 1;
        String url = m.paginacion() == TipoPaginacion.PAGINA
                ? ClienteApiJuegos.conParametro(base, m.parametroPagina(), "1") : base;
        try {
            while (url != null && s.getPaginasLeidas() < MAX_PAGINAS && s.getPartidasLeidas() < MAX_PARTIDAS) {
                var respuesta = cliente.obtener(url, cfg.credenciales());
                s.setPaginasLeidas(s.getPaginasLeidas() + 1);
                var res = mapeador.mapear(respuesta.cuerpo());
                s.setPartidasConError(s.getPartidasConError() + (res.elementos() - res.partidas().size()));
                if (res.partidas().isEmpty() && res.elementos() == 0 && !res.errores().isEmpty()) {
                    throw new ErrorApi(res.errores().getFirst());
                }
                agregar(errores, res.errores());
                for (PartidaEntrante p : res.partidas()) {
                    s.setPartidasLeidas(s.getPartidasLeidas() + 1);
                    try {
                        var r = ingesta.registrar(cfg.videojuegoId(), p, OrigenPartida.API, false, descubridor);
                        if (r.nueva()) {
                            s.setPartidasNuevas(s.getPartidasNuevas() + 1);
                            if (r.sinAsignar()) s.setPartidasSinAsignar(s.getPartidasSinAsignar() + 1);
                        } else {
                            s.setPartidasExistentes(s.getPartidasExistentes() + 1);
                        }
                    } catch (ReglaNegocioException e) {
                        // Dato rechazado por una regla (p. ej. sin código de estudiante): releerla no lo arregla.
                        s.setPartidasConError(s.getPartidasConError() + 1);
                        agregar(errores, List.of("Partida " + p.idOrigen() + ": " + e.getMessage()));
                    } catch (RuntimeException e) {
                        // Fallo pasajero (p. ej. la base de datos): la partida debe volver a leerse.
                        log.error("No se pudo guardar la partida {} del videojuego {}", p.idOrigen(), cfg.videojuegoId(), e);
                        pendientes++;
                        s.setPartidasConError(s.getPartidasConError() + 1);
                        agregar(errores, List.of("Partida " + p.idOrigen() + ": no se pudo guardar por un error "
                                + "interno; se intentará de nuevo en la próxima lectura"));
                    }
                    OffsetDateTime f = fechaDe(p);
                    if (f != null) {
                        if (anterior != null && f.isBefore(anterior)) ordenadas = false;
                        anterior = f;
                        if (maxFecha == null || f.isAfter(maxFecha)) maxFecha = f;
                    }
                }
                url = siguienteUrl(m, url, base, ++pagina, res);
            }
            truncada = url != null;
        } catch (ErrorApi e) {
            fatal = e.getMessage();
        } catch (RuntimeException e) {
            log.error("Error al sincronizar el videojuego {}", cfg.videojuegoId(), e);
            // El detalle queda en el registro del servidor; al usuario no se le muestra el mensaje interno.
            fatal = "Error inesperado al procesar la respuesta de la API (consulte el registro del servidor)";
        }

        try {
            s.setVariablesNuevas(ingesta.aplicarEsquema(cfg.videojuegoId(), descubridor));
        } catch (RuntimeException e) {
            log.error("No se pudo actualizar el esquema del videojuego {}", cfg.videojuegoId(), e);
        }
        boolean guardoAlgo = s.getPartidasNuevas() + s.getPartidasExistentes() > 0;
        if (fatal != null) {
            s.setEstado(guardoAlgo ? Sincronizacion.Estado.PARCIAL : Sincronizacion.Estado.FALLIDA);
            agregar(errores, List.of(fatal));
        } else if (s.getPartidasConError() > 0) {
            s.setEstado(guardoAlgo ? Sincronizacion.Estado.PARCIAL : Sincronizacion.Estado.FALLIDA);
        } else {
            s.setEstado(truncada ? Sincronizacion.Estado.PARCIAL : Sincronizacion.Estado.EXITOSA);
        }

        // La lectura incremental solo avanza cuando no deja partidas atrás:
        //  - con un error fatal o partidas pendientes por un fallo pasajero, se retoma desde el mismo punto;
        //  - si se alcanzó el límite por lectura, solo se puede continuar donde quedó cuando la API entrega las
        //    partidas ordenadas por fecha (de lo contrario las no leídas podrían ser anteriores al nuevo punto).
        boolean avanzar = fatal == null && pendientes == 0 && (!truncada || ordenadas);
        String mensaje = fatal != null ? fatal : String.format(
                "%d partida(s) leída(s): %d nueva(s), %d ya registrada(s), %d con error, %d de estudiantes sin asignar",
                s.getPartidasLeidas(), s.getPartidasNuevas(), s.getPartidasExistentes(), s.getPartidasConError(),
                s.getPartidasSinAsignar());
        if (fatal == null && truncada) {
            String limite = "Se alcanzó el límite por lectura (" + MAX_PARTIDAS + " partidas o " + MAX_PAGINAS + " páginas)";
            mensaje += ". " + (m.parametroDesde().isBlank()
                    ? limite + " y la API no admite pedir solo las partidas nuevas: las restantes no se leen"
                    : ordenadas ? limite + ": la próxima lectura continúa donde quedó esta"
                    : limite + " y la API no entrega las partidas ordenadas por fecha: las restantes no se pueden "
                            + "leer hasta que la API las ordene de la más antigua a la más reciente");
            agregar(errores, List.of(limite));
        }
        s.setMensaje(mensaje);
        s.setDetalles(new HashMap<>(Map.of("errores", errores)));
        return new Ejecucion(s, avanzar, maxFecha);
    }

    private static OffsetDateTime fechaDe(PartidaEntrante p) {
        return p.finalizadaEl() != null ? p.finalizadaEl() : p.iniciadaEl();
    }

    private static String siguienteUrl(MapeoApi m, String actual, String base, int pagina, MapeadorPartidas.Resultado res) {
        return switch (m.paginacion()) {
            case NINGUNA -> null;
            case PAGINA -> res.elementos() == 0 ? null : ClienteApiJuegos.conParametro(base, m.parametroPagina(), String.valueOf(pagina));
            case SIGUIENTE_URL -> {
                Object sig = res.siguiente();
                if (sig instanceof Number n) {
                    yield ClienteApiJuegos.conParametro(base, m.parametroPagina(), String.valueOf(n.intValue()));
                }
                if (sig instanceof String t && !t.isBlank()) {
                    String nueva;
                    try {
                        nueva = URI.create(actual).resolve(t.trim()).toString();
                    } catch (IllegalArgumentException e) {
                        throw new ErrorApi("La API indicó una página siguiente con una URL inválida");
                    }
                    // La página siguiente la decide el servidor remoto: solo se sigue dentro del servidor
                    // configurado, para no llevar la credencial a otro sitio ni alcanzar servicios internos.
                    if (!GuardiaDestinos.mismoOrigen(base, nueva)) {
                        throw new ErrorApi("La API indicó una página siguiente en otro servidor, que no se sigue por seguridad");
                    }
                    yield nueva.equals(actual) ? null : nueva;
                }
                yield null;
            }
        };
    }

    private static void agregar(List<String> errores, List<String> nuevos) {
        for (String e : nuevos) {
            if (errores.size() >= MAX_ERRORES_GUARDADOS) return;
            errores.add(e);
        }
    }

    private static void copiar(Sincronizacion origen, Sincronizacion destino) {
        destino.setFinalizadaEl(OffsetDateTime.now());
        destino.setEstado(origen.getEstado());
        destino.setPaginasLeidas(origen.getPaginasLeidas());
        destino.setPartidasLeidas(origen.getPartidasLeidas());
        destino.setPartidasNuevas(origen.getPartidasNuevas());
        destino.setPartidasExistentes(origen.getPartidasExistentes());
        destino.setPartidasConError(origen.getPartidasConError());
        destino.setPartidasSinAsignar(origen.getPartidasSinAsignar());
        destino.setVariablesNuevas(origen.getVariablesNuevas());
        destino.setMensaje(origen.getMensaje());
        destino.setDetalles(origen.getDetalles());
    }

    /** Valida la URL (forma y destino permitido) y los datos de autenticación antes de usarlos o guardarlos. */
    private void validar(GuardarFuente d) {
        URI u;
        try {
            u = GuardiaDestinos.analizar(d.url());
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException(e.getMessage() + " (p. ej. https://juego.uis.edu.co/api/partidas)");
        }
        try {
            guardia.comprobar(u);
        } catch (GuardiaDestinos.DestinoBloqueado e) {
            throw new ReglaNegocioException(e.getMessage() + ". Si es un servidor de la institución, el operador "
                    + "puede autorizarlo en INTEGRACION_DESTINOS_PRIVADOS");
        }
        String problema = ClienteApiJuegos.problemaDeCredencial(d.tipoAutenticacion(), d.nombreCabecera(), d.credencial());
        if (problema != null) {
            throw new ReglaNegocioException(problema);
        }
    }

    private FuenteRespuesta respuesta(FuenteApi f) {
        MapeoApi m = f.getMapeo() == null ? MapeoApi.porDefecto() : f.getMapeo();
        return new FuenteRespuesta(f.getId(), f.getVideojuego().getId(), f.getUrl(), f.getTipoAutenticacion(),
                f.getNombreCabecera(), f.getCredencialCifrada() != null, m, m.conDefectos(), f.getIntervaloMinutos(),
                f.getActiva(), f.getCursorDesde(), f.getUltimaSincronizacionEl());
    }

    @SuppressWarnings("unchecked")
    private SincronizacionRespuesta respuesta(Sincronizacion s) {
        Object errores = s.getDetalles() == null ? null : s.getDetalles().get("errores");
        return new SincronizacionRespuesta(s.getId(), s.getIniciadaEl(), s.getFinalizadaEl(), s.getEstado(),
                s.getUsuario() == null ? null : s.getUsuario().getNombreCompleto(), s.getPaginasLeidas(),
                s.getPartidasLeidas(), s.getPartidasNuevas(), s.getPartidasExistentes(), s.getPartidasConError(),
                s.getPartidasSinAsignar(), s.getVariablesNuevas(), s.getMensaje(),
                errores instanceof List<?> l ? (List<String>) l : List.of());
    }
}
