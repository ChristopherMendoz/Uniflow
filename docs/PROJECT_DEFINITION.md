# UniFlow — Documento de definición del proyecto

**Producto:** UniFlow  
**Tipo:** Aplicación Android nativa de gestión de trayectoria académica  
**Estado:** Definición del producto  
**Versión:** 1.0  
**Fecha:** noviembre de 2026  
**Naturaleza:** Proyecto independiente, local-first y orientado al estudiante universitario

---

## 1. Resumen ejecutivo

UniFlow es una aplicación Android diseñada para ayudar a estudiantes universitarios a organizar, comprender y planificar su trayectoria académica desde un solo lugar. No pretende ser únicamente un gestor de tareas o calendario: su propósito principal es representar la estructura académica de cada carrera, registrar el avance real del estudiante y facilitar la planificación de los períodos futuros.

Una persona podrá administrar varias carreras o programas académicos de forma independiente. Cada programa podrá utilizar un plan de estudios oficial disponible en el catálogo o un plan personalizado creado por el propio estudiante. La aplicación conservará la estructura original del plan, el historial de intentos de cada asignatura y la diferencia entre lo que el estudiante ha cursado, lo que está cursando y lo que planea cursar.

UniFlow será **local-first**: los datos personales y académicos tendrán como fuente de verdad una base de datos local en el dispositivo. Las funciones esenciales no dependerán de una cuenta, un servidor, una conexión a Internet ni un servicio de inteligencia artificial. El estudiante podrá importar planes de estudio desde documentos, revisar la información extraída antes de confirmarla y realizar copias de seguridad para proteger sus datos.

El desarrollo priorizará la integridad del historial académico, la privacidad, la facilidad de uso, la mantenibilidad y una experiencia visual clara. Las funciones se implementarán por etapas, evitando introducir servicios externos o complejidad que no aporte valor real al producto.

## 2. Visión y objetivos

### 2.1 Visión

Convertir UniFlow en una herramienta confiable para que cada estudiante pueda entender su situación académica actual, organizar sus responsabilidades y tomar decisiones informadas sobre su recorrido universitario.

### 2.2 Objetivo general

Desarrollar una aplicación Android que permita gestionar de manera integral y local la trayectoria académica de uno o varios programas universitarios, desde la incorporación del plan de estudios hasta el seguimiento del progreso y la planificación de la graduación.

### 2.3 Objetivos específicos

1. Representar planes de estudio oficiales y personalizados con sus asignaturas, períodos y relaciones académicas.
2. Registrar el avance académico sin perder los intentos anteriores de una asignatura.
3. Permitir planificar períodos futuros y evaluar cargas académicas posibles.
4. Facilitar la importación de planes de estudio desde PDF, DOCX e imágenes, con revisión humana obligatoria.
5. Organizar horarios, tareas, exámenes y recordatorios relacionados con la actividad académica.
6. Ofrecer estadísticas comprensibles sobre avance, asignaturas pendientes y trayectoria.
7. Proteger los datos personales mediante almacenamiento local y mecanismos de exportación y restauración.
8. Mantener una arquitectura que permita ampliar el producto sin convertir la nube o la IA en dependencias obligatorias.

### 2.4 Resultados esperados

- Un estudiante puede crear y administrar más de un programa académico.
- Puede incorporar un plan oficial o construir uno personalizado.
- Puede registrar asignaturas aprobadas, reprobadas, retiradas y en curso conservando su historial.
- Puede consultar su avance y planificar períodos posteriores.
- Puede importar un documento y corregir los datos detectados antes de guardarlos.
- Puede realizar una copia de seguridad y restaurar sus datos sin depender de una cuenta.

Las metas cuantitativas de adopción, retención y rendimiento se definirán cuando exista una versión funcional y datos reales de uso. No se establecen cifras arbitrarias en esta etapa.

## 3. Problema que resuelve

La información académica de un estudiante suele estar distribuida entre documentos institucionales, hojas de cálculo, calendarios, plataformas universitarias y anotaciones personales. Esto dificulta responder preguntas cotidianas como:

- ¿Qué asignaturas he aprobado y cuáles he intentado más de una vez?
- ¿Qué materias puedo cursar en el próximo período?
- ¿Qué requisitos previos debo cumplir?
- ¿Cuántas asignaturas llevo aprobadas y cuántas me faltan?
- ¿Qué carga académica tendría si inscribo determinadas asignaturas?
- ¿Cuánto me falta para completar mi plan de estudios?
- ¿Qué tareas y evaluaciones tengo próximas?

Las aplicaciones genéricas de tareas y calendarios no representan adecuadamente la estructura de un plan universitario ni las relaciones entre asignaturas. UniFlow busca cubrir esa diferencia mediante un modelo académico explícito y herramientas de organización conectadas a ese modelo.

## 4. Público objetivo

