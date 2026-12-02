# Guía de usuario de UniFlow

UniFlow te ayuda a llevar tu carrera universitaria en el teléfono: tu pensum, las asignaturas que has cursado, qué puedes inscribir, tu planificación, tu horario y tus tareas.

**Funciona sin cuenta y sin internet.** Tus datos se guardan solo en tu teléfono.

---

## 1. Instalar y actualizar

1. Descarga el APK de la última versión en la sección **Releases** del repositorio en GitHub.
2. Ábrelo en el teléfono. Si Android lo pide, permite instalar apps de esa fuente.
3. Para actualizar, instala el APK nuevo encima del anterior: tus datos se conservan.

**Si vienes de una versión alfa anterior a la primera release firmada** (hasta `0.1.0-alpha.2`), Android no deja actualizar encima, porque esas versiones se firmaron con otra llave. Haz esto:
1. Abre la versión vieja y exporta un respaldo (Más → Ajustes y respaldo → **Exportar respaldo**).
2. Desinstala UniFlow.
3. Instala la versión nueva.
4. Restaura el respaldo (Ajustes y respaldo → **Restaurar un respaldo**).

## 2. Primeros pasos

1. **Tu perfil.** Al abrir la app por primera vez escribes tu nombre. Es solo local: no se crea ninguna cuenta.
2. **Tu programa.** Añade la carrera o programa que cursas, con su modalidad y turno. Si estudias más de uno, añádelos todos: cada programa lleva su propio seguimiento, y eliges cuál es el **actual** desde el inicio o desde Más → **Mis programas**.
3. **Tu pensum.** En la pestaña **Pensum** tienes tres formas de cargar el plan de estudios:
   - **Elegir del catálogo:** si tu universidad y carrera están en el catálogo incluido en la app, la eliges por país, universidad, facultad, carrera y versión del plan. En cada versión puedes pulsar **Revisar** para ver, solo en lectura, sus períodos, asignaturas y requisitos sin guardar nada, o **Usar este pensum** para asociarlo a tu programa. Las optativas del plan aparecen como una asignatura por semestre; al registrar su intento eliges cuál cursaste y queda guardado en su historial. Si la opción tiene un requisito que aún no cumples, la app te avisa qué falta, pero te deja guardarla igualmente.
   - **Importar un documento:** PDF, Word (DOCX) o una imagen (JPG, PNG o WebP) de tu pensum o malla curricular. La app lee el documento **en el teléfono** (con OCR si es una imagen o un escaneo) y te muestra lo que entendió. **Siempre revisas y confirmas** antes de que se use: puedes corregir nombres, códigos, períodos y requisitos.
   - **Crearlo a mano:** añades los períodos (semestres, cuatrimestres…) y las asignaturas una por una.

## 3. Tu avance

- **Inicio** muestra tu programa actual, tu porcentaje de avance (asignaturas aprobadas sobre el total del plan) y accesos rápidos.
- En **Pensum**, toca una asignatura para ver su detalle, sus requisitos y su **historial de intentos**.
- **Registrar un intento:** indica el período en que la cursaste y el resultado: **Aprobada**, **Reprobada**, **Retirada**, **Exonerada** o **En curso**. Los intentos anteriores nunca se borran: si repites una asignatura, se añade un intento nuevo.
- **Convalidación:** si la aprobaste en otra institución, regístrala como convalidada; cuenta como aprobada sin crear un intento.
- **Equivalencias:** si cambias de versión del plan, una asignatura aprobada en la versión anterior puede contar para su equivalente en la nueva.

UniFlow mide el avance **por asignaturas**. No maneja calificaciones ni créditos.

## 4. Requisitos y «¿Qué puedo cursar?»

Cada asignatura puede tener requisitos de tres tipos:
- **Aprobada** (prerrequisito): debes haber aprobado la otra antes.
- **Cursada** (correquisito): debes haberla cursado antes, aunque la hayas reprobado. Un retiro o un intento en curso no cuentan.
- **A la vez:** deben cursarse en el mismo período. Puede ser que ya la hayas cursado antes o que la inscribas junto con la otra.

