# Ejecuta las pruebas unitarias del backend dentro de un contenedor con Java 21 (no requiere JDK instalado).
# Uso, desde la raíz del repositorio:  .\pruebas\pruebas-unitarias.ps1
$backend = Join-Path (Split-Path $PSScriptRoot -Parent) 'backend'
docker run --rm -v "${backend}:/src:ro" -v "repositorio-m2:/root/.m2" maven:3.9-eclipse-temurin-21 `
    sh -c "cp -r /src /app && cd /app && mvn -B -q test; codigo=`$?; cat target/surefire-reports/*.txt 2>/dev/null | grep -E 'Tests run|FAIL|ERROR'; echo RESULTADO=`$codigo; exit `$codigo"
exit $LASTEXITCODE
