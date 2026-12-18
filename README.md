# PetSalud — Evaluación Final Transversal (Backend II)

Backend de la Clínica Veterinaria PetSalud, desarrollado para **Desarrollo Backend II (PBY2202), Duoc UC**.

La EFT continúa el proyecto de semanas anteriores como **monolito Spring Boot**, según la aclaración del profesor. Mantiene controladores, servicios, repositorios, entidades, DTO y pruebas en una sola aplicación. Un servicio Java no representa una aplicación independiente.

**Equipo:** Cinthya Guzmán, Mercedes Malandrino y Matías Suárez.
**Profesor:** Gabriel Grobier.
**Repositorio:** https://github.com/cinthya-duoc/backendpetsaludS8
**Rama de trabajo EFT:** `examen-final`. Estos cambios deben publicarse antes de entregar; no se presupone su integración en `main`.

## Funcionalidades

| Área | Comportamiento |
|---|---|
| Usuarios y mascotas | Registro, autenticación y consultas protegidas por propiedad |
| Citas | Agenda por veterinario, detección de horario ocupado y estados permitidos |
| Historial clínico | Expedientes con diagnósticos y tratamientos; vacunaciones y resultados de laboratorio |
| Seguimientos | Programación de controles médicos y desparasitaciones |
| Recordatorios | Avisos internos automáticos para próximas dosis y seguimientos; ventana predeterminada de 7 días |
| Sucursales e inventario | Existencias y umbrales independientes por combinación sucursal/producto |
| Reposición | Proveedores, configuraciones y generación automática de pedidos; recepción y cancelación |
| Ventas | Sucursal, productos y cantidades; importes históricos y descuento de inventario |
| Servicios | Catálogo activo, registro en citas completadas, importe histórico y puntos |
| Fidelización | Puntos automáticos por ventas y servicios; consulta y canje de saldo |
| Notificaciones | Avisos internos de Promoción, Adopción, Evento y Recordatorio |
| Reportes | Productos más vendidos, tendencia diaria de compras y servicios más demandados |

Las notificaciones se consultan dentro de la API: **no se envían correos, SMS ni mensajes externos**. Programar un seguimiento no reserva una cita ni confirma una atención realizada.

## Tecnologías y estructura

Java 17, Spring Boot 3.3.6, Maven, Spring Security/JWT, JPA/Hibernate, MySQL, Bean Validation, springdoc-openapi 2.6.0, Spring HATEOAS y Lombok.

JUnit Jupiter y Mockito llegan mediante `spring-boot-starter-test`; también se utiliza `spring-security-test`. H2 tiene alcance `test`. JaCoCo 0.8.13 genera los informes de cobertura.

- `src/main/java/com/petsalud/backendpetsalud/`: código de producción.
- `controller/`: HTTP, permisos y OpenAPI.
- `service/`: reglas y transacciones.
- `repository/`: consultas y bloqueos.
- `entity/`, `dto/`, `hateoas/`: persistencia, contratos y navegación.
- `src/main/resources/db/`: scripts SQL.
- `src/test/java/`: pruebas unitarias, web, persistencia e integración.
- `src/test/resources/application-test.properties`: perfil H2, sin tareas automáticas.
- `openapi.json`: especificación exportada en la raíz para revisión docente.

## Instalación y ejecución

### Proyecto y configuración

Para clonar el estado publicado de la EFT, la rama `examen-final` debe estar subida al repositorio:

```bash
git clone --branch examen-final https://github.com/cinthya-duoc/backendpetsaludS8.git backendpetsaludEFT
cd backendpetsaludEFT
```

Desde la carpeta del proyecto, verifica que Java 17 y Maven estén disponibles con `java -version` y `mvn -version`. En macOS puedes seleccionar Java 17 con `export JAVA_HOME="$(/usr/libexec/java_home -v 17)"`; en otros sistemas configura `JAVA_HOME` según tu instalación.

Copia `.env.example` a `.env` si aún no existe. Completa localmente:

