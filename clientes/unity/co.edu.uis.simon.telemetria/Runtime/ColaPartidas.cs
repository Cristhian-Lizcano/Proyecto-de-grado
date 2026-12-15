using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;

namespace Uis.Simon.Telemetria
{
    /// <summary>
    /// Almacenamiento local de partidas en disco. Toda partida se guarda antes de intentar enviarla, para no
    /// perderla si no hay conexión o si el juego se cierra. No depende de Unity.
    /// </summary>
    public sealed class ColaPartidas
    {
        readonly string pendientes;
        readonly string borradores;
        readonly string rechazadas;

        public ColaPartidas(string carpetaBase)
        {
            pendientes = Path.Combine(carpetaBase, "pendientes");
            borradores = Path.Combine(carpetaBase, "borradores");
            rechazadas = Path.Combine(carpetaBase, "rechazadas");
            Directory.CreateDirectory(pendientes);
            Directory.CreateDirectory(borradores);
            Directory.CreateDirectory(rechazadas);
        }

        public string CarpetaRechazadas => rechazadas;

        /// <summary>Partida terminada, lista para enviar.</summary>
        public void Encolar(PartidaDto partida)
        {
            Escribir(Path.Combine(pendientes, partida.PartidaId + ".json"), partida.ComoJson());
            EliminarBorrador(partida.PartidaId);
        }

        /// <summary>Partida en curso guardada por precaución (se envía como abandonada si el juego no vuelve).</summary>
        public void GuardarBorrador(PartidaDto instantanea) =>
            Escribir(Path.Combine(borradores, instantanea.PartidaId + ".json"), instantanea.ComoJson());

        public void EliminarBorrador(string partidaId) => Borrar(Path.Combine(borradores, partidaId + ".json"));

        /// <summary>Pasa a pendientes los borradores de sesiones anteriores que no terminaron (juego cerrado o caído).</summary>
        public int RecuperarBorradores()
        {
            int n = 0;
            foreach (var archivo in Directory.GetFiles(borradores, "*.json"))
            {
                var destino = Path.Combine(pendientes, Path.GetFileName(archivo));
                if (!File.Exists(destino)) File.Move(archivo, destino);
                else File.Delete(archivo);
                n++;
            }
            return n;
        }

        /// <summary>Identificadores pendientes de envío, del más antiguo al más reciente.</summary>
        public IReadOnlyList<string> Pendientes() =>
            new DirectoryInfo(pendientes).GetFiles("*.json")
                .OrderBy(f => f.CreationTimeUtc)
                .Select(f => Path.GetFileNameWithoutExtension(f.Name))
                .ToList();

        public string LeerPendiente(string partidaId) => File.ReadAllText(Path.Combine(pendientes, partidaId + ".json"));

        public void MarcarEnviada(string partidaId) => Borrar(Path.Combine(pendientes, partidaId + ".json"));

        /// <summary>El servidor rechazó la partida (datos inválidos): se aparta con el motivo para revisarla.</summary>
        public void MarcarRechazada(string partidaId, string motivo)
        {
            var origen = Path.Combine(pendientes, partidaId + ".json");
            if (!File.Exists(origen)) return;
            var destino = Path.Combine(rechazadas, partidaId + ".json");
            if (File.Exists(destino)) File.Delete(destino);
            File.Move(origen, destino);
            File.WriteAllText(Path.Combine(rechazadas, partidaId + ".motivo.txt"), motivo ?? "");
        }

        static void Escribir(string ruta, string contenido)
        {
            // Escritura atómica: si el juego se cierra a mitad, no queda un archivo corrupto.
            var temporal = ruta + ".tmp";
            File.WriteAllText(temporal, contenido);
            if (File.Exists(ruta)) File.Delete(ruta);
            File.Move(temporal, ruta);
        }

        static void Borrar(string ruta)
        {
            try { if (File.Exists(ruta)) File.Delete(ruta); }
            catch (IOException) { /* se reintentará en el próximo envío */ }
        }
    }
}
