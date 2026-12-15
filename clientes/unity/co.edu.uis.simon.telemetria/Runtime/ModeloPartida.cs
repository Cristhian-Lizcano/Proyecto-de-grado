using System.Collections.Generic;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;

namespace Uis.Simon.Telemetria
{
    /// <summary>Estado final de una partida, tal como lo espera la API.</summary>
    public enum EstadoPartida
    {
        Completada,
        Abandonada
    }

    /// <summary>Contrato JSON de <c>POST /api/v1/telemetria/partidas</c>.</summary>
    public sealed class PartidaDto
    {
        [JsonProperty("partidaId")] public string PartidaId;
        [JsonProperty("codigoEstudiantil")] public string CodigoEstudiantil;
        [JsonProperty("iniciadaEl")] public string IniciadaEl;
        [JsonProperty("finalizadaEl", NullValueHandling = NullValueHandling.Ignore)] public string FinalizadaEl;
        [JsonProperty("duracionSegundos", NullValueHandling = NullValueHandling.Ignore)] public int? DuracionSegundos;
        [JsonProperty("estado")] public string Estado;
        [JsonProperty("metricasResumen")] public Dictionary<string, JToken> MetricasResumen = new Dictionary<string, JToken>();
        [JsonProperty("eventos")] public List<EventoDto> Eventos = new List<EventoDto>();

        public string ComoJson() => JsonConvert.SerializeObject(this, Formatting.None);

        public static PartidaDto DesdeJson(string json) => JsonConvert.DeserializeObject<PartidaDto>(json);

        internal static string EstadoApi(EstadoPartida estado) =>
            estado == EstadoPartida.Completada ? "COMPLETADA" : "ABANDONADA";
    }

    public sealed class EventoDto
    {
        [JsonProperty("tipoEvento")] public string TipoEvento;
        [JsonProperty("ocurridoEl")] public string OcurridoEl;
        [JsonProperty("datosEvento")] public JObject DatosEvento = new JObject();
    }
}
