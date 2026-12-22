# --- Compilación ---
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# --- Servidor web (nginx sirve la SPA y redirige /api al backend) ---
FROM nginx:1.29-alpine
# Proxy del que se acepta X-Forwarded-For (dirección o rango CIDR). Por defecto ninguno externo: nginx es el borde.
ENV PROXY_CONFIABLE=127.0.0.1 \
    NGINX_ENVSUBST_FILTER="PROXY_CONFIABLE|NGINX_LOCAL_RESOLVERS" \
    NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
COPY cabeceras-seguridad.conf /etc/nginx/cabeceras-seguridad.conf
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s --retries=3 CMD wget -q -O /dev/null http://127.0.0.1/ || exit 1