| Segmento | Necesidades principales |
| --- | --- |
| Estudiantes universitarios | Registrar avance, conocer pendientes y organizar períodos académicos |
| Estudiantes de varias carreras o programas | Mantener planes e historiales independientes |
| Estudiantes con planes personalizados o cambios curriculares | Adaptar la estructura académica sin alterar el catálogo original |
| Estudiantes que reciben planes en documentos | Importar información y corregirla antes de utilizarla |

El producto se diseña inicialmente para uso individual. No se presupone que una universidad administre cuentas, publique calificaciones ni sincronice información institucional con UniFlow.

## 5. Propuesta de valor

**Para el estudiante:** una representación clara y organizada de su trayectoria académica, con información sobre su progreso, sus intentos, sus requisitos y sus próximos pasos.

**Diferenciador:** UniFlow conecta el plan de estudios con el historial real del estudiante y con su planificación futura. No trata las asignaturas como simples tareas: conserva su posición curricular, sus requisitos y todos sus intentos.

**Principios del producto:**

- **Control del estudiante:** la información personal permanece bajo su control.
- **Integridad histórica:** los intentos anteriores no se sobrescriben al actualizar el estado de una asignatura.
- **Flexibilidad curricular:** un plan puede ser oficial o personalizado.
- **Claridad:** los estados académicos deben ser comprensibles y no depender únicamente del color.
- **Transparencia:** las estimaciones y simulaciones deben mostrar los supuestos utilizados.
- **Revisión humana:** los datos extraídos automáticamente no se consideran correctos hasta que el estudiante los confirme.
- **Independencia:** las funciones esenciales no requieren servicios remotos.

## 6. Alcance del producto

### 6.1 Dentro del alcance

- Perfil local del estudiante, sin registro obligatorio.
- Gestión de varios programas académicos independientes.
- Catálogo local de universidades, programas y planes de estudio cuando exista información disponible.
- Creación y edición de planes personalizados.
- Importación de planes desde PDF, DOCX e imágenes.
- Revisión y confirmación de datos importados.
- Gestión de asignaturas, períodos curriculares y requisitos.
- Registro de historial e intentos académicos.
- Planificación de períodos académicos futuros.
- Simulación de carga académica y estimación de finalización.
- Gestión de horarios, tareas, exámenes y recordatorios.
- Panel de resumen y estadísticas académicas.
- Copias de seguridad, exportación e importación de datos.
- Preferencias de interfaz y accesibilidad.
- Catálogo distribuido como contenido versionado, sin convertirlo en una base de datos remota transaccional.

### 6.2 Fuera del alcance inicial

- Sistema institucional de matrícula o inscripción oficial.
- Consulta automática de calificaciones desde los sistemas de las universidades.
- Registro de calificaciones, escalas de notas y cálculo de promedios.
- Créditos académicos: no se registran ni se calculan.
- Sustituir plataformas educativas institucionales.
- Cuentas obligatorias, autenticación centralizada o perfiles públicos.
- Backend obligatorio, base de datos en la nube o sincronización multiusuario.
- Red social, comunidad o mensajería entre estudiantes.
- Pagos, suscripciones o monetización como requisito para utilizar las funciones esenciales.
- Inteligencia artificial remota obligatoria.
- Garantizar que una estimación de graduación sea una fecha oficial de la universidad.

Estas capacidades podrán evaluarse en el futuro, pero no deben condicionar el diseño ni retrasar el núcleo local de la aplicación.

## 7. Módulos del sistema

### 7.1 Perfil y programas académicos

El estudiante dispondrá de un perfil local y podrá registrar varios programas académicos. Cada programa tendrá su propia configuración, plan adoptado, historial, períodos reales, planificación y estadísticas.

Funciones principales:

- Crear, editar, archivar y seleccionar programas.
- Identificar universidad, facultad, carrera, modalidad y otros datos descriptivos cuando estén disponibles.
- Seleccionar un plan del catálogo o crear uno personalizado.
- Mantener aislados los datos académicos de cada programa.
- Cambiar el programa activo sin mezclar sus asignaturas ni registros.

La modalidad de estudio y la estructura de períodos académicos son conceptos independientes. Por ejemplo, una carrera puede ser sabatina y organizarse por semestres; otra puede ser virtual y organizarse por trimestres.

### 7.2 Planes de estudio y catálogo

Un plan de estudios representa la estructura curricular de un programa. Puede provenir de un catálogo oficial o ser creado por el estudiante.

Debe contemplar:

- Nombre y versión del plan.
- Universidad, facultad y programa al que pertenece, cuando aplique.
- Períodos curriculares originales.
- Asignaturas, códigos y descripciones.
- Prerrequisitos y correquisitos.
- Equivalencias y observaciones, cuando estén documentadas.
- Fuente y procedencia de la información.
- Estado de verificación y advertencias sobre datos incompletos.

