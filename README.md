# Kata 5 - Balanceo de carga con NGINX y Consul

## Objetivo

En esta kata he montado un balanceador de carga con NGINX delante de varias réplicas de un servicio de Fibonacci hecho con Javalin. Hay dos versiones del servicio (v1 y v2) y cada una tiene su propia ruta pública:

- `GET /api/v1/fibonacci/?n=...` va a las réplicas de la versión 1.
- `GET /api/v2/fibonacci/?n=...` va a las réplicas de la versión 2.

Cada réplica, al arrancar, se registra en Consul. Consul comprueba su salud llamando a `/health` y NGINX le pregunta por DNS qué réplicas están sanas. Así, si paro una réplica o arranco una nueva, NGINX se entera solo, sin cambiar su configuración ni reiniciarlo, y el cliente sigue usando las mismas URL.

## Cómo compilar y ejecutar

### 1. Compilar el servicio

```
cd fibonacci-service
mvn package
```

También se puede hacer desde IntelliJ: panel Maven > `fibonacci-service` > Lifecycle > `package`. Se genera `fibonacci-service/target/fibonacci-service-1.0.jar`, que ya lleva dentro Javalin y Gson.

### 2. Arrancar Consul y NGINX

Con Docker Desktop en marcha:

```
cd load-balancer
docker compose up -d --wait
```

### 3. Arrancar las réplicas

Desde la raíz del proyecto, cada réplica en una terminal distinta:

```
java -jar fibonacci-service/target/fibonacci-service-1.0.jar v1-a localhost 8081 http://localhost:8500 fibonacci_service_v1
java -jar fibonacci-service/target/fibonacci-service-1.0.jar v1-b localhost 8082 http://localhost:8500 fibonacci_service_v1
java -jar fibonacci-service/target/fibonacci-service-1.0.jar v2-a localhost 8083 http://localhost:8500 fibonacci_service_v2
java -jar fibonacci-service/target/fibonacci-service-1.0.jar v2-b localhost 8084 http://localhost:8500 fibonacci_service_v2
```

Los argumentos son: identificador de la réplica, host, puerto, dirección de Consul y nombre del servicio en Consul.

En Linux, Mac o Git Bash también se puede hacer todo esto (Consul, NGINX y las 4 réplicas) con el script `load-balancer/start.sh`.

### 4. Ejecutar el cliente

Ejecutar la clase `kata5.Main` de `fibonacci-client` (desde IntelliJ con el botón ▶). Hace 6 peticiones a cada ruta con `n=10` y muestra qué réplica respondió a cada una.

Opcionalmente se le puede pasar la URL de NGINX y el número de peticiones por ruta, por ejemplo `http://localhost:8090 10`.

### 5. Parar todo

`Ctrl+C` en cada réplica y después:

```
cd load-balancer
docker compose down
```

## Dependencias y versión de JDK

- JDK 25 o superior (yo he usado JDK 27).
- Maven (yo he usado el que trae IntelliJ).
- Docker Desktop con Docker Compose.
- NGINX 1.28 (imagen `nginx:1.28`). El guion pide la 1.27.3 o posterior, porque antes la versión libre no podía usar `resolve` dentro de un upstream.
- Consul 2.1.0 (imagen `hashicorp/consul:2.1.0`).
- Javalin 7.2.4 y Gson 2.14.0 en el servicio.
- El cliente no usa librerías externas, solo `java.net.http.HttpClient`.

## Estructura y clases principales

```
kata5/
├── fibonacci-service/     el servicio (cada réplica es una ejecución de este jar)
├── fibonacci-client/      el cliente de prueba
└── load-balancer/
    ├── compose.yaml       arranca Consul y NGINX con Docker
    ├── webservice.conf    configuración de NGINX
    ├── start.sh           arranca Consul, NGINX y 4 réplicas (Linux, Mac o Git Bash)
    └── check              URL de Consul para ver la salud de cada servicio
```

**Servicio (`fibonacci-service`)**
- `Main`: lee los argumentos y arranca la réplica.
- `Replica`: los datos de una réplica (id, nombre del servicio, host y puerto). También calcula la dirección con la que Consul y NGINX la ven desde Docker (`host.docker.internal`).
- `ConsulRegistry`: registra la réplica en Consul con su id, dirección, puerto y la comprobación de salud en `/health`.
- `Webservice`: las rutas HTTP. `/` devuelve la serie de Fibonacci con la cabecera `X-Node` (el id de la réplica) y `/health` responde `OK`. Si `n` no es un número entre 0 y 47 devuelve un 400.
- `FibonacciSeries`: el cálculo de la serie.