```properties
DB_USER=petsalud_app
DB_PASSWORD=REEMPLAZAR_LOCALMENTE
JWT_SECRET=REEMPLAZAR_POR_UN_SECRETO_BASE64
```

Genera un secreto JWT con `openssl rand -base64 32`. Spring importa `.env` automáticamente; no hace falta ejecutar `source .env`. No publiques secretos ni JWT.

El equipo utiliza **`letrasypapeles_db`** (puedes elegir otro nombre y ajustar la URL). El valor predeterminado de `application.properties` es `petsalud_db`; por eso se configura explícitamente la URL en la terminal.

### Base existente del equipo

Con MySQL funcionando y las migraciones ya aplicadas:

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/letrasypapeles_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
SPRING_JPA_HIBERNATE_DDL_AUTO=none mvn spring-boot:run
```

Repite los `export` al abrir una terminal nueva. Espera `Started BackendpetsaludApplication` y deja la terminal funcionando mientras utilizas Postman. Detén la aplicación con Ctrl+C.

- API: http://localhost:8080
- Swagger: http://localhost:8080/swagger-ui/index.html
- Especificación: http://localhost:8080/v3/api-docs
- Registro de ejecución: `logs/petsalud.log`

### Instalación nueva

Crea la base con una cuenta MySQL administradora y concede acceso a una cuenta de aplicación. Usa una contraseña propia:

```sql
CREATE DATABASE letrasypapeles_db
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'petsalud_app'@'localhost' IDENTIFIED BY 'REEMPLAZAR_LOCALMENTE';
GRANT ALL PRIVILEGES ON letrasypapeles_db.* TO 'petsalud_app'@'localhost';
```

No repitas estas instrucciones si la base o la cuenta ya existen.

Desde la raíz del proyecto, abre MySQL y prepara las tablas de seguridad:

```sql
USE letrasypapeles_db;
SOURCE src/main/resources/db/jwt-revocations.sql;
SOURCE src/main/resources/db/login-attempts.sql;
```

Para crear las entidades en una **base nueva y vacía**, configura la URL de la base que acabas de crear e inicia una vez con las tareas desactivadas:

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/letrasypapeles_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
APP_REPOSICION_AUTOMATICA_HABILITADA=false \
APP_RECORDATORIOS_VACUNACION_HABILITADOS=false \
APP_RECORDATORIOS_SEGUIMIENTOS_HABILITADOS=false \
SPRING_JPA_HIBERNATE_DDL_AUTO=update \
mvn spring-boot:run
```

Después detén y utiliza el arranque habitual con `none`. La creación automática genera los mapeos JPA; no sustituye una estrategia de migraciones versionadas para producción ni añade necesariamente los CHECK manuales descritos abajo.

### Migraciones incrementales de la EFT

Los siguientes scripts se aplicaron a la **base anterior existente**, con la aplicación detenida. Antes de ejecutar cualquiera, selecciona explícitamente la base de destino en MySQL con `USE nombre_de_tu_base;`; los scripts no seleccionan una base por sí mismos:

1. `ventas-por-sucursal.sql`
2. `recompensas-por-venta.sql`
3. `registros-vacunacion.sql`
4. `notificaciones-por-vacunacion.sql`
5. `resultados-laboratorio.sql`
6. `seguimientos-salud.sql`
7. `servicios-clinica.sql`

Antes de ejecutar un script, comprueba sus tablas, columnas y restricciones con `SHOW CREATE TABLE`. Son incrementales y **no deben repetirse ni ejecutarse después de que Hibernate haya creado las mismas columnas**. No usan Flyway ni se ejecutan automáticamente. MySQL confirma el DDL; no se deshace con `ROLLBACK`.

El esquema del equipo incluye claves únicas para inventario por sucursal, detalles por venta/producto, atención por cita/servicio y recompensas o avisos por su fuente automática.

## Seguridad y roles