El catálogo distribuido con la aplicación será contenido versionado. Una actualización del catálogo no debe modificar silenciosamente el plan personal que un estudiante ya adoptó. Las modificaciones personales deben permanecer separadas de la definición compartida.

Las contribuciones al catálogo podrán exportarse para revisión. Una propuesta de un usuario no se considerará oficial ni verificada automáticamente.

### 7.3 Importación de planes de estudio

El usuario podrá incorporar documentos en formatos compatibles, inicialmente PDF, DOCX e imágenes.

Flujo esperado:

1. Seleccionar un documento mediante el selector de archivos del sistema.
2. Analizar el archivo y extraer texto o aplicar OCR cuando corresponda.
3. Identificar posibles asignaturas, códigos, períodos y requisitos.
4. Presentar los resultados en una pantalla de revisión.
5. Mostrar campos incompletos, ambigüedades y niveles de confianza cuando sea posible.
6. Permitir corregir, agregar o descartar elementos.
7. Validar relaciones y consistencia.
8. Confirmar la importación y crear el plan local.

La extracción automática nunca debe crear o modificar un plan definitivo sin confirmación explícita. Debe conservarse la posibilidad de revisar el documento original mientras se corrigen los resultados.

La implementación técnica concreta de cada formato dependerá de la compatibilidad, licencias, tamaño y disponibilidad de bibliotecas Android. Para OCR se evaluará un modelo integrado que permita funcionar sin conexión desde el primer uso.

### 7.4 Seguimiento del progreso académico

El módulo académico mostrará el estado de las asignaturas de cada programa.

Debe distinguir entre:

- Estado consolidado de la asignatura dentro del programa.
- Cada intento o inscripción real de esa asignatura.
- Una asignatura que se está cursando actualmente.
- Una asignatura que solo está planificada para un período futuro.

Un intento académico conserva, cuando se conoce, el período real, resultado y observaciones. No guarda calificaciones: el estudiante registra directamente si aprobó, reprobó o se retiró. Reprobar y volver a cursar una asignatura crea un nuevo intento; no reemplaza el anterior.

La posición original de una asignatura en el plan curricular tampoco cambia porque el estudiante la curse en un período posterior.

### 7.5 Requisitos, prerrequisitos y equivalencias

El sistema representará los requisitos académicos como relaciones estructuradas, no como texto libre sin interpretación.

Debe poder expresar condiciones AND/OR. Por ejemplo, una asignatura puede requerir aprobar dos materias específicas, o aprobar una entre varias alternativas.