**Cliente (`fibonacci-client`)**
- `Main`: hace varias peticiones a cada ruta y al final cuenta cuántas respondió cada réplica.
- `FibonacciClient`: hace las peticiones HTTP y lee la cabecera `X-Node`.
- `Reply`: guarda el estado, la réplica y el cuerpo de cada respuesta.

## Componentes: versiones, puertos y red

| Componente | Dónde se ejecuta | Versión | Puerto |
|---|---|---|---|
| NGINX | Docker | 1.28 | `8090` en mi ordenador → `80` dentro del contenedor |
| Consul | Docker | 2.1.0 | `8500` (web y API) y `8600` (DNS) |
| Réplicas | En mi ordenador (`java -jar`) | — | `8081`, `8082`, `8083`, `8084` (y `8085` para la prueba de alta) |
| Cliente | En mi ordenador | — | Llama a `http://localhost:8090` |

**Red:** Consul y NGINX están en la misma red de Docker Compose, así que NGINX llega a Consul usando el nombre `consul`. Las réplicas no están en Docker sino en mi ordenador. Desde dentro de Docker, `localhost` es el propio contenedor, así que las réplicas se registran con la dirección `host.docker.internal`, que es como Docker Desktop llama al ordenador. Así Consul puede comprobar su `/health` y NGINX puede enviarles las peticiones.

```
cliente ──► NGINX (localhost:8090)
              ├── /api/v1/fibonacci/ ──► upstream fibonacci_v1 ──► v1-a :8081, v1-b :8082
              └── /api/v2/fibonacci/ ──► upstream fibonacci_v2 ──► v2-a :8083, v2-b :8084
                         ▲
                         └── pregunta por DNS (consul:8600) qué réplicas están sanas
```

## Rutas, upstreams y nombres en Consul

| Ruta pública | Upstream en NGINX | Nombre del servicio en Consul | Réplicas |
|---|---|---|---|
| `/api/v1/fibonacci/` | `fibonacci_v1` | `fibonacci_service_v1` | `v1-a`, `v1-b` |
| `/api/v2/fibonacci/` | `fibonacci_v2` | `fibonacci_service_v2` | `v2-a`, `v2-b` |

Cada upstream tiene `zone`, `resolver consul:8600 valid=5s` y `server service.consul service=<nombre> resolve`. Con esto NGINX busca en el DNS de Consul los registros SRV del servicio (dirección y puerto de cada réplica sana) y vuelve a preguntar cada 5 segundos. Por eso los cambios de réplicas se notan sin tocar NGINX.

Cualquier otra ruta devuelve 404.

## Cómo comprobar el reparto, la baja y el alta

Con Consul, NGINX y las 4 réplicas arrancados:

**Reparto:** ejecutar el cliente. También se puede probar a mano:
```
curl.exe -i "http://localhost:8090/api/v1/fibonacci/?n=10"
curl.exe -i "http://localhost:8090/api/v2/fibonacci/?n=10"
```
La cabecera `X-Node` dice qué réplica respondió. En Linux o Mac se usa `curl` en lugar de `curl.exe`.

**Estado en Consul:** abrir http://localhost:8500, entrar en cada servicio y mirar la pestaña Instances. También se ve en JSON en las URL del fichero `check`:
```
http://localhost:8500/v1/health/service/fibonacci_service_v1
http://localhost:8500/v1/health/service/fibonacci_service_v2
```

**Baja:** parar una réplica con `Ctrl+C` (por ejemplo `v1-b`), esperar unos 10 segundos y ejecutar el cliente.

**Alta:** arrancar una réplica nueva:
```
java -jar fibonacci-service/target/fibonacci-service-1.0.jar v1-c localhost 8085 http://localhost:8500 fibonacci_service_v1
```
esperar unos 10 segundos y ejecutar el cliente.

Hay que esperar porque Consul comprueba la salud cada 5 segundos y NGINX guarda la respuesta del DNS otros 5 segundos (`valid=5s`), así que un cambio puede tardar hasta unos 10 segundos en notarse.

