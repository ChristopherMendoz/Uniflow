# UniFlow — Offline Catalog, Contributions and Backup

**Versión:** 0.1

## 1. Catálogo offline

La aplicación debe incluir un catálogo inicial en `assets`, por ejemplo:

```text
app/src/main/assets/catalog/
├── catalog_manifest.json
├── countries/
│   └── nicaragua.json
├── universities/
│   └── ...
└── curricula/
    └── ...
```

El formato de los archivos debe tener versión explícita y validación de esquema.

**Dónde viven los datos.** El repositorio solo contiene el catálogo vacío: `app/src/catalog-default/catalog/catalog_manifest.json`, sin archivos.

Los pensums que se distribuyen con la app viven en **`catalog-local/`**, en la raíz del proyecto. Esa carpeta está **ignorada por git** y nunca se publica con el código.

- Al compilar, Gradle usa `catalog-local/assets/` como carpeta de `assets` si existe `catalog-local/assets/catalog/catalog_manifest.json`; si no, usa el catálogo vacío. El resto de `catalog-local/` no entra en el APK.
- Los APK que publica el mantenedor llevan los pensums. Quien compile solo el código obtiene la app con el catálogo vacío.
- Hay que guardar una copia de `catalog-local/` aparte, porque no está en el repositorio.
- Estructura:

```text
catalog-local/
├── assets/catalog/          # se incluye en el APK como assets/catalog/
│   ├── catalog_manifest.json
│   └── <universidad>.json
└── fuente/                  # transcripción y generador; no va en el APK
```

### Carga inicial
- Leer manifiesto y archivos al primer arranque.
- Validar versión, referencias y contenido.
- Insertar mediante operación idempotente.
- No duplicar registros si la inicialización se repite.
- No sobrescribir personalizaciones del usuario.
- Registrar versión de catálogo instalada.

### 1.1 Formato implementado (esquema 1, issue #21)

La fuente ejecutable es `data/catalog/CatalogFormat.kt`; la validación está en `CatalogValidator` y la carga en `CatalogInstaller`.

**`catalog_manifest.json`:**

```json
{ "schemaVersion": 1, "catalogVersion": "2026.11.0", "publishedAt": "2026-11-24", "files": ["nicaragua/uni.json"] }
```

