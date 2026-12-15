using UnityEngine;

namespace Uis.Simon.Telemetria
{
    /// <summary>Configuración del cliente. Cree el recurso en Assets → Create → UIS SIMON → Configuración de telemetría.</summary>
    [CreateAssetMenu(fileName = "ConfiguracionTelemetria", menuName = "UIS SIMON/Configuración de telemetría")]
    public sealed class ConfiguracionTelemetria : ScriptableObject
    {
        [Tooltip("URL del backend, sin barra final. Ej.: https://simon.uis.edu.co o http://localhost:8080")]
        public string urlBase = "http://localhost:8080";

        [Tooltip("API key del videojuego (la entrega el administrador al registrarlo). No la suba a un repositorio público.")]
        public string apiKey = "";

        [Min(3)] public int timeoutSegundos = 20;

        [Tooltip("Cada cuánto reintentar el envío de partidas pendientes")]
        [Min(10)] public float intervaloReintentoSegundos = 60;

        public bool mostrarMensajesEnConsola = true;
    }
}