## Vídeo

Enlace al vídeo (máximo 7 minutos): PENDIENTE

## Cómo he repetido la kata

El punto de partida es el proyecto que nos dio el profesor (commit inicial de `master`), que solo tenía un upstream y el nombre del servicio fijo en el código.

He hecho el mismo despliegue tres veces desde ese punto, cada vez en una rama, con los mismos pasos: preparar el servicio para que el nombre en Consul se pase como argumento, añadir el segundo upstream en NGINX, arrancar dos réplicas por versión y hacer el cliente que prueba las dos rutas. En cada repetición he comprobado el reparto, la baja y el alta.

- `first-try`: réplicas `v1-a`, `v1-b`, `v2-a`, `v2-b` y puerto público 8080.
- `second-try`: cambian los identificadores de las réplicas a `fib1-n1`, `fib1-n2`, `fib2-n1`, `fib2-n2`.
- `third-try`: cambia el puerto público de NGINX a 8090.
- `develop`: parte de `third-try` y añade este README. Después se une a `master`, que tiene la versión final.

Además de lo que pedía el guion, separé el servicio del profesor en clases más pequeñas (antes todo estaba en `Webservice`) y añadí que devuelva 400 si `n` no es válido, en lugar de fallar con un 500.

## Verificación

La he hecho a mano con el cliente, en las tres ramas. Estas son algunas de las salidas.

### Reparto (`first-try`)

Responden las dos réplicas de cada grupo y todas dan el mismo resultado:
```
== GET /api/v1/fibonacci/?n=10
1. 200 | X-Node: v1-b | [0,1,1,2,3,5,8,13,21,34]
2. 200 | X-Node: v1-b | [0,1,1,2,3,5,8,13,21,34]
3. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
4. 200 | X-Node: v1-b | [0,1,1,2,3,5,8,13,21,34]
5. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
6. 200 | X-Node: v1-b | [0,1,1,2,3,5,8,13,21,34]
Respuestas por réplica: {v1-a=2, v1-b=4}

== GET /api/v2/fibonacci/?n=10
...
Respuestas por réplica: {v2-a=2, v2-b=4}
```

El reparto no sale exactamente alterno porque NGINX tiene varios procesos (workers) y cada uno va alternando por su cuenta. Lo importante es que responden las dos réplicas.

### Baja (`third-try`, puerto 8090)

Después de parar `v1-b`, la ruta v1 sigue funcionando con la réplica que queda y la ruta v2 no se ve afectada:
```
== GET /api/v1/fibonacci/?n=10
1. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
...
6. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
Respuestas por réplica: {v1-a=6}

== GET /api/v2/fibonacci/?n=10
...
Respuestas por réplica: {v2-a=3, v2-b=3}
```

### Alta (`third-try`, puerto 8090)

Después de arrancar `v1-c`, empieza a recibir peticiones sin reiniciar NGINX:
```
== GET /api/v1/fibonacci/?n=10
1. 200 | X-Node: v1-c | [0,1,1,2,3,5,8,13,21,34]
2. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
3. 200 | X-Node: v1-c | [0,1,1,2,3,5,8,13,21,34]
4. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
5. 200 | X-Node: v1-c | [0,1,1,2,3,5,8,13,21,34]
6. 200 | X-Node: v1-a | [0,1,1,2,3,5,8,13,21,34]
Respuestas por réplica: {v1-a=3, v1-c=3}

== GET /api/v2/fibonacci/?n=10
...
Respuestas por réplica: {v2-a=3, v2-b=3}
```

### Resumen de las tres repeticiones

| Rama | Reparto | Baja | Alta |
|---|---|---|---|
| `first-try` | `{v1-a=2, v1-b=4}` / `{v2-a=2, v2-b=4}` | `{v1-a=6}` | `{v1-a=3, v1-c=3}` |
| `second-try` | `{fib1-n1=3, fib1-n2=3}` / `{fib2-n1=3, fib2-n2=3}` | `{fib1-n1=6}` | `{fib1-n1=3, fib1-n3=3}` |
| `third-try` | Responden `v2-a` y `v2-b` en v2, y `v1-a` y `v1-c` en v1 | `{v1-a=6}` | `{v1-a=3, v1-c=3}` |

En todas las pruebas, cada ruta solo la atendieron réplicas de su grupo.