| Operación | CLIENTE | VETERINARIO | ADMIN |
|---|---|---|---|
| Consultar catálogo de productos/servicios | Sí | Sí | Sí |
| Consultar historial por mascota | Solo mascotas propias | Sí | Sí |
| Registrar vacunas, resultados y seguimientos | No | Sí | Sí |
| Registrar servicios en una cita completada | No | Sí | Sí |
| Registrar ventas | A su nombre | Para usuarios | Para usuarios |
| Administrar sucursales, inventario, reposición y catálogo | No | No | Sí |
| Consultar reportes | No | No | Sí |
| Enviar avisos manuales | No | No | Sí |
| Leer avisos y consultar/canjear recompensas | Propios | Propios | Sí |

Las rutas individuales clínicas y de servicios realizados están reservadas al personal; el cliente utiliza los listados autorizados por mascota o cita. Una mascota o cita ajena/inexistente puede devolver 403 para CLIENTE y 404 para el personal.

El registro público asigna CLIENTE. Las cuentas VETERINARIO y ADMIN se preparan de forma controlada; no se permite elegir el rol mediante el registro público.

JWT incluye expiración, emisor, audiencia e identificador `jti`. Revocaciones y bloqueos de acceso utilizan almacenamiento compartido MySQL. CORS delimita orígenes con `APP_CORS_ALLOWED_ORIGINS`; CSP, Referrer-Policy y HSTS se configuran en seguridad. HSTS requiere HTTPS para ser efectivo.

El filtro vuelve a consultar la cuenta en cada solicitud. Si se elimina después de emitir el JWT, responde `401 Unauthorized` con JSON uniforme, aunque el token no haya vencido. `JwtUsuarioEliminadoTest` comprueba acceso antes de eliminar y rechazo posterior con el mismo token para CLIENTE, VETERINARIO y ADMIN, usando H2 y seguridad real.

No se afirma que estos controles acrediten por sí solos el cumplimiento legal integral. Producción requiere revisar, entre otros aspectos, HTTPS, acceso, retención, consentimiento, respaldos y tratamiento de datos.

## Contratos principales y transacciones

### Venta por sucursal

`POST /api/ventas`, con `Content-Type: application/json`:

```json
{
  "usuarioId": 3,
  "sucursalId": 1,
  "detalles": [
    {"productoId": 1, "cantidad": 2}
  ]
}
```

Los identificadores son ilustrativos: deben existir en la base. Ya no se utiliza el formato anterior de lista de IDs con `usuarioId` en query. El servidor calcula precios y total. Venta, detalles, descuento de inventario y puntos comparten una transacción.

El catálogo de productos no recibe ni publica `stock`. La columna antigua se conserva para historial; las existencias vigentes se consultan en `/api/sucursales/{sucursalId}/inventario`. El reporte `/api/productos/stock-bajo?cantidad=10` identifica productos con alguna sucursal bajo ese valor; no muestra un saldo global.

### Servicio realizado

`POST /api/servicios-realizados`:

```json
{"citaId": 1, "servicioId": 1}
```

Requiere cita Completada, fecha no futura y servicio activo. Copia precio y titular; rechaza repetir cita/servicio. La atención y sus puntos se guardan en la misma transacción. `fechaAtencion` procede de la cita; `fechaRegistro` indica cuándo se registró.

### Puntos y avisos

Regla de diseño del proyecto: un punto por cada $1000 completos, máximo 10000 por operación. Se utiliza el importe histórico. Menos de $1000 no genera recompensa. Repetir la asignación de una misma operación conserva la recompensa existente y su saldo, incluso después de un canje.

Las recompensas automáticas no se eliminan por la API; pueden canjearse. Los recordatorios automáticos tampoco se eliminan; pueden marcarse como leídos. Se conserva su relación única para evitar regenerarlos.

Repetir el POST de una venta puede crear otra compra; no existe una clave de idempotencia de solicitudes. No se debe reenviar una compra para actualizar la pantalla.

## Recordatorios y reposición automática

Las tres tareas están habilitadas por defecto, esperan 60000 ms al iniciar y se ejecutan con demora de 60000 ms entre revisiones:

