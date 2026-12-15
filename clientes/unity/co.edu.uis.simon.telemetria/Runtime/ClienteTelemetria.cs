using System;
using System.Collections;
using System.IO;
using System.Text;
using UnityEngine;
using UnityEngine.Networking;

namespace Uis.Simon.Telemetria
{
    /// <summary>
    /// Componente que gestiona la partida en curso y envía las partidas al prototipo de seguimiento.
    /// Agréguelo a un GameObject de la primera escena y asígnele una <see cref="ConfiguracionTelemetria"/>.
    /// Persiste entre escenas y es accesible con <see cref="Instancia"/>.
    ///
    /// Flujo: <see cref="IniciarPartida"/> → registrar en <see cref="SesionActual"/> → <see cref="FinalizarPartida"/>.
    /// La partida se guarda en disco y luego se envía; si no hay conexión se reintenta más tarde (también en la
    /// próxima ejecución del juego). Si el juego se cierra en medio de una partida, se envía como ABANDONADA.
    /// </summary>
    [DisallowMultipleComponent]
    public sealed class ClienteTelemetria : MonoBehaviour
    {
        public static ClienteTelemetria Instancia { get; private set; }

        [SerializeField] ConfiguracionTelemetria configuracion = null;

        /// <summary>Partida en curso, o null.</summary>
        public SesionPartida SesionActual { get; private set; }

        /// <summary>Se envió una partida (id). También se dispara en reintentos idempotentes.</summary>
        public event Action<string> PartidaEnviada;
        /// <summary>El servidor rechazó una partida (id, motivo). Queda guardada en la carpeta de rechazadas.</summary>
        public event Action<string, string> PartidaRechazada;
        /// <summary>No se pudo contactar al servidor o la API key es inválida (mensaje). Las partidas siguen en cola.</summary>
        public event Action<string> ErrorDeConexion;

        public int PartidasPendientes => cola?.Pendientes().Count ?? 0;

        ColaPartidas cola;
        bool enviando;
        string urlBase;
        string apiKey;

        void Awake()
        {
            if (Instancia != null && Instancia != this)
            {
                Destroy(gameObject);
                return;
            }
            Instancia = this;
            DontDestroyOnLoad(gameObject);

            if (configuracion != null)
            {
                urlBase = configuracion.urlBase;
                apiKey = configuracion.apiKey;
            }
            cola = new ColaPartidas(Path.Combine(Application.persistentDataPath, "telemetria"));
            int recuperadas = cola.RecuperarBorradores();
            if (recuperadas > 0) Log($"{recuperadas} partida(s) interrumpida(s) se enviarán como abandonadas");
        }

        void Start()
        {
            StartCoroutine(BucleDeReintentos());
        }

        /// <summary>Cambia la URL o la API key en tiempo de ejecución (p. ej. leídas de un archivo de configuración).</summary>
        public void Configurar(string nuevaUrlBase, string nuevaApiKey)
        {
            urlBase = nuevaUrlBase;
            apiKey = nuevaApiKey;
        }

        // ------------------------------------------------------------------ Partida

        /// <summary>Inicia una partida. Si había otra sin terminar, se cierra como abandonada.</summary>
        public SesionPartida IniciarPartida(string codigoEstudiantil)
        {
            if (SesionActual != null && !SesionActual.Finalizada)
                FinalizarPartida(EstadoPartida.Abandonada);
            SesionActual = SesionPartida.Iniciar(codigoEstudiantil);
            Log($"Partida {SesionActual.PartidaId} iniciada para {codigoEstudiantil}");
            return SesionActual;
        }

        /// <summary>Cierra la partida en curso, la guarda en disco y lanza el envío.</summary>
        public void FinalizarPartida(EstadoPartida estado)
        {
            if (SesionActual == null || SesionActual.Finalizada)
            {
                Debug.LogWarning("[Telemetría] No hay una partida en curso para finalizar");
                return;
            }
            var partida = SesionActual.Finalizar(estado);
            if (SesionActual.EventosDescartados > 0)
                Debug.LogWarning($"[Telemetría] Se descartaron {SesionActual.EventosDescartados} eventos (máximo {SesionPartida.MaximoEventos})");
            cola.Encolar(partida);
            Log($"Partida {partida.PartidaId} finalizada ({partida.Estado}, {partida.Eventos.Count} eventos)");
            EnviarPendientes();
        }

        /// <summary>Envía ahora las partidas en cola (no hace nada si ya hay un envío en curso).</summary>
        public void EnviarPendientes()
        {
            if (!enviando && isActiveAndEnabled) StartCoroutine(EnviarCola());
        }

