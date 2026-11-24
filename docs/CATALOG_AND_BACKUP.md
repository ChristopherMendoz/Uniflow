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

### Carga inicial
- Leer manifiesto y archivos al primer arranque.
- Validar versión, referencias y contenido.
- Insertar mediante operación idempotente.
- No duplicar registros si la inicialización se repite.
- No sobrescribir personalizaciones del usuario.
- Registrar versión de catálogo instalada.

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

Estructura sugerida:

```text
uniflow_backup.zip
├── manifest.json
├── database/
│   └── uniflow.db
├── attachments/
└── metadata/
    └── backup_info.json
```

`manifest.json` debe contener:
- formato de backup;
- versión de la app;
- versión del esquema Room;
- fecha de creación;
- identificador aleatorio de instalación/origen;
- lista de archivos;
- tamaños y hashes;
- indicador de cifrado y parámetros necesarios para restaurar.

## 5. Consistencia del backup SQLite

No copiar simplemente el archivo principal mientras la base está abierta y escribiendo.

La implementación debe usar un procedimiento consistente:
- coordinar escrituras y transacciones;
- ejecutar checkpoint WAL cuando corresponda;
- utilizar una API o estrategia de backup SQLite segura;
- incluir adjuntos referenciados;
- validar que el archivo resultante pueda abrirse;
- reanudar operaciones normalmente.

## 6. Restauración

1. Seleccionar archivo.
2. Validar ZIP y límites de tamaño/expansión.
3. Validar manifiesto, hashes y formato.
4. Comprobar versión de esquema y compatibilidad.
5. Mostrar resumen del contenido y advertencia sobre reemplazo/combinar.
6. Crear respaldo temporal de la base actual.
7. Restaurar en ubicación temporal.
8. Ejecutar migraciones necesarias y validar integridad.
9. Sustituir base actual de forma controlada.
10. Recuperar la copia anterior si la operación falla.

No destruir los datos actuales antes de comprobar que el respaldo es válido.

## 7. Cifrado

El cifrado portable puede ser opcional:
- cifrado autenticado, por ejemplo AES-GCM;
- derivación de clave desde contraseña mediante función adecuada y sal aleatoria;
- almacenar parámetros de derivación en el manifiesto;
- nunca guardar la contraseña en el backup;
- no depender exclusivamente de Android Keystore para un backup que debe restaurarse en otro teléfono.

Advertir que olvidar la contraseña puede impedir recuperar el backup.

## 8. Backup no es sincronización

- Exportar/importar no mantiene dos teléfonos sincronizados.
- No resolver conflictos de cambios concurrentes en UniFlow 0.1.
- No afirmar que la información se replica automáticamente.
- Una futura sincronización requeriría identidad, backend, protocolo de conflictos, seguridad y costos operativos; se evaluará por separado.
- Advertir que desinstalar la app puede borrar sus datos privados; el backup manual debe ser accesible desde Ajustes y recordarse al usuario.