- `APP_REPOSICION_AUTOMATICA_HABILITADA`: pedidos cuando stock está bajo el umbral y existe configuración.
- `APP_RECORDATORIOS_VACUNACION_HABILITADOS`: próximas dosis.
- `APP_RECORDATORIOS_SEGUIMIENTOS_HABILITADOS`: controles y desparasitaciones.

La anticipación se configura con `APP_RECORDATORIOS_VACUNACION_DIAS` y `APP_RECORDATORIOS_SEGUIMIENTOS_DIAS`, por defecto 7. Se incluyen hoy y el último día de la ventana. No se avisa sobre fechas ya vencidas.

Las pruebas del perfil `test` desactivan las tareas. Las pruebas unitarias de coordinación no esperan los intervalos reales. La generación real se comprobó por registros de ejecución y consultas MySQL.

## Reportes

Todos requieren ADMIN y fechas `desde`/`hasta` inclusivas, formato `AAAA-MM-DD`.

| Endpoint GET | Contenido |
|---|---|
| `/api/reportes/productos-mas-vendidos` | Unidades, ventas distintas y subtotales por producto |
| `/api/reportes/tendencias-compras` | Ventas, unidades e importe por día; solo días con compras |
| `/api/reportes/servicios-mas-demandados` | Prestaciones, citas distintas e importes por servicio |

Los reportes de productos y tendencias permiten `sucursalId` opcional. El reporte de servicios es general porque las citas no almacenan sucursal. Usa la fecha de atención: un servicio registrado en diciembre sobre una cita de noviembre aparece en noviembre. Las ventas antiguas sin detalles no se incluyen en los reportes de cantidades.

## OpenAPI, Swagger y HATEOAS

En Swagger, utiliza Authorize y pega el JWT sin prefijo. En Postman, selecciona Authorization → Bearer Token. Solicita `Accept: application/hal+json` en rutas HAL. Los usuarios y la autenticación mantienen JSON convencional.

Los enlaces se construyen a partir de rutas reales. Cada destino vuelve a comprobar permisos. Los listados vacíos conservan `self` y pueden omitir `_embedded`; responden 200. Creaciones responden 201 con `Location`. Las operaciones sin contenido responden 204. La eliminación de registros automáticos protegidos responde 400.

La especificación de la raíz se genera desde el contexto real de Spring con H2 y sin tareas automáticas:

```bash
env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=OpenApiContractTest,OpenApiEftContractTest \
    -Dpetsalud.exportar-openapi=true test
```

Con la aplicación en ejecución también puedes exportar el documento servido:

```bash
curl --fail --silent --show-error http://localhost:8080/v3/api-docs -o openapi.json
```

Importa el archivo en Postman y utiliza tokens propios de tu entorno. No guardes tokens en archivos versionados. Las colecciones de semanas anteriores son antecedentes y pueden tener contratos desactualizados.

### Ejemplos y formato de canje

Los ejemplos fijos de los controladores son ilustrativos. Para publicarlos con otra dirección y desplazar las fechas de los escenarios, configura `APP_OPENAPI_EJEMPLO_BASE_URL` (por ejemplo `https://api.ejemplo.cl`) y `APP_OPENAPI_EJEMPLO_FECHA` (formato `AAAA-MM-DD`). Esto modifica la documentación generada, no los datos almacenados ni los enlaces reales. `APP_OPENAPI_EJEMPLO_INSTANTE` configura la fecha y hora ilustrativa de los ejemplos de error.

El patrón de nombres se publica como rangos UTF-16 compatibles con ECMAScript, generados a partir de las letras Unicode reconocidas por el JDK. El servidor sigue validando con `@Pattern`; la versión Unicode publicada depende del JDK utilizado al generar el contrato.

Para descubrir el método y el cuerpo del canje, consulta `GET /api/recompensas/{id}` con `Accept: application/prs.hal-forms+json`. Con saldo positivo, `_templates` describe `canjearPuntos`, su destino POST y el campo `puntos`. `application/hal+json` sigue disponible y los permisos se verifican en cada operación.

