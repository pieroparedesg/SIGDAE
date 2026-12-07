#!/usr/bin/env bash
# Detiene la aplicacion SIGDAE, la recompila (sin pruebas) y la arranca en el puerto 8080. Uso: bash herramientas/reiniciar_app.sh
cd "$(dirname "$0")/../sigdae-app" || exit 1
powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -like '*sigdae-app-0.1.0.jar*' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force }"
sleep 2
mvn -q package -DskipTests 2>&1 | tail -8
[ -f target/sigdae-app-0.1.0.jar ] || { echo "no hay jar"; exit 1; }
(nohup java -jar target/sigdae-app-0.1.0.jar > ../app_run.log 2>&1 &)
for i in $(seq 1 90); do curl -s -o /dev/null localhost:8080/login && break; sleep 1; done
curl -s -o /dev/null -w "login %{http_code}\n" localhost:8080/login