        /// <summary>Comprueba la conexión y la API key. Llama a <paramref name="alTerminar"/>(ok, mensaje).</summary>
        public void VerificarConexion(Action<bool, string> alTerminar)
        {
            StartCoroutine(Ping(alTerminar));
        }

        // ------------------------------------------------------------------ Ciclo de vida

        void OnApplicationPause(bool enPausa)
        {
            // En móviles el sistema puede cerrar el juego estando en segundo plano: se guarda un borrador.
            if (SesionActual == null || SesionActual.Finalizada) return;
            if (enPausa) cola.GuardarBorrador(SesionActual.InstantaneaAbandonada());
            else cola.EliminarBorrador(SesionActual.PartidaId);
        }

        void OnApplicationQuit()
        {
            // Al salir no da tiempo de enviar: se guarda y se enviará en la próxima ejecución.
            if (SesionActual != null && !SesionActual.Finalizada)
                cola.Encolar(SesionActual.Finalizar(EstadoPartida.Abandonada));
        }

        // ------------------------------------------------------------------ Envío

        IEnumerator BucleDeReintentos()
        {
            float intervalo = configuracion != null ? configuracion.intervaloReintentoSegundos : 60f;
            while (true)
            {
                if (!enviando) yield return EnviarCola();
                yield return new WaitForSecondsRealtime(intervalo);
            }
        }

        IEnumerator EnviarCola()
        {
            if (enviando || string.IsNullOrEmpty(urlBase)) yield break;
            if (string.IsNullOrEmpty(apiKey))
            {
                Debug.LogError("[Telemetría] Falta la API key en ConfiguracionTelemetria");
                yield break;
            }
            enviando = true;
            try
            {
                foreach (var id in cola.Pendientes())
                {
                    string json;
                    try { json = cola.LeerPendiente(id); }
                    catch (IOException) { continue; }

                    using (var req = new UnityWebRequest(urlBase.TrimEnd('/') + "/api/v1/telemetria/partidas", "POST"))
                    {
                        req.uploadHandler = new UploadHandlerRaw(Encoding.UTF8.GetBytes(json));
                        req.downloadHandler = new DownloadHandlerBuffer();
                        req.SetRequestHeader("Content-Type", "application/json");
                        req.SetRequestHeader("X-API-Key", apiKey);
                        req.timeout = configuracion != null ? configuracion.timeoutSegundos : 20;
                        yield return req.SendWebRequest();

                        long codigo = req.responseCode;
                        string cuerpo = req.downloadHandler?.text;
                        if (codigo == 200 || codigo == 201)
                        {
                            cola.MarcarEnviada(id);
                            Log($"Partida {id} enviada (HTTP {codigo})");
                            if (!string.IsNullOrEmpty(cuerpo) && cuerpo.Contains("\"advertencias\":[\""))
                                Debug.LogWarning($"[Telemetría] Advertencias del servidor: {cuerpo}");
                            PartidaEnviada?.Invoke(id);
                        }
                        else if (codigo == 400 || codigo == 422)
                        {
                            // Datos inválidos o estudiante no inscrito: reintentar no lo arregla.
                            cola.MarcarRechazada(id, $"HTTP {codigo}: {cuerpo}");
                            Debug.LogError($"[Telemetría] Partida {id} rechazada (HTTP {codigo}): {cuerpo}");
                            PartidaRechazada?.Invoke(id, cuerpo);
                        }
                        else
                        {
                            string motivo = codigo == 401
                                ? "API key inválida o ausente"
                                : $"Sin conexión con el servidor ({(codigo == 0 ? req.error : "HTTP " + codigo)})";
                            Debug.LogWarning($"[Telemetría] {motivo}. Se reintentará más tarde.");
                            ErrorDeConexion?.Invoke(motivo);
                            yield break; // se conservan las partidas para el próximo intento
                        }
                    }
                }
            }
            finally
            {
                enviando = false;
            }
        }

        IEnumerator Ping(Action<bool, string> alTerminar)
        {
            using (var req = UnityWebRequest.Get(urlBase.TrimEnd('/') + "/api/v1/telemetria/ping"))
            {
                req.SetRequestHeader("X-API-Key", apiKey ?? "");
                req.timeout = configuracion != null ? configuracion.timeoutSegundos : 20;
                yield return req.SendWebRequest();
                bool ok = req.responseCode == 200;
                alTerminar?.Invoke(ok, ok ? req.downloadHandler.text
                    : req.responseCode == 401 ? "API key inválida" : $"Sin conexión: {req.error}");
            }
        }

        void Log(string mensaje)
        {
            if (configuracion == null || configuracion.mostrarMensajesEnConsola) Debug.Log("[Telemetría] " + mensaje);
        }
    }
}