## Claim de rol y contrato OpenAPI

El JWT incluye `rol` (`CLIENTE`, `VETERINARIO` o `ADMIN`), obtenido de la cuenta
cargada por el servidor. El registro público fuerza `CLIENTE`; el body no permite
asignarse privilegios. En cada solicitud se comprueba el token y se carga la cuenta
actual en MySQL. Un cambio de contraseña o de rol invalida el token anterior.
Los JWT emitidos antes de incorporar este claim requieren iniciar sesión otra vez.

La especificación incluye descripciones de parámetros, errores de usuarios y
esquemas HAL de todos los módulos. Los ejemplos son artificiales y no contienen
contraseñas ni tokens utilizables. Los tipos de respuesta se vinculan con su ruta
y método HTTP; los nombres de métodos Java repetidos no mezclan los esquemas.

## Colección para el video EFT

En `postman/PetSalud_EFT_Video.postman_collection.json` hay solicitudes listas
para la demostración. Importa también el entorno de credenciales vacío del mismo
directorio. Los tres logins guardan automáticamente el JWT de cada rol; las
solicitudes posteriores utilizan el token correspondiente.

El perfil `demo` permite emitir JWT nuevos de una hora para ADMIN, VETERINARIO y
CLIENTE. Se activa con `mvn spring-boot:run -Dspring-boot.run.profiles=demo`.
El modo habitual conserva 15 minutos. Los tokens anteriores no se prolongan.

Consulta [postman/README.md](postman/README.md) para configurar credenciales
locales, revisar los IDs y conocer las operaciones que modifican datos de prueba.
La colección de Semana 3 se conserva como antecedente; no es la colección EFT.

## Pruebas y cobertura

### Suite habitual, sin MySQL

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO mvn clean verify
```

La suite incluye pruebas unitarias con Mockito, HTTP con MockMvc, persistencia H2 y carga del contexto. Los totales varían al ampliar las pruebas: usa el resumen final de tu ejecución para el informe.

Reportes generados en `verify`:

- `target/site/jacoco-eft/index.html`: todos los controladores y servicios.
- `target/site/jacoco-eft-global/index.html`: alcance global instrumentado.
- Los informes de semanas 4–6 se conservan como antecedentes.

El check del 80 % que conserva el pom corresponde al alcance histórico de ocho clases de Semana 6, no a todo el proyecto. La pauta EFT no fija un porcentaje numérico. No presentes el porcentaje del reporte seleccionado como cobertura global.

### Resultado verificado el 15 de diciembre de 2026

| Verificación | Resultado |
|---|---|
| Suite habitual | 1171 pruebas; 0 fallos, 0 errores y 0 omitidas |
| Integración MySQL de ventas | 3 pruebas aprobadas, ejecución separada |
| Integración MySQL de atenciones | 2 pruebas aprobadas, ejecución separada |
| Integración MySQL de citas concurrentes | 2 pruebas aprobadas, ejecución separada |
| Integración MySQL de intentos de acceso | 5 pruebas aprobadas, ejecución separada |
| Instalación con MySQL aislado | 1 prueba aprobada, ejecución separada |
| Todos los controladores y servicios | 96,79 % de líneas; 91,16 % de ramas |
| Alcance global | 93,41 % de líneas; 80,29 % de ramas |

La revisión final retiró la creación antigua de ventas con stock general y sus 19 casos unitarios. La venta vigente utiliza inventario por sucursal, detalles y puntos. La validación de períodos de los reportes se comparte en `PeriodoReporte`. El código Java y el pom tienen formato uniforme; `.editorconfig` fija las reglas de edición.

Los porcentajes provienen de la suite habitual en H2, Mockito y MockMvc; no incluyen las integraciones MySQL ejecutadas por separado. Todos los comandos terminaron en BUILD SUCCESS. Los informes HTML se regeneran localmente y no se versionan.

### Integración con MySQL real

Las clases terminadas en `IT` se ejecutan explícitamente y no forman parte de `mvn test`. Utilizan exclusivamente una base desechable **`petsalud_it_feedback_s6`**, cuyo esquema se recrea. Nunca apuntan a `letrasypapeles_db`.

Prepara una vez la base y los permisos con una cuenta administradora:

```sql
CREATE DATABASE petsalud_it_feedback_s6;
GRANT ALL PRIVILEGES ON petsalud_it_feedback_s6.* TO 'petsalud_app'@'localhost';
```

En zsh, configura la contraseña sin escribirla en el historial:

```bash
export MYSQL_IT_URL='jdbc:mysql://localhost:3306/petsalud_it_feedback_s6?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
export MYSQL_IT_USER='petsalud_app'
read -rs 'MYSQL_IT_PASSWORD?Contraseña MySQL de pruebas: '
echo
export MYSQL_IT_PASSWORD