La evaluación de elegibilidad debe considerar el historial académico y las reglas del plan adoptado. No se registran excepciones (decisión del 2026-11-25, #34): prerrequisitos y correquisitos siempre deben cumplirse. Al planificar, se supone aprobado lo planificado en períodos anteriores.

No se debe asumir que una asignatura está habilitada solo porque aparece antes en una lista o porque pertenece a un período anterior.

### 7.6 Períodos académicos y planificación

UniFlow diferenciará el período original del plan curricular del período real en el que el estudiante cursa asignaturas.

El estudiante podrá:

- Crear períodos académicos reales con fechas y estructura configurable.
- Planificar asignaturas para períodos futuros.
- Mover asignaturas entre períodos planificados.
- Revisar requisitos antes de planificar.
- Simular distintas cargas académicas.
- Identificar conflictos o asignaturas no elegibles.
- Comparar escenarios sin modificar el historial real.

Las estructuras de períodos podrán ser semestres, trimestres, cuatrimestres, años, bloques u otras estructuras configurables. La modalidad (diurna, sabatina, dominical, nocturna, virtual, híbrida o personalizada) no debe confundirse con esa estructura.

### 7.7 Simulación y estimación de graduación

La aplicación podrá calcular escenarios de avance utilizando datos conocidos y supuestos explícitos.

Las estimaciones podrán considerar:

- Asignaturas pendientes.
- Prerrequisitos y correquisitos.
- Estructura y duración de períodos.
- Carga máxima configurada por el estudiante.
- Disponibilidad estimada de asignaturas, solo cuando el usuario la proporcione.

Los resultados son proyecciones orientativas, no compromisos ni fechas oficiales. La interfaz debe explicar qué datos y supuestos produjeron cada estimación. No se deben inventar ofertas académicas ni asumir que una asignatura se imparte en todos los períodos.

### 7.8 Horarios

El estudiante podrá construir un horario semanal asociado a su programa y período académico.

Funciones previstas:

- Crear, editar y eliminar bloques.
- Definir asignatura, día, hora de inicio y finalización, aula o ubicación y notas.
- Detectar solapamientos.
- Diferenciar clases y otros compromisos si el diseño lo requiere.
- Consultar el horario de forma clara en pantallas móviles.

Los conflictos deben señalarse sin eliminar automáticamente los bloques involucrados.

### 7.9 Tareas, exámenes y recordatorios

El módulo permitirá organizar actividades relacionadas con el estudio:

- Tareas y trabajos.
- Exámenes y evaluaciones.
- Fechas límite.
- Prioridad, estado y notas.
- Asociación opcional a una asignatura y período.
- Recordatorios locales.

Las notificaciones deberán respetar permisos y restricciones del sistema operativo. La aplicación no debe prometer una precisión de alarma que Android no garantice bajo las condiciones de ahorro de batería y permisos del dispositivo.

### 7.10 Panel principal y estadísticas

El panel principal ofrecerá un resumen del programa activo y accesos a las tareas más relevantes.

Puede incluir:

- Progreso general del plan.
- Asignaturas aprobadas, pendientes y en curso.
- Próximas clases, tareas y exámenes.
- Resumen del período actual.
- Alertas de requisitos o conflictos.
- Accesos rápidos a la planificación.

Las estadísticas deben derivarse de registros reales y explicar su criterio de cálculo. Una asignatura con varios intentos no debe contarse como varias asignaturas distintas en el progreso curricular.

### 7.11 Copias de seguridad y portabilidad

La protección de datos es parte del producto desde las primeras versiones.

Se contempla:

- Exportación local mediante Storage Access Framework.
- Archivo de respaldo con manifiesto, versión de esquema, hashes y datos necesarios.
- Inclusión de archivos adjuntos cuando corresponda.
- Validación de integridad antes de restaurar.
- Restauración que no destruya los datos actuales si el respaldo está corrupto o incompleto.
- Posibilidad de incorporar cifrado portable con contraseña.
- Manejo consistente de SQLite y WAL al generar copias.

La aplicación debe explicar que desinstalarla puede eliminar los datos privados almacenados localmente y recomendar realizar copias de seguridad periódicas.

### 7.12 Preferencias y accesibilidad

El usuario podrá configurar preferencias de interfaz, como tema claro, oscuro o del sistema, y otras opciones que se definan durante el diseño.

La interfaz deberá mantener jerarquía visual, contraste adecuado, tipografía legible, objetivos táctiles suficientes, soporte para escalado de texto y compatibilidad con tecnologías de asistencia.

## 8. Requerimientos funcionales

### 8.1 Perfil y programas

- **RF-01:** Crear y mantener un perfil local sin cuenta obligatoria.
- **RF-02:** Crear, editar, archivar y seleccionar múltiples programas académicos.
- **RF-03:** Mantener separados los datos de cada programa.
- **RF-04:** Asociar a cada programa un plan oficial del catálogo o uno personalizado.
- **RF-05:** Distinguir modalidad de estudio y estructura de períodos.

### 8.2 Planes y asignaturas

- **RF-06:** Crear y editar planes de estudio.
- **RF-07:** Registrar períodos curriculares y su orden original.
- **RF-08:** Registrar asignaturas, códigos y descripciones.
- **RF-09:** Representar prerrequisitos, correquisitos y equivalencias.
- **RF-10:** Mantener procedencia, versión y estado de verificación de los datos del catálogo.
- **RF-11:** Evitar que actualizaciones del catálogo sobrescriban modificaciones personales sin consentimiento.

### 8.3 Importación

- **RF-12:** Seleccionar documentos desde el almacenamiento del dispositivo mediante SAF.
- **RF-13:** Extraer información de los formatos soportados.
- **RF-14:** Mostrar una revisión editable antes de confirmar.
- **RF-15:** Señalar campos incompletos, relaciones dudosas y advertencias.
- **RF-16:** Validar consistencia antes de incorporar el plan.
- **RF-17:** Conservar la referencia al documento fuente durante el proceso de revisión cuando sea posible.

### 8.4 Historial y progreso

- **RF-18:** Registrar intentos académicos individuales.
- **RF-19:** Conservar intentos reprobados, aprobados, retirados y otros resultados definidos.
- **RF-20:** Separar el estado consolidado de una asignatura de su historial de intentos.
- **RF-21:** Asociar cada intento con el período académico real cuando se conozca.
- **RF-22:** Calcular el progreso por asignaturas sin duplicarlas por sus intentos.

### 8.5 Planificación

- **RF-23:** Crear períodos académicos reales y períodos futuros planificados.
- **RF-24:** Planificar asignaturas sin registrarlas como cursadas.
- **RF-25:** Evaluar requisitos académicos al planificar.
- **RF-26:** Simular cargas y escenarios sin alterar el historial.
- **RF-27:** Presentar estimaciones con sus supuestos y limitaciones.

### 8.6 Organización

- **RF-28:** Crear y gestionar bloques de horario.
- **RF-29:** Detectar solapamientos de horario.
- **RF-30:** Crear tareas y exámenes asociados opcionalmente a asignaturas.
- **RF-31:** Gestionar fechas límite, estados y recordatorios locales.

### 8.7 Panel y datos

- **RF-32:** Mostrar un resumen del programa activo.
- **RF-33:** Consultar estadísticas derivadas del historial real.
- **RF-34:** Exportar y restaurar copias de seguridad.
- **RF-35:** Validar la integridad del respaldo antes de restaurarlo.
- **RF-36:** Configurar preferencias de interfaz y accesibilidad.

## 9. Requerimientos no funcionales

- **RNF-01 — Local-first:** las funciones esenciales deben operar sin conexión y sin cuenta.
- **RNF-02 — Privacidad:** los datos académicos personales se almacenan localmente; cualquier futura transmisión remota requerirá consentimiento explícito y finalidad clara.
- **RNF-03 — Integridad:** las operaciones que afectan varias entidades relacionadas deben ejecutarse de forma transaccional.
- **RNF-04 — Persistencia:** los datos deben sobrevivir al cierre y reinicio de la aplicación.
- **RNF-05 — Rendimiento:** las consultas y pantallas habituales deben responder con fluidez en dispositivos Android modestos.
- **RNF-06 — Compatibilidad:** la versión mínima de Android y las versiones objetivo se definirán según las dependencias y el soporte vigente del proyecto.
- **RNF-07 — Accesibilidad:** contraste, escalado de texto, etiquetas semánticas, navegación accesible y objetivos táctiles adecuados.
- **RNF-08 — Usabilidad:** los flujos académicos complejos deben dividirse en pasos comprensibles y ofrecer estados vacíos, carga y error claros.
- **RNF-09 — Mantenibilidad:** arquitectura por responsabilidades, convenciones documentadas y pruebas automatizadas.
- **RNF-10 — Evolución de datos:** toda modificación del esquema local debe contar con migraciones compatibles y probadas.
- **RNF-11 — Respaldo:** exportación y restauración deben proteger contra pérdida o corrupción de datos.
- **RNF-12 — Transparencia:** los cálculos y estimaciones deben mostrar su origen y no presentar inferencias como datos oficiales.

## 10. Arquitectura tecnológica

### 10.1 Plataforma y stack previsto

| Componente | Tecnología prevista | Responsabilidad |
| --- | --- | --- |
| Aplicación | Android nativo con Kotlin | Plataforma principal |
| Interfaz | Jetpack Compose y Material 3 | UI declarativa y componentes |
| Arquitectura de presentación | MVVM, UDF y StateFlow | Estado y flujo de eventos |
| Persistencia principal | Room sobre SQLite | Fuente de verdad local |
| Preferencias | DataStore | Configuración simple |
| Procesos diferidos | WorkManager | Trabajos que deban persistir y ejecutarse posteriormente |
| Navegación | Navigation Compose | Navegación entre pantallas |
| Inyección de dependencias | Hilt, si el tamaño del proyecto lo justifica | Construcción y ciclo de vida de dependencias |
| Imágenes | Coil, cuando sea necesario | Carga y presentación de imágenes |
| Importación de archivos | Storage Access Framework | Acceso controlado a documentos |
| PDF | Android PdfRenderer y extractor compatible | Visualización y extracción según el formato |
| OCR | ML Kit Text Recognition, evaluando modelo integrado | Reconocimiento de texto en imágenes |
| Pruebas | JUnit y herramientas AndroidX | Pruebas de dominio, persistencia y UI |
| Catálogo | JSON versionado dentro de assets y distribución pública opcional | Datos compartidos de planes |
| Control de versiones | Git y GitHub | Historial, colaboración y distribución |

La selección final de versiones debe basarse en el Gradle Wrapper, Android Gradle Plugin, Kotlin, SDK y dependencias reales del repositorio. No se deben actualizar herramientas o introducir librerías sin comprobar compatibilidad y necesidad.

### 10.2 Arquitectura de la aplicación

Se utilizará una separación por responsabilidades inspirada en Clean Architecture y MVVM:

- **Presentación:** pantallas Compose, componentes, navegación y ViewModels.
- **Dominio:** modelos, reglas académicas, casos de uso y validaciones.
- **Datos:** entidades Room, DAO, repositorios, importadores y fuentes del catálogo.

La organización inicial puede mantenerse en un único módulo Android con paquetes bien delimitados. La división en módulos Gradle se realizará cuando exista una razón técnica clara, no como complejidad anticipada.

### 10.3 Fuente de verdad y almacenamiento

Room/SQLite será la fuente de verdad de los datos personales y académicos. DataStore se reservará para preferencias sencillas que no requieran relaciones ni consultas complejas.

El catálogo compartido será una fuente de referencia, no el almacenamiento de la trayectoria personal. Los datos del estudiante y sus adaptaciones curriculares no deben escribirse de vuelta en el catálogo global.

### 10.4 Seguridad y privacidad

- Mantener los datos privados dentro del almacenamiento interno de la aplicación.
- No solicitar permisos amplios de almacenamiento cuando SAF resuelva el caso.
- No registrar información académica personal en logs de producción.
- No incluir claves privadas de proveedores dentro del APK.
- No transmitir documentos o datos académicos a servicios de IA sin consentimiento explícito.
- Si se incorpora cifrado de respaldos, protegerlo mediante una contraseña o mecanismo bajo control del usuario.
- Tratar la restauración como una operación sensible y validarla antes de reemplazar datos.

### 10.5 Importación y procesamiento documental

La importación se implementará como un flujo desacoplado de la interfaz:

1. Adquisición del archivo.
2. Detección de formato y validación.
3. Extracción de texto.
4. OCR cuando corresponda.
5. Interpretación de estructuras académicas.
6. Normalización y validación.
7. Revisión humana.
8. Persistencia transaccional.

Cada etapa debe poder informar errores sin perder el documento fuente. La aplicación no debe asumir que una tabla, columna o encabezado fue interpretado correctamente.

### 10.6 Catálogo y colaboración

El catálogo podrá mantenerse en un repositorio público versionado y distribuirse como archivos de datos. GitHub será un medio de distribución y revisión, no una base de datos transaccional ni una promesa de disponibilidad ilimitada.

Las contribuciones podrán exportarse como archivos estructurados y proponerse mediante un flujo de revisión. La validación automática puede comprobar esquema, identificadores, referencias, duplicados y ciclos en requisitos; la revisión humana seguirá siendo necesaria para confirmar que un plan representa correctamente una fuente institucional.

### 10.7 Copias de seguridad

El respaldo debe incluir una versión de formato, manifiesto, hashes y los datos necesarios para reconstruir la información del usuario. Las operaciones de copia deben considerar las transacciones activas y el modo WAL de SQLite para obtener una copia consistente.

La restauración debe validar estructura, versión, integridad y archivos antes de reemplazar el estado actual. Ante un fallo, los datos existentes deben permanecer intactos.

## 11. Modelo de datos conceptual

El modelo detallado se define en `DATABASE_SCHEMA.md`. A nivel conceptual, se distinguen las siguientes entidades y responsabilidades:

| Entidad | Responsabilidad |
| --- | --- |
| `StudentProfile` | Perfil local del estudiante |
| `StudentProgram` | Instancia de carrera o programa gestionada por el estudiante |
| `University` | Institución académica del catálogo |
| `Faculty` | Facultad, cuando exista |
| `AcademicProgram` | Definición compartida de un programa |
| `Curriculum` / `CurriculumVersion` | Plan de estudios y sus versiones |
| `CurriculumPeriod` | Período o ubicación original dentro del plan |
| `Subject` | Definición de una asignatura |
| `CurriculumSubject` | Relación entre asignatura y plan/período curricular |
| `StudentCurriculum` | Plan adoptado por un programa del estudiante |
| `AcademicPeriod` | Período real del calendario académico del estudiante |
| `AcademicRecord` | Estado consolidado de una asignatura dentro del programa |
| `CourseAttempt` | Cada intento real de cursar una asignatura |
| `PlannedCourse` | Asignatura incluida en una planificación futura |
| `CourseOffering` | Oferta o sección concreta, si el alcance lo requiere |
| `Schedule` / `ScheduleBlock` | Horario y sus bloques |
| `Task` | Tarea o actividad académica |
| `Exam` | Evaluación o examen |
| `Reminder` | Recordatorio local |
| `ImportedDocument` / `ImportJob` | Archivo y proceso de importación |
| `ImportReview` | Correcciones y confirmación del estudiante |
| `CatalogSource` / `CatalogRevision` | Procedencia y revisión del catálogo |

### 11.1 Reglas fundamentales del modelo

- Un estudiante puede tener varios programas independientes.
- Un programa del estudiante adopta una versión de un plan, que puede ser personalizada.
- La posición de una asignatura dentro del plan no cambia por cursarla en otro período.
- `AcademicPeriod` representa el calendario real; `CurriculumPeriod` representa la organización original del plan.
- `CourseAttempt` conserva cada intento; no se sobrescribe al actualizar el estado consolidado.
- `PlannedCourse` no representa una matrícula ni un intento real.
- Los prerrequisitos deben admitir grupos AND/OR y validarse para evitar referencias inválidas o ciclos.
- Las claves foráneas, restricciones, índices y reglas de borrado deben proteger la integridad.
- Las migraciones de Room deben preservar los datos existentes; no se permite usar migraciones destructivas en datos de usuario.

## 12. Fases del proyecto

Las fases establecen una secuencia de entrega. No son fechas comprometidas; cada etapa se cerrará cuando sus criterios de aceptación estén satisfechos.

### Fase 1 — Fundación de la aplicación

- Configurar proyecto Android, Kotlin y Compose.
- Definir tema y sistema de diseño inicial.
- Establecer navegación y estructura de paquetes.
- Implementar persistencia local con Room.
- Implementar preferencias con DataStore.
- Crear perfil local.
- Crear, listar, editar y seleccionar programas académicos.
- Verificar persistencia y separación de programas.

### Fase 2 — Modelo académico y planes de estudio

- Implementar universidades, programas, planes y versiones.
- Implementar períodos curriculares y asignaturas.
- Implementar prerrequisitos, correquisitos y equivalencias.
- Crear planes personalizados.
- Incorporar el primer catálogo local cuando existan fuentes verificadas.
- Añadir pruebas de integridad del modelo.

### Fase 3 — Historial y progreso

- Implementar períodos académicos reales.
- Registrar intentos académicos.
- Diferenciar historial, estado consolidado y planificación.
- Calcular el progreso por asignaturas.
- Mostrar estados y pendientes.
- Probar casos de reprobación, repetición, retiro y aprobación.

### Fase 4 — Planificación académica

- Crear períodos futuros.
- Planificar asignaturas.
- Evaluar requisitos.
- Simular cargas y escenarios.
- Presentar estimaciones transparentes.
- Evitar que las simulaciones modifiquen registros reales.

### Fase 5 — Organización personal

- Implementar horarios semanales.
- Detectar conflictos.
- Añadir tareas y exámenes.
- Añadir recordatorios locales.
- Integrar próximos compromisos en el panel principal.

### Fase 6 — Importación de planes

- Implementar selección de documentos.
- Incorporar extracción de PDF y DOCX compatible.
- Incorporar OCR con modelo integrado, si la validación técnica lo permite.
- Construir revisión editable.
- Añadir validaciones, advertencias y confirmación.
- Probar documentos reales variados y casos de baja calidad.

### Fase 7 — Respaldo, calidad y preparación de publicación

- Implementar exportación y restauración.
- Validar integridad y compatibilidad de versiones.
- Probar migraciones y recuperación ante errores.
- Revisar accesibilidad, rendimiento y consumo de memoria.
- Preparar documentación de uso y privacidad.
- Ejecutar pruebas en dispositivos y versiones Android objetivo.

### Evolución posterior

Podrán evaluarse, sin comprometer el funcionamiento local:

- Actualizaciones más cómodas del catálogo.
- Sincronización opcional y cifrada entre dispositivos.
- Funciones colaborativas.
- Integraciones institucionales cuando existan APIs autorizadas.
- Asistencia inteligente opcional, local o remota, con consentimiento y límites claros.

## 13. Indicadores de calidad y éxito

Durante el desarrollo se medirán criterios funcionales y técnicos antes de definir metas comerciales:

- Porcentaje de operaciones académicas que conservan la integridad del historial.
- Correctitud del cálculo de progreso en casos de prueba.
- Correctitud de la evaluación de prerrequisitos AND/OR.
- Éxito de exportación y restauración en respaldos válidos.
- Ausencia de pérdida de datos en migraciones probadas.
- Tiempo de respuesta de pantallas y consultas habituales.
- Uso de memoria y estabilidad en dispositivos modestos.
- Porcentaje de importaciones que pueden revisarse y corregirse sin reiniciar el proceso.
- Accesibilidad de flujos principales.
- Comprensión del panel y de las estimaciones mediante pruebas con usuarios.

No se debe interpretar una extracción documental exitosa como garantía de exactitud: la tasa de corrección humana y los tipos de error también deben evaluarse.

## 14. Riesgos y mitigación

| Riesgo | Mitigación |
| --- | --- |
| Planes de estudio incompletos o incorrectos | Mostrar procedencia, advertencias y estado de verificación; permitir corrección |
| OCR o extracción imprecisa | Revisión humana obligatoria y pruebas con documentos variados |
| Pérdida de historial académico | Separar intentos y estado consolidado; transacciones y pruebas |
| Complejidad de prerrequisitos | Modelo AND/OR explícito y validación de ciclos |
| Cambios en planes oficiales | Versionar planes y no sobrescribir planes personales |
| Pérdida del dispositivo | Exportación y restauración desde las primeras etapas |
| Corrupción de respaldos | Manifiesto, hashes, validación previa y restauración segura |
| Dependencia de servicios externos | Mantener núcleo local y alternativas sin conexión |
| Rendimiento limitado en equipos modestos | Dependencias justificadas, consultas eficientes y pruebas de rendimiento |
| Crecimiento excesivo del alcance | Priorizar el núcleo académico y ejecutar fases con criterios de aceptación |
| Estimaciones malinterpretadas como oficiales | Mostrar supuestos y advertencias de forma explícita |

## 15. Decisiones pendientes y criterios de definición

Las siguientes decisiones deben cerrarse cuando exista información suficiente; no deben resolverse mediante suposiciones silenciosas:

1. ~~Versión mínima de Android y niveles de SDK objetivo.~~ **Resuelta (2026-11-24):** minSdk 26, targetSdk 36, compileSdk 37.2. Ver `ARCHITECTURE.md` §2.1.
2. ~~Paleta de marca definitiva y detalles de identidad visual.~~ **Resuelta (2026-11-29, #4):** identidad azul y violeta con verde para el progreso, Plus Jakarta Sans y tema claro y oscuro. Ver `DESIGN_SYSTEM.md` §3.5.
3. ~~Formato exacto y estructura de los archivos de catálogo.~~ **Resuelta (2026-11-24):** JSON versionado (esquema 1). Ver `CATALOG_AND_BACKUP.md` §1.1.
4. Fuentes institucionales verificadas para los primeros planes de estudio. *(Pendiente: el catálogo incluido no publica universidades ni pensums hasta contar con ellas.)*
5. ~~Bibliotecas concretas para extracción PDF y DOCX, verificando compatibilidad y licencias.~~ **Resuelta (2026-11-28, #43):** PdfiumAndroidKt para PDF y parser propio para DOCX. Ver `IMPORT_PIPELINE.md` §3.1.
6. ~~Estrategia final de OCR offline y tamaño del modelo integrado.~~ **Resuelta (2026-11-28, #43):** ML Kit con el modelo incluido (~10,6 MB por arquitectura) y sin permisos de red. Falta verificarlo en el dispositivo. Ver `IMPORT_PIPELINE.md` §4.
7. ~~Reglas de cálculo de promedio y créditos para universidades con criterios diferentes.~~ **Resuelta (2026-11-25):** UniFlow no registra notas ni calcula promedios; el progreso se mide por asignaturas aprobadas. Tampoco maneja créditos (2026-11-25, #28). Ver `PRODUCT_SPEC.md` §5.3 y §6.8.
8. Política de cifrado y recuperación de respaldos.
9. ~~Comportamiento exacto de notificaciones según versiones y permisos de Android.~~ **Resuelta (2026-11-28, #41):** WorkManager sin alarmas exactas, permiso `POST_NOTIFICATIONS` pedido al usarlo y tolerancia a que se niegue. Ver `ARCHITECTURE.md` §6.2.
10. Si `CourseOffering` forma parte del primer alcance o se pospone. *(`GradeComponent` queda descartado con la decisión 7.)*

Toda decisión que afecte el modelo de datos debe reflejarse también en `DATABASE_SCHEMA.md` y, cuando corresponda, en `ARCHITECTURE.md`.

## 16. Documentación relacionada

Este documento define el producto y su alcance. Los detalles especializados se mantienen en documentos separados:

| Documento | Propósito |
| --- | --- |
| `PRODUCT_SPEC.md` | Especificación funcional y reglas detalladas del producto |
| `ARCHITECTURE.md` | Arquitectura, capas, dependencias y flujo de datos |
| `DATABASE_SCHEMA.md` | Modelo relacional local, entidades, relaciones e índices |
| `IMPLEMENTATION_ROADMAP.md` | Orden de implementación y entregables |
| `IMPORT_PIPELINE.md` | Flujo técnico de importación y revisión documental |
| `CATALOG_AND_BACKUP.md` | Catálogo compartido, contribuciones, exportación y restauración |
| `DESIGN_SYSTEM.md` | Identidad visual, componentes, accesibilidad y patrones de UI |
| `GITHUB_WORKFLOW.md` | Issues, ramas, commits, PR y trabajo colaborativo |
| `PROJECT_WORKFLOW_AND_STATUS.md` | Forma de trabajo, estado del proyecto y continuidad entre sesiones |
| `AI_DEVELOPMENT_RULES.md` | Reglas para el uso de asistentes de programación |
| `CLAUDE.md` | Guía de entrada para Claude Code y reglas del repositorio |

En caso de contradicción, las reglas de dominio y las decisiones vigentes deben reconciliarse explícitamente. No se debe modificar silenciosamente un documento para ocultar una discrepancia.

## 17. Próximos pasos

1. Revisar y validar este documento como definición general del producto.
2. Compararlo con `PRODUCT_SPEC.md` para detectar duplicaciones o contradicciones.
3. Alinear `ARCHITECTURE.md`, `DATABASE_SCHEMA.md` y `IMPLEMENTATION_ROADMAP.md` con las decisiones confirmadas.
4. Incorporar `DESIGN_SYSTEM.md` y las guías de trabajo en la documentación del repositorio.
5. Preparar el repositorio Android y verificar el entorno real de compilación.
6. Ejecutar la primera fase con alcance limitado: base de aplicación, perfil local y múltiples programas.
7. Mantener las decisiones pendientes documentadas y resolverlas antes de que condicionen implementaciones posteriores.

---

**Principio rector:** UniFlow debe ayudar al estudiante a comprender y gestionar su trayectoria académica sin apropiarse de sus datos, sin perder su historial y sin depender de servicios externos para funcionar.