**Cada archivo** (`schemaVersion: 1`) puede contener `countries`, `universities`, `faculties`, `academicPrograms` y `curricula`.
- Cada pensum (`curricula`) lleva `versions`.
- Cada versión lleva:
  - `periods`: `id`, `name`, `sequence` y `type`;
  - `subjects`: `id`, `name`, `code?`, `periodId?`, `order` y `electiveOptions?` (una optativa u otra asignatura de elegir: dos o más opciones distintas; el estudiante indica cuál eligió al registrar el intento, #155). Sin créditos: UniFlow no los maneja; una clave `credits` hace inválido el archivo. **Las optativas se modelan como una asignatura por hueco con `electiveOptions`**, no como una asignatura por opción; si cada opción tiene requisitos propios, el hueco lleva alternativas (OR) de requisitos, una por opción, y `requirements[].electiveOptionOf` indica a qué opción pertenece cada alternativa (misma longitud que `options`; `null` = vale para toda la asignatura). Con eso la app avisa, sin bloquear, al elegir una opción cuyo requisito no se cumple (#156). Un catálogo posterior rellena las opciones faltantes de asignaturas ya instaladas, sin cambiar las existentes;
  - `requirements`: `subjectId`, más `options`, que es una lista de alternativas (OR), cada una con condiciones (AND) `{ subjectId, kind }`.
- Las claves de tipo y estado son las mismas que guarda la base: `semester`, `passed`, `taken`, `concurrent`, `verified`…
- Ver un ejemplo completo en las pruebas (`CatalogFixtures`).

**Reglas:**
- **IDs:** estables y únicos en todo el catálogo (p. ej. `xx-univ-prog-2020`). Una asignatura con el mismo `id` en varias versiones es la misma asignatura y debe conservar su nombre. Dentro de una versión, la asignatura se identifica como `<versión>/<asignatura>`.
- **Solo datos verificados:** universidades, carreras y pensums deben tener `sourceStatus: "verified"` y una fuente (`source`: `title`, `url?`, `retrievedAt`). Lo que no esté verificado no se publica en el catálogo incluido.
- **Validación completa antes de escribir:**
  - versión de esquema soportada;
  - claves desconocidas rechazadas;
  - IDs únicos y referencias existentes y coherentes (la facultad pertenece a la universidad);
  - fechas ISO 8601;
  - tipos válidos;
  - requisitos sin ciclos (mismo validador que la app, #16).
  - Si hay un solo problema, **no se escribe nada**.
- **Carga:** una sola transacción con `INSERT OR IGNORE`.
  - Las filas existentes, del catálogo o personales, nunca se sobrescriben.
  - Repetir la carga no duplica nada.
  - La versión instalada se registra en `catalog_revision` con un SHA-256 del contenido; si la versión ya está instalada, no se vuelve a cargar.
- **Inmutabilidad:** las entradas del catálogo no se modifican al publicar una versión nueva. Los cambios se publican como entradas nuevas, p. ej. una nueva versión de pensum (DATABASE_SCHEMA §7.1).
- **Arranque:** la carga se ejecuta en segundo plano al abrir la app y no bloquea el onboarding. Si el catálogo es inválido, solo se registra en el log el número de problemas, nunca su contenido.

**Estado actual:** el manifiesto del repositorio no lista archivos. Los pensums verificados se añaden en `catalog-local/` (ver arriba), no en el repositorio.

**Planes nuevos de una misma carrera:** los planes se actualizan con el tiempo. Cada plan nuevo se añade como **otra versión** del mismo pensum (`curricula[].versions`), con períodos con IDs propios. Las asignaturas que no cambian reutilizan su `id` (y su nombre); las nuevas reciben IDs nuevos. Los planes anteriores se conservan para quien los cursa.

**Añadir datos:**
1. Crear el JSON en `catalog-local/assets/catalog/` con su fuente y `sourceStatus: "verified"` (revisado contra el documento oficial).
2. Añadirlo a `files` del manifiesto local.
3. Subir `catalogVersion`: una versión ya instalada no se vuelve a cargar.
4. Validarlo con `CatalogValidator`. `CatalogInstallerTest` comprueba que el catálogo vacío del repositorio sea válido.

### 1.2 Elegir un pensum del catálogo (#22)

- **Dónde:** en el plan de un programa sin pensum, «Elegir del catálogo» aparece solo si el catálogo instalado tiene datos (al menos un país). Si no, se ofrecen crear un pensum personal o importarlo.
- **Pasos:** país, universidad, facultad, carrera y versión.
  - Cada paso tiene búsqueda, sin distinguir tildes ni mayúsculas.
  - «Todas las facultades» va primero, porque una carrera puede no tener facultad. Si la universidad no tiene facultades, el paso se salta.
  - Atrás vuelve al paso anterior y, desde el primero, al plan.
  - La selección sobrevive a la recreación del proceso.
  - «No encuentro mi pensum» vuelve al plan, donde se puede crear uno personal o importarlo.
- **Versiones:** solo las vigentes; las retiradas no se ofrecen para nuevas adopciones. Se ordenan por pensum y, dentro de cada uno, la más reciente primero.
- **Adopción:** pide confirmación y usa el caso de uso de asociación (`AdoptCatalogVersionUseCase`, que solo acepta versiones del catálogo). Se crea la asociación personal y el catálogo no cambia; el pensum del catálogo se ve en el plan pero no se edita.
- **Catálogo incluido:** hoy el manifiesto no trae archivos, así que la opción no aparece hasta que se publiquen pensums.

## 2. Actualizaciones opcionales

Puede utilizarse un repositorio público o GitHub Pages para alojar manifiestos y JSON versionados. Esto es una fuente de distribución de datos, no una base de datos transaccional ni un backend de usuarios.

El manifiesto debe incluir:
- `catalogVersion`
- `publishedAt`
- `minimumAppVersion`
- lista de archivos
- hash SHA-256 por archivo
- versión de esquema
- referencias y dependencias entre archivos

Proceso:
1. Comprobar conexión y versión.
2. Descargar manifiesto.
3. Validar compatibilidad.
4. Descargar solo archivos necesarios.
5. Verificar hash.
6. Parsear y validar antes de aplicar.
7. Aplicar actualización de forma transaccional.
8. Conservar datos personales y versiones previamente adoptadas.

La app debe seguir funcionando si el servidor no responde, el repositorio se elimina o el usuario nunca actualiza.

No prometer disponibilidad o ancho de banda ilimitados. Revisar condiciones y límites del proveedor al implementar.

## 3. Contribuciones

Un estudiante puede exportar una propuesta de:
- nueva universidad;
- nueva carrera;
- nuevo pensum;
- corrección de datos;
- nueva versión curricular.

La propuesta debe incluir procedencia, fecha, versión de esquema y, cuando exista, fuente documental. No incluir datos personales innecesarios.

Flujo inicial de bajo costo:
1. Exportar paquete JSON.
2. Usuario lo comparte manualmente o abre un proceso de contribución.
3. Validación automática de formato, IDs, duplicados y relaciones.
4. Revisión humana.
5. Publicación de nueva versión verificada.

Una contribución no se marca como oficial solo porque la haya enviado un usuario.

## 4. Backup local

El backup debe poder exportarse mediante Storage Access Framework a la ubicación elegida por el usuario. El usuario puede seleccionar almacenamiento local, tarjeta SD o un proveedor de archivos/cloud que Android exponga; UniFlow no necesita integrar cada servicio.

Se accede desde **Ajustes → Respaldo**, que también recuerda que desinstalar la app o borrar sus datos elimina la información, y muestra la fecha del último respaldo.

### 4.1 Formato implementado (formato 1, issues #51–#53)

Archivo ZIP, nombre sugerido `uniflow-respaldo-AAAA-MM-DD.zip`:

```text
uniflow-respaldo-2026-11-25.zip
├── manifest.json            # primera entrada
├── database/
│   └── uniflow.db           # copia consistente, sin -wal ni -shm (journal_mode=DELETE)
└── metadata/
    └── preferences.json     # {"activeProgramId": "..."}; solo referencias, nada académico
```

Todavía no hay adjuntos: `attachments/` se añadirá con un formato nuevo cuando existan.

`manifest.json`:

```json
{
  "format": "uniflow-backup",
  "formatVersion": 1,
  "createdAt": "2026-11-25T20:15:00Z",
  "app": { "versionName": "0.0.1", "versionCode": 1 },
  "schemaVersion": 15,
  "installationId": "uuid aleatorio de esta instalación",
  "encryption": { "type": "none" },
  "files": [
    { "path": "database/uniflow.db", "size": 123456, "sha256": "hex" },
    { "path": "metadata/preferences.json", "size": 42, "sha256": "hex" }
  ]
}
```

Reglas:
- `formatVersion` cambia solo si cambia la estructura del ZIP o del manifiesto. Un lector rechaza formatos más nuevos que el suyo y admite los anteriores.
- `schemaVersion` es la versión Room de la base incluida, igual a su `PRAGMA user_version`.
- `installationId` se genera una vez por instalación y solo identifica el origen; no contiene datos personales.
- Campos desconocidos se ignoran, para que versiones posteriores puedan añadir información.
- `encryption.type` es `none` o, si el respaldo está protegido con contraseña, `aes-256-gcm` con sus parámetros (§7, #54). El formato sigue siendo el 1: una versión anterior de la app rechaza un respaldo cifrado con un aviso, sin tocar los datos.
- **Cifrado opcional:** por defecto el respaldo no se cifra, y la app advierte que el archivo contiene los datos académicos y debe guardarse en un lugar de confianza. Al exportar se puede proteger con una contraseña (§7).

## 5. Consistencia del backup SQLite

No copiar simplemente el archivo principal mientras la base está abierta y escribiendo.

Procedimiento implementado (válido desde minSdk 26, sin `VACUUM INTO`, que exige SQLite 3.27):
1. `PRAGMA wal_checkpoint(TRUNCATE)`, sin garantías, para reducir el WAL.
2. Dentro de una transacción Room (bloqueo de escritura, `BEGIN IMMEDIATE`), copiar `uniflow.db` y, si existe, `uniflow.db-wal`. Con el bloqueo tomado nadie escribe ni hace checkpoint, así que ambos archivos forman un estado consistente; los lectores siguen funcionando.
3. Abrir la copia (fuera de la base activa), pasarla a `journal_mode=DELETE` para integrar el WAL, y comprobar `PRAGMA integrity_check` = `ok` y `user_version`.
4. Calcular tamaños y SHA-256, escribir el ZIP en el destino elegido y **volver a leerlo** desde ahí para validar estructura y hashes.

Las copias temporales viven en la caché privada y se borran al terminar.

## 6. Restauración

**Reemplaza todo** (decisión del usuario, 2026-11-25): no se combinan datos.

1. Seleccionar archivo (SAF).
2. Copiarlo a la caché privada y validar el ZIP con límites: archivo ≤ 100 MB, ≤ 20 entradas, ≤ 300 MB descomprimidos en total, manifiesto y preferencias ≤ 64 KB, sin rutas absolutas ni `..` y sin entradas repetidas. Los tamaños se cuentan al leer, sin confiar en las cabeceras.
3. Validar manifiesto, formato, cifrado, tamaños y hashes.
4. Comprobar la versión de esquema: se rechaza una más nueva que la de la app («actualiza UniFlow»).
5. Preparar la base en `databases/uniflow_pending.db`: `integrity_check`, tabla de Room presente, `user_version` igual al manifiesto. Abrirla con Room y **todas las migraciones** (un respaldo de un esquema anterior se actualiza aquí), comprobar `PRAGMA foreign_key_check` y dejarla en `journal_mode=DELETE`.
6. Mostrar un resumen (fecha, versión de la app, programas, períodos e intentos) y advertir que reemplaza todos los datos actuales.
7. Al confirmar: guardar el programa activo del respaldo, marcar la restauración como pendiente (`files/restore/pending.json`) y **reiniciar la app**.
8. Al arrancar, **antes de abrir Room**, aplicar la restauración pendiente:
   - mover la base actual (`uniflow.db`, `-wal`, `-shm`) a `files/restore/incoming/`;
   - renombrar `uniflow_pending.db` a `uniflow.db` (mismo sistema de archivos, renombrado atómico);
   - comprobar `quick_check` y `user_version`;
   - si todo va bien, la base anterior pasa a `files/restore/previous/`; si algo falla, se devuelve a su sitio y la app informa de que los datos siguen igual.

   Cada paso es idempotente: si el proceso muere a medias, el siguiente arranque lo retoma.
9. **Volver atrás:** mientras exista `files/restore/previous/`, Ajustes ofrece volver a los datos anteriores a la última restauración, con el mismo procedimiento.

Los recordatorios (#41) no viajan en el respaldo como trabajos del sistema. Tras restaurar, el arranque los vuelve a programar a partir de la base restaurada.

No destruir los datos actuales antes de comprobar que el respaldo es válido. Un archivo corrupto, ajeno o de una versión más nueva se rechaza sin tocar nada.

## 7. Cifrado

Opcional, implementado en #54 (`data/backup/BackupCrypto.kt`). Solo con la plataforma (`javax.crypto`), sin Android Keystore, para que el respaldo se restaure en otro teléfono con la contraseña.

- **Clave:** PBKDF2-HMAC-SHA256 de la contraseña, con una sal aleatoria de 16 bytes nueva en cada respaldo y 600 000 iteraciones; 256 bits. Al leer se aceptan entre 100 000 y 5 000 000 iteraciones; fuera de ese rango, el archivo se considera dañado.
- **Archivos:** cada archivo del ZIP (la base y las preferencias) va cifrado con AES-256-GCM en bloques de 1 MiB, sin cargarlo entero en memoria.
  - El archivo cifrado empieza con 8 bytes aleatorios. El nonce de cada bloque es esos 8 bytes más su número.
  - Los datos asociados de cada bloque son la ruta del archivo, su número y si es el último. Así no se puede cambiar un bloque de archivo, reordenarlo ni recortar el final.
  - El manifiesto no se cifra: lleva los parámetros para descifrar. Los `sha256` y tamaños de `files` son los del contenido descifrado.
- **Manifiesto:**

  ```json
  "encryption": {
    "type": "aes-256-gcm", "kdf": "pbkdf2-hmac-sha256", "iterations": 600000,
    "salt": "base64", "check": "base64"
  }
  ```

  `check` es una frase fija cifrada con la clave. Si no se descifra, la contraseña es incorrecta (`WRONG_PASSWORD`) y no el archivo dañado (`CORRUPT`). La contraseña nunca se guarda.
- **Pantalla:**
  - Al exportar, «Proteger con contraseña» pide la contraseña dos veces, con al menos 8 caracteres. Advierte que, si se olvida, el respaldo no se puede recuperar, porque UniFlow no la guarda.
  - Al restaurar un respaldo cifrado, se pide la contraseña. Si es incorrecta, se vuelve a pedir y los datos actuales no cambian.
  - La contraseña solo vive en memoria y se borra al terminar.
- **Verificación:** como sin cifrar, el archivo exportado se vuelve a leer y descifrar completo antes de dar el respaldo por bueno.

## 8. Backup no es sincronización

- Exportar/importar no mantiene dos teléfonos sincronizados.
- No resolver conflictos de cambios concurrentes en UniFlow 0.1.
- No afirmar que la información se replica automáticamente.
- Una futura sincronización requeriría identidad, backend, protocolo de conflictos, seguridad y costos operativos; se evaluará por separado.
- Advertir que desinstalar la app puede borrar sus datos privados; el backup manual debe ser accesible desde Ajustes y recordarse al usuario.