env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=VentaSucursalMysqlIT test

env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=ServicioRealizadoMysqlIT test

env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=CitaConcurrenciaMysqlIT test

env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=LoginIntentosMysqlIT test

env -u SPRING_DATASOURCE_URL -u SPRING_JPA_HIBERNATE_DDL_AUTO \
    mvn -Dtest=InstalacionMysqlIT test

unset MYSQL_IT_PASSWORD
```

Ejecuta las cinco clases por separado:

- VentaSucursalMysqlIT: confirma la venta y comprueba rollback ante
  fallos al guardar la venta o sus puntos.
- ServicioRealizadoMysqlIT: confirma la atención y comprueba rollback
  cuando falla la asignación de puntos.
- CitaConcurrenciaMysqlIT: comprueba dos reservas competidoras y una
  reserva frente a la reactivación de una cita cancelada. En ambos
  escenarios queda una sola cita activa para el veterinario y horario.
- LoginIntentosMysqlIT: comprueba el conteo persistente hasta cinco fallos,
  el rechazo 429 posterior incluso con contraseña correcta, el vencimiento
  del bloqueo, la limpieza del contador y su alcance por cuenta e IP.
- InstalacionMysqlIT: recrea las tablas de seguridad en la base aislada y comprueba que los scripts y las entidades permitan iniciar el contexto.

Las pruebas de citas utilizan transacciones e hilos separados con
solapamiento controlado. No constituyen una prueba de carga ni demuestran
concurrencia en ventas o atenciones.

Los errores SQL provocados por restricciones temporales en las pruebas
de rollback son intencionales. El resultado final debe ser BUILD SUCCESS.

La integración vigente de ventas es VentaSucursalMysqlIT. Se retiró VentaMysqlIT junto con la creación antigua que descontaba stock general; el flujo actual usa inventario por sucursal.

## Actualización de expedientes clínicos

PUT /api/expedientes/{id} permite a VETERINARIO y ADMIN actualizar
descripción, diagnóstico y tratamiento. Los tres campos son obligatorios,
admiten hasta 1000 caracteres y utilizan el patrón de texto del proyecto.

La actualización conserva el identificador, la fecha original, la mascota
y el veterinario asignado. Devuelve 200 con enlaces HAL; CLIENTE recibe 403.
Un expediente inexistente devuelve 404.

La validación se comprueba tanto en la capa web como en el servicio.
La persistencia se verificó mediante PUT seguido de GET.

## Entrega y límites

La entrega requiere PDF según la plantilla AVA, evidencias seleccionadas, justificación de decisiones, responsables por etapa y cronograma. También un video con participación de todo el equipo, funcionamiento, pruebas, seguridad, documentación y conclusiones. El repositorio debe ser público y contener la presentación solicitada.

La arquitectura monolítica está autorizada por el profesor. Quedan como límites técnicos: reintentos de compra sin clave de idempotencia, atenciones sin sucursal y generación de recordatorios solo dentro de su ventana.

## Presentación
El video de presentación se encuentra dentro de la carpeta videos (`./videos`), con el nombre `presentacion_petsalud.mp4`.
