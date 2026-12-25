# Deploy de Salgado D'Ouro (por código, desde GitHub)

Regla de Victor (24 dic 2026): el deploy se intenta siempre por el código
que se envía a GitHub, para activarlo él en su celular y que Julia continúe.

## Ya está en el código

- `.github/workflows/deploy-pages.yml`: publica la carpeta `frontend/`
  en GitHub Pages en cada push a `main` que toque `frontend/`, y también
  se puede ejecutar a mano (Actions > Deploy frontend a GitHub Pages >
  Run workflow).
- `vercel.json`: si se importa el repo en Vercel, sirve `frontend/`
  sin build.

## Paso único en el celular (Victor)

1. Abrir https://github.com/VictorSilot/salgado-douro
2. Tocar **Settings** (Configuración) del repositorio.
3. En el menú de la izquierda, tocar **Pages**.
4. En **Build and deployment > Source**, elegir **GitHub Actions**.
5. Ir a la pestaña **Actions**, abrir "Deploy frontend a GitHub Pages"
   y tocar **Run workflow** (o esperar al próximo push).

El sitio quedará en https://victorsilot.github.io/salgado-douro/

Ojo: con el repositorio **privado**, GitHub Pages pide plan de pago
(GitHub Pro). Si Pages no deja activarlo, las opciones son: hacer el
repositorio público (decisión de Victor) o importar el repo en Vercel
usando el `vercel.json` ya incluido. No se hizo público sin su permiso.

## Pendiente para que funcione completo en el celular

El frontend hoy llama a `http://localhost:8080/api` (backend Java local).
Publicado el frontend, en el celular no habrá backend: falta desplegar
el backend Java en internet (ej. Render/Railway), base de datos
persistente, cambiar la URL de la API en `frontend/index.html` y
agregar inicio de sesión, como dice el LEEME.md.

## Actualización 25 dic 2026 — app funcionando en el celular

El frontend ya no depende del backend: calcula en el navegador y guarda
configuración y ventas en el propio aparato (localStorage). Sitio:
https://victorsilot.github.io/salgado-douro/

Backend Java corregido (CORS abierto, escucha en 0.0.0.0, puerto $PORT,
validación de mes con 400, /api/health) y listo para hospedar por código:
`Dockerfile` + `render.yaml`. Paso único de Victor si quiere backend en
internet (opcional): entrar a render.com, "New > Blueprint", elegir este
repo y tocar Apply; luego abrir el sitio con `?api=https://<url-render>`
una vez y queda guardado. Ojo: en el plan gratis de Render la base H2 es
efímera; la persistencia real hoy es el localStorage del celular.