**¿Qué puedo cursar?** (en el inicio o en Más) clasifica todas las asignaturas de tu plan en **Disponibles**, **Bloqueadas**, **En curso** y **Aprobadas**. En las bloqueadas te dice exactamente **qué te falta**.

## 5. Períodos, planificación y horario

- **Períodos académicos:** son los semestres reales en que cursas (por ejemplo «2027 – I Semestre»), distintos de los semestres del plan. Cada uno está **Planificado**, **En curso** o **Cerrado**. Si le pones fechas, verás cuánto avanzó el período.
- **Planificación:** elige qué asignaturas llevarás en tus períodos futuros.
  - Solo puedes añadir las que cumplen sus requisitos, contando como aprobado lo que planificaste antes.
  - Si configuras una **carga máxima** por período, te avisa cuando la superas.
  - Con ella, la app **estima cuándo terminarías** la carrera. Es una estimación orientativa, no una fecha oficial.
- **Horario:** registra tus clases y actividades de cada período (día, hora, aula, docente y grupo).
  - Lo ves por día o por semana.
  - Te avisa si dos bloques se solapan.
  - En el período en curso, marca la clase **En curso** y la **Próxima**.

## 6. Tareas, exámenes y recordatorios

- En **Tareas y exámenes** anotas entregas con fecha, prioridad y asignatura, y tus exámenes con fecha, hora y lugar.
- Puedes pedir un **recordatorio** (a la hora, una hora antes, un día antes o una semana antes). Para eso, UniFlow te pide permiso de notificaciones; si lo niegas, la app funciona igual pero sin avisos.
- En la pantalla bloqueada el aviso solo dice «Tienes un recordatorio de UniFlow», salvo que Android esté configurado para mostrar todo el contenido.

## 7. Respaldo: protege tus datos

> **Importante:** tus datos se guardan solo en este teléfono. **Si desinstalas UniFlow, borras sus datos o pierdes el teléfono sin un respaldo, los pierdes.**

- **Exportar respaldo** (Más → Ajustes y respaldo): crea un archivo `.zip` con todos tus datos y lo guardas donde quieras (Descargas, Drive, tu computadora…).
  - Puedes **protegerlo con una contraseña**: queda cifrado y solo se abre con ella. Si la olvidas, no hay forma de recuperarlo.
  - Sin contraseña, el archivo contiene tus datos académicos legibles: guárdalo en un lugar de confianza.
- **Restaurar un respaldo** reemplaza todos los datos de la app por los del archivo. Antes se guarda una copia de los datos actuales, así que puedes **volver atrás** si te equivocaste.
- **Un respaldo no es una sincronización:** exportar en un teléfono e importar en otro copia los datos en ese momento, pero los dos teléfonos no se mantienen sincronizados.

Haz un respaldo de vez en cuando, y siempre antes de cambiar de teléfono o de desinstalar.

## 8. Privacidad

- **Sin cuenta, sin internet:** UniFlow no tiene permiso de internet. No envía tus datos a ningún servidor, no tiene publicidad ni analítica.
- **Documentos importados:** se leen en el teléfono y no se envían a ningún lado. La app no guarda una copia del archivo. Solo guarda su nombre, su tipo y lo que interpretó, para que puedas revisarlo; si cancelas la importación, eso también se borra.
- **Permisos:** solo notificaciones, para los recordatorios. Los archivos se abren y guardan con el selector de Android, sin permisos de almacenamiento.
- **Tus datos solo salen del teléfono** en los respaldos que tú exportas.

## 9. Ajustes y más

- **Apariencia:** tema claro, oscuro o el del sistema.
- **Acerca de** (Más → Acerca de):
  - versión instalada, creador, código fuente y tecnologías;
  - licencias de las librerías incluidas;
  - un enlace para **reportar un problema** o sugerir mejoras en GitHub.
