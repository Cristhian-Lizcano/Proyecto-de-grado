#!/usr/bin/env sh
# Ejecuta las pruebas unitarias del backend dentro de un contenedor con Java 21 (no requiere JDK instalado).
# Uso, desde cualquier carpeta del repositorio:  sh pruebas/pruebas-unitarias.sh
backend="$(cd "$(dirname "$0")/../backend" && pwd)"
docker run --rm -v "$backend:/src:ro" -v repositorio-m2:/root/.m2 maven:3.9-eclipse-temurin-21 \
    sh -c 'cp -r /src /app && cd /app && rm -rf target && mvn -B -q test; codigo=$?; cat target/surefire-reports/*.txt 2>/dev/null | grep -E "Tests run|FAIL|ERROR"; echo RESULTADO=$codigo; exit $codigo'
