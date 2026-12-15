using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text.RegularExpressions;
using Newtonsoft.Json.Linq;

namespace Uis.Simon.Telemetria
{
    /// <summary>
    /// Registra lo que ocurre durante una partida (métricas de resumen y eventos) y la convierte al formato de la API.
    /// No depende de Unity: puede usarse también desde un adaptador .NET.
    /// </summary>
    /// <example>
    /// var sesion = SesionPartida.Iniciar("2200001");
    /// sesion.Evento("respuesta", new { nivel = 1, tema = "celula", correcta = true, tiempoRespuesta = 4.2 });
    /// sesion.SumarMetrica("aciertos", 1);
    /// sesion.Metrica("puntaje", 850).Metrica("aprobado", true);
    /// PartidaDto partida = sesion.Finalizar(EstadoPartida.Completada);
    /// </example>
    public sealed class SesionPartida
    {
        /// <summary>Mismo patrón que valida el servidor para las claves de variables y tipos de evento.</summary>
        static readonly Regex Clave = new Regex("^[A-Za-z][A-Za-z0-9_]{0,59}$");
        public const int MaximoEventos = 10000;

        readonly PartidaDto partida;
        readonly DateTimeOffset inicio;
        bool finalizada;

        public string PartidaId => partida.PartidaId;
        public string CodigoEstudiantil => partida.CodigoEstudiantil;
        public bool Finalizada => finalizada;
        public int CantidadEventos => partida.Eventos.Count;
        /// <summary>Eventos descartados por superar <see cref="MaximoEventos"/>.</summary>
        public int EventosDescartados { get; private set; }

        SesionPartida(string codigoEstudiantil, DateTimeOffset inicio)
        {
            this.inicio = inicio;
            partida = new PartidaDto
            {
                PartidaId = Guid.NewGuid().ToString(),
                CodigoEstudiantil = codigoEstudiantil,
                IniciadaEl = Fecha(inicio)
            };
        }

        /// <summary>Comienza una partida para el estudiante identificado por su código estudiantil.</summary>
        public static SesionPartida Iniciar(string codigoEstudiantil)
        {
            if (string.IsNullOrWhiteSpace(codigoEstudiantil))
                throw new ArgumentException("El código estudiantil es obligatorio", nameof(codigoEstudiantil));
            if (codigoEstudiantil.Trim().Length > 30)
                throw new ArgumentException("El código estudiantil admite máximo 30 caracteres", nameof(codigoEstudiantil));
            return new SesionPartida(codigoEstudiantil.Trim(), DateTimeOffset.UtcNow);
        }

        // ---- Métricas de resumen (tipos estables: número, booleano o texto) ----

        public SesionPartida Metrica(string clave, double valor) => Guardar(clave, new JValue(valor));
        public SesionPartida Metrica(string clave, int valor) => Guardar(clave, new JValue(valor));
        public SesionPartida Metrica(string clave, bool valor) => Guardar(clave, new JValue(valor));
        public SesionPartida Metrica(string clave, string valor) => Guardar(clave, new JValue(valor));

        /// <summary>Suma <paramref name="delta"/> a una métrica numérica (la crea en 0 si no existe).</summary>
        public SesionPartida SumarMetrica(string clave, double delta = 1)
        {
            double actual = 0;
            if (partida.MetricasResumen.TryGetValue(clave, out var token) &&
                (token.Type == JTokenType.Integer || token.Type == JTokenType.Float))
                actual = token.Value<double>();
            double nuevo = actual + delta;
            return nuevo == Math.Floor(nuevo) && Math.Abs(nuevo) < int.MaxValue
                ? Metrica(clave, (int)nuevo)
                : Metrica(clave, nuevo);
        }

        /// <summary>Valor actual de una métrica, o el valor por defecto si no existe.</summary>
        public T LeerMetrica<T>(string clave, T porDefecto = default)
            => partida.MetricasResumen.TryGetValue(clave, out var t) ? t.Value<T>() : porDefecto;

        // ---- Eventos ----

        /// <summary>
        /// Registra un evento. <paramref name="datos"/> puede ser un objeto anónimo
        /// (<c>new { nivel = 1, correcta = true }</c>) o un <c>Dictionary&lt;string, object&gt;</c>.
        /// </summary>
        public SesionPartida Evento(string tipoEvento, object datos = null)
        {
            VerificarAbierta();
            ValidarClave(tipoEvento, "tipo de evento");
            if (partida.Eventos.Count >= MaximoEventos)
            {
                EventosDescartados++;
                return this;
            }
            JObject json = datos == null ? new JObject() : JObject.FromObject(datos);
            foreach (var propiedad in json.Properties())
            {
                ValidarClave(propiedad.Name, "campo del evento " + tipoEvento);
                if (propiedad.Value.Type == JTokenType.Object || propiedad.Value.Type == JTokenType.Array)
                    throw new ArgumentException(
                        $"El campo '{propiedad.Name}' del evento '{tipoEvento}' debe ser número, booleano o texto");
            }
            partida.Eventos.Add(new EventoDto
            {
                TipoEvento = tipoEvento,
                OcurridoEl = Fecha(DateTimeOffset.UtcNow),
                DatosEvento = json
            });
            return this;
        }

        // ---- Cierre ----

        /// <summary>Cierra la partida y devuelve los datos listos para enviar. Solo puede llamarse una vez.</summary>
        public PartidaDto Finalizar(EstadoPartida estado)
        {
            VerificarAbierta();
            finalizada = true;
            var fin = DateTimeOffset.UtcNow;
            partida.FinalizadaEl = Fecha(fin);
            partida.DuracionSegundos = (int)Math.Max(0, Math.Round((fin - inicio).TotalSeconds));
            partida.Estado = PartidaDto.EstadoApi(estado);
            return partida;
        }

        /// <summary>
        /// Copia de la partida en curso marcada como abandonada, sin cerrarla. Se usa para guardar un borrador
        /// cuando el juego pasa a segundo plano y podría ser cerrado por el sistema operativo.
        /// </summary>
        public PartidaDto InstantaneaAbandonada()
        {
            var copia = PartidaDto.DesdeJson(partida.ComoJson());
            var ahora = DateTimeOffset.UtcNow;
            copia.FinalizadaEl = Fecha(ahora);
            copia.DuracionSegundos = (int)Math.Max(0, Math.Round((ahora - inicio).TotalSeconds));
            copia.Estado = PartidaDto.EstadoApi(EstadoPartida.Abandonada);
            return copia;
        }

        SesionPartida Guardar(string clave, JValue valor)
        {
            VerificarAbierta();
            ValidarClave(clave, "métrica");
            partida.MetricasResumen[clave] = valor;
            return this;
        }

        void VerificarAbierta()
        {
            if (finalizada) throw new InvalidOperationException("La partida ya fue finalizada");
        }

        static void ValidarClave(string clave, string que)
        {
            if (clave == null || !Clave.IsMatch(clave))
                throw new ArgumentException(
                    $"Clave de {que} inválida: '{clave}'. Use letras, números y _ (debe iniciar con letra), p. ej. tiempoRespuesta");
        }

        /// <summary>ISO-8601 con zona horaria, en UTC (p. ej. 2026-12-14T15:00:00.123+00:00).</summary>
        static string Fecha(DateTimeOffset f) =>
            f.ToUniversalTime().ToString("yyyy-MM-dd'T'HH:mm:ss.fffzzz", CultureInfo.InvariantCulture);
    }
}
