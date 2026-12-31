// Habla con el servidor de Forja. Esta clave es pública: las tablas están cerradas y solo se usan funciones protegidas.
const SERVIDOR = 'https://lyjqkpxyccvswlvqrhfs.supabase.co';
const CLAVE = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Imx5anFrcHh5Y2N2c3dsdnFyaGZzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc4NDgyNTYsImV4cCI6MjExMzQyNDI1Nn0.VND_7UFxG2nTZ2F5iDvJsGFqdgyrlZBO8rBQZOidbZ8';
async function llamar(ruta, cuerpo, sesion) {
  let r;
  try { r = await fetch(SERVIDOR + ruta, { method: 'POST', headers: { apikey: CLAVE, Authorization: 'Bearer ' + (sesion || CLAVE), 'Content-Type': 'application/json' }, body: JSON.stringify(cuerpo) }); }
  catch (e) { throw new Error('No se pudo conectar. Revisa tu internet y prueba de nuevo.'); }
  const t = await r.text(); let j = null; try { j = JSON.parse(t); } catch (e) { /* vacío */ }
  if (!r.ok) {
    const m = (j && (j.message || j.msg || j.error_description)) || '';
    throw new Error(/no autorizado/.test(m) ? 'Ese código no corresponde a ningún perfil. Revisa que esté completo.' : /muchos reportes/.test(m) ? 'Hoy llegaron muchos mensajes. Prueba mañana.' : 'No se pudo completar. Prueba de nuevo en un momento.');
  }
  return j;
}
function decir(id, texto, bien) { const e = document.getElementById(id); e.textContent = texto; e.className = 'msg ' + (bien ? 'ok' : 'bad'); }
