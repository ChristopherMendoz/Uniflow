# UniFlow — Product Specification

**Versión:** 0.1  
**Estado:** Aprobado como línea base inicial  
**Plataforma:** Android  
**Idioma inicial:** Español  
**Modelo de operación:** Local-first / offline-first

## 1. Visión del producto

UniFlow es una aplicación Android para organizar y administrar la trayectoria académica de uno o varios programas universitarios desde un único lugar. No es solamente una lista de tareas: modela el pensum, el avance curricular, los períodos académicos reales, los intentos de cada asignatura, la planificación futura y las actividades relacionadas con el estudio.

Debe adaptarse a distintas universidades y estructuras académicas, sin asumir que todas utilizan semestres tradicionales ni que todos los estudiantes siguen el pensum en el orden previsto.

## 2. Objetivos

1. Permitir que el estudiante registre una o varias carreras.
2. Asociar a cada carrera un pensum oficial del catálogo o uno personalizado.
3. Importar documentos académicos y convertirlos en una estructura editable.
4. Representar el avance real, incluidos atrasos, reprobaciones, retiros y convalidaciones.
5. Ayudar a planificar períodos futuros respetando prerrequisitos y reglas configurables.
6. Organizar horarios, tareas, exámenes y recordatorios.
7. Ofrecer estadísticas útiles sobre progreso e intentos.
8. Mantener los datos privados y disponibles sin conexión.
9. Permitir respaldar y restaurar la información del usuario.
10. Crear una base preparada para futuras mejoras sin exigir infraestructura cloud.

## 3. Principios de producto

- **Autonomía:** no se exige crear una cuenta.
- **Propiedad local:** los datos personales residen en el dispositivo.
- **Flexibilidad académica:** no asumir una única estructura de períodos.
- **Trazabilidad:** conservar intentos e historial; no reducir la trayectoria a un único estado.
- **Transparencia:** mostrar datos desconocidos o inciertos como tales.
- **Control del estudiante:** el usuario revisa y confirma importaciones.
- **Separación:** los datos oficiales del catálogo no se mezclan con modificaciones personales.
- **Escalabilidad funcional:** múltiples carreras, pensums y contextos independientes.

## 4. Usuarios y escenarios principales

### 4.1 Estudiante que utiliza un pensum del catálogo
Selecciona país, universidad, facultad, carrera y versión del pensum. La aplicación crea una asociación personal con esa versión. Implementado en #22: desde el plan de un programa sin pensum, con búsqueda en cada paso y confirmación antes de adoptar (CATALOG_AND_BACKUP §1.2). Antes de decidir, puede **revisar** cualquier versión (#152): una vista de solo lectura con períodos, asignaturas y requisitos que no guarda nada ni crea asociación alguna; desde ella también puede usarla. Si el pensum no está, puede crear uno personal o importarlo.

### 4.2 Estudiante con pensum no disponible
Crea un programa personalizado o importa el documento de su universidad. Puede utilizarlo inmediatamente aunque nunca se publique en el catálogo.

### 4.3 Estudiante con materias atrasadas
Registra materias aprobadas, reprobadas, retiradas o pendientes. Puede planificar una materia en un período futuro sin alterar el período original en el que aparece en el pensum.

### 4.4 Estudiante con más de una carrera
Administra varios programas desde el mismo perfil. Cada programa mantiene su propio pensum, progreso, historial y planificación.

### 4.5 Estudiante sin conexión
Puede consultar y editar sus datos, gestionar materias, horarios y tareas, y realizar importaciones compatibles sin necesitar conexión.

## 5. Alcance funcional

### 5.1 Perfil y programas académicos
- Perfil local sin cuenta obligatoria.
- Crear, editar, archivar y cambiar entre programas.
- Eliminar un programa sin pensum (por ejemplo, creado por error), con confirmación. Uno con pensum o con otros datos (períodos, tareas, exámenes) no se elimina: se archiva.
- Asociar universidad, facultad, carrera y pensum cuando existan.
- Permitir programas completamente personalizados.
- Registrar modalidad de estudio como un atributo independiente de la estructura temporal.
- Modalidades sugeridas: diurna, sabatina, dominical, nocturna, virtual, híbrida y personalizada.
- La modalidad diurna puede indicar opcionalmente su horario: matutino, vespertino o ambos.

### 5.2 Estructura académica
- Admitir semestres, trimestres, cuatrimestres, años, bloques y períodos personalizados.
- Cada pensum define sus propios períodos curriculares.
- Las asignaturas pueden tener código, nombre, descripción, horas, área y ubicación curricular.
- Soportar prerrequisitos, correquisitos, equivalencias y notas aclaratorias.
- No asumir que todos los planes tienen códigos.
- UniFlow **no maneja créditos** (decidido el 2026-11-25): no se piden, no se muestran ni se calculan. El avance se mide por asignaturas.

### 5.3 Seguimiento académico
Estados mínimos:
- Pendiente.
- Planificada.
- Inscrita / en curso.
- Aprobada.
- Reprobada.
- Retirada.
- Convalidada / transferida.
- Exonerada, si la institución lo utiliza.

El sistema debe conservar cada intento real. Una reprobación anterior no desaparece cuando la asignatura se aprueba posteriormente.

UniFlow **no registra calificaciones ni calcula promedios**. Cada intento guarda solo su resultado (aprobada, reprobada, retirada, etc.), porque muchas universidades no publican la nota hasta el examen final o solo informan si se aprobó. El estudiante marca el resultado directamente; la app no lo deduce de una nota.

Reglas de los intentos (decididas el 2026-11-25):
- **Resultados de un intento:** en curso, aprobada, exonerada, reprobada o retirada. **Exonerada** (aprobar sin examen final) cuenta como aprobada.
- **Estado consolidado:** es el del último intento. Una asignatura sin intentos está pendiente.
- **Nuevo intento:** no se puede añadir mientras haya uno en curso (primero se registra su resultado) ni si la asignatura ya está aprobada o exonerada. Por eso, solo el último intento puede estar en curso, aprobado o exonerado; los anteriores son reprobados o retirados.
- **Una vez por período:** una asignatura no se cursa dos veces en el mismo período real.
- **Correcciones:** se puede editar el resultado, el período y las notas de cualquier intento, respetando lo anterior. Solo se puede eliminar el último, para no dejar huecos en la numeración.
- **Registro de varias a la vez:** desde el plan se pueden seleccionar varias asignaturas (o un período del plan completo) y registrar en todas el mismo resultado, con un período real opcional («Sin indicar» para asignaturas de años anteriores). Las ya aprobadas o exoneradas no se pueden seleccionar. Las que tienen un intento en curso, o ya un intento en el período elegido, se omiten y se informa cuáles. Cada asignatura sigue las mismas reglas que un registro individual.
- **Planificada y convalidada:** planificar una asignatura (M5) no crea un intento. Las convalidaciones (#27) son registros aparte, con institución de origen, materia y fecha de resolución.
  - La asignatura convalidada cuenta como aprobada para el avance, los requisitos y la planificación, sin crear un intento ficticio, y conserva sus intentos anteriores.
  - No se convalida una asignatura ya aprobada o con un intento en curso, y una convalidada no admite intentos nuevos.

### 5.4 Planificación curricular
- Consultar materias pendientes y disponibles.
- Evaluar prerrequisitos.
- Planificar asignaturas en períodos futuros (#33):
  - solo en períodos «planificados»;
  - una vez por asignatura;
  - nunca las aprobadas o en curso;
  - **sin excepciones** (#34 descartado): una asignatura solo se planifica en un período si cada prerrequisito y correquisito ya se cumple o está planificado en un período **anterior**, que se supone aprobado (#35);
  - una carga máxima de asignaturas por período, configurable por programa, avisa de la sobrecarga sin impedirla (#35);
  - planificar no registra intentos.
- **Oferta según la parte del año (#92).** Cada período real indica qué parte del año ocupa (1.º o 2.º semestre, 1.º a 3.º cuatrimestre, 1.º a 4.º trimestre) o «No aplica» (verano, intensivos). Cada período del plan ocupa la parte que le toca por su orden: con semestres, los impares (I, III, V…) en el 1.º y los pares en el 2.º.
  - **Planificación:** solo se ofrecen en cada período las asignaturas de su parte del año.
  - **Registro de intentos:** se avisa si el período no corresponde, pero se permite, porque la universidad pudo hacer una excepción.
  - **«¿Qué puedo cursar?»:** indica en qué parte del año se ofrece cada asignatura.
  - La regla no se aplica si el plan y el período usan tipos distintos, si el plan es por años, bloques u «otro», o si el período real no indica su parte del año.
  - Supuesto: el período I del plan cae en la 1.ª parte del año.
- Detectar conflictos o reglas incumplidas y explicar su causa.
- ~~Permitir excepciones manuales documentadas.~~ Descartado (#34): no hay excepciones; siempre deben cumplirse prerrequisitos y correquisitos.
- Simular cargas y escenarios de avance.
- Estimar graduación solo cuando existan datos suficientes; mostrar supuestos y advertir que es una estimación (#36). Se muestra en Planificación:
  - **Resultado:** cuántos períodos faltan y en cuál terminarías («2.º semestre de 2029»). El año sale de las fechas del último período con parte del año indicada; sin fechas, solo la parte del año.
  - **Datos insuficientes:** sin carga máxima no estima y la pide; si el plan va por semestres, cuatrimestres o trimestres y ningún período indica su parte del año, pide indicarla. Si alguna asignatura no se podría cursar nunca (requisitos u oferta), lo dice en vez de estimar.
  - **Escenario:** cuenta primero los períodos «planificados» con asignaturas, tal como están (los vacíos no cuentan); después simula períodos regulares seguidos, sin veranos ni intensivos.
  - **Supuestos visibles:** se aprueba todo a la primera, incluido lo que está en curso; cada período simulado lleva hasta la carga máxima de lo que cumple requisitos y se ofrece en esa parte del año (#92); se priorizan las asignaturas de los primeros períodos del plan.

### 5.5 Horarios
- Vista semanal.
- Bloques con día, hora inicial/final, aula, docente y grupo cuando aplique.
- Detección de solapamientos.
- Diferenciar horario confirmado y provisional.
- Implementado (#37, #38), desde **Inicio → Horario**:
  - un horario por período académico real; por defecto se abre el del período en curso, y se puede elegir otro;
  - cada bloque es una asignatura del plan o una actividad con nombre (laboratorio, trabajo…), con día, inicio, fin, aula, docente y grupo;
  - al elegir la asignatura se sugieren primero las que están en curso o planificadas en ese período, y se omiten las aprobadas;
  - los solapamientos se permiten: se avisan con texto en el formulario y en el horario;
  - vista semanal (lunes a sábado; el domingo, si tiene bloques) y vista diaria por día; en tabletas, los días se muestran lado a lado.
- Edición sencilla y, cuando sea viable, interacción de arrastrar y soltar.
- Importación/exportación en formatos que se definan en fases posteriores.

### 5.6 Organización
- Tareas, exámenes, entregas y recordatorios.
- Fecha, hora, descripción, asignatura relacionada, prioridad y estado.
- Dashboard con próximos eventos, resumen académico y accesos a programas.
- Notificaciones locales configurables.
- Implementado (#39, #40), desde **Inicio → Tareas y exámenes**:
  - tareas y entregas: nombre, asignatura opcional, fecha y hora opcionales, prioridad (baja, media o alta) y descripción. Se marcan como completadas desde la lista y se agrupan en vencidas, próximas, sin fecha y completadas. Las vencidas se indican con texto;
  - exámenes: nombre, asignatura opcional, fecha y hora opcionales, lugar y notas. Se agrupan en próximos, sin fecha y pasados;
  - las fechas de hoy y de mañana se muestran como «Hoy» y «Mañana».
  Recordatorios (#41) y panel principal (#42): implementados, como se describe a continuación.
- Recordatorios (#41):
  - cada tarea o examen con fecha puede tener uno: a la hora, 1 hora antes, 1 día antes o 1 semana antes; si no tiene hora, se toma como las 8:00;
  - el formulario dice cuándo llegará el aviso, y advierte si ese momento ya pasó, si los recordatorios están apagados o si Android tiene bloqueadas las notificaciones;
  - **Ajustes → Recordatorios** los activa o desactiva todos;
  - funcionan sin conexión. Android puede retrasarlos unos minutos para ahorrar batería;
  - negar el permiso de notificaciones no rompe nada: los recordatorios se guardan igual.
- Panel principal en **Inicio** (#42), con datos reales del programa actual:
  - avance por asignaturas (ya existente, con su criterio de cálculo);
  - **clases de hoy**: bloques del horario del período en curso para el día de hoy. Sin período en curso, explica cómo activarlo;
  - **tareas**: todas las vencidas y las 3 próximas con fecha, con casilla para completarlas, e indica cuántas pendientes quedan;
  - **exámenes**: los 3 próximos con fecha;
  - cada sección tiene «Ver todo» y un texto útil cuando está vacía, pensado para programas nuevos;
  - los accesos a las secciones del programa se muestran en una cuadrícula de dos columnas.

### 5.7 Catálogo
- Catálogo inicial incluido en la aplicación.
- Universidad, facultad, programa, pensum, versión y asignaturas.
- Los datos del catálogo son referencias; los cambios personales no deben modificar el catálogo global.
- El estudiante puede proponer correcciones o nuevos planes para revisión.
- Una propuesta no se convierte en dato verificado automáticamente.

### 5.8 Importación de documentos
Formatos objetivo:
- PDF con texto.
- PDF escaneado.
- Imágenes.
- DOCX.
- Otros formatos únicamente cuando se haya verificado soporte real.

El flujo debe extraer, interpretar, validar y presentar los resultados para revisión antes de guardar un pensum.

### 5.9 Respaldos
- Exportar un respaldo portable (#52): desde **Ajustes → Respaldo**, a la ubicación que elija el usuario (SAF). El archivo se relee para comprobarlo y se muestra la fecha del último respaldo.
- Recordar que desinstalar la app o borrar sus datos elimina la información.
- Importar y validar respaldos (#53): se rechaza un archivo ajeno, dañado, cifrado o de una versión más nueva sin tocar los datos actuales; uno de un esquema anterior se migra.
- **Restaurar reemplaza todo** (decisión del usuario, 2026-11-25): no se combinan datos. Antes se muestra un resumen (fecha, programas, períodos e intentos) y se pide confirmación; la app se reinicia para aplicarla.
- Se conserva la copia de los datos anteriores a la última restauración y se puede volver a ella desde Ajustes.
- Proteger contra restauraciones parciales o corruptas: si algo falla al aplicarla, los datos siguen como estaban.
- El formato 1 no se cifra: se advierte que el archivo contiene datos académicos. El cifrado opcional queda para #54.
- La sincronización entre dispositivos no forma parte del MVP.

## 6. Reglas académicas esenciales

1. El período curricular de una materia en el pensum no es lo mismo que el período real en que el estudiante la cursa.
2. La materia debe conservar su ubicación original en el pensum aunque se curse años después.
3. Cada intento debe ser un registro separado.
4. El estado consolidado de una materia no sustituye el historial de intentos.
5. Las equivalencias y convalidaciones deben registrar su origen y fecha.
6. Los prerrequisitos pueden expresarse como reglas AND/OR, no solo como una lista plana. Una asignatura puede tener varias alternativas de requisitos; basta cumplir una, y cada alternativa exige todas sus condiciones. Cada condición es de uno de estos tipos:
   - **Prerrequisito:** la asignatura requerida debe estar aprobada.
   - **Correquisito:** la asignatura requerida debe haberse cursado en un período anterior, aunque no se haya aprobado. Cursarla en el mismo período no basta.

     Basta con **cualquier intento anterior**, también uno reprobado. Volver a inscribir la asignatura requerida más adelante, incluso en el mismo período que la objetivo, no invalida el correquisito ya cumplido. Ejemplo: se cursa Programación y se reprueba. Un período después se puede inscribir Analítica junto con Programación (repetida): el correquisito se cumple por el intento anterior. Un **retiro** no cuenta como cursada, ni un intento todavía en curso.

   - **Cursar a la vez** (#122): la asignatura requerida se lleva **en el mismo período** que la objetivo, o ya se cursó antes (cualquier intento terminado, como un correquisito). Algunas mallas lo marcan entre asignaturas del mismo semestre que no se pueden inscribir por separado (suele ser mutuo: A con B y B con A). Si se reprueba solo una, al repetirla no hace falta llevar la otra de nuevo (decisión del usuario).
     - **Elegibilidad:** si ninguna está cursada, ambas aparecen **disponibles juntas** («llévala en el mismo período que…»), siempre que la otra también pueda cursarse; si la otra está bloqueada, esta también.
     - **Planificación:** solo se añade con su pareja elegida a la vez o ya planificada en ese período; si después se separan, la que queda muestra un aviso. La estimación de graduación las coloca juntas.
     - Cursar a la vez puede ser mutuo sin formar un ciclo; sí es un ciclo combinarlo con una condición de «antes» entre las mismas asignaturas (A se cursa con B, pero B exige haber aprobado A).

   Una misma alternativa puede combinar varios tipos (por ejemplo, haber aprobado A y haber cursado B). Diseño en `DATABASE_SCHEMA.md` §7.
7. Una regla incumplida debe generar una explicación; no debe bloquear universalmente toda planificación.

   **Elegibilidad (#29).** El motor de requisitos clasifica cada asignatura del plan como:
   - **aprobada:** tiene un intento aprobado o exonerado, propio o de una equivalente;
   - **en curso:** tiene un intento en curso;
   - **disponible:** cumple al menos una alternativa, o no tiene requisitos;
   - **bloqueada:** no cumple ninguna alternativa.

   Detalles:
   - Evalúa la situación actual: todo intento terminado cuenta como anterior al próximo período.
   - El estado propio manda sobre los requisitos. Una asignatura aprobada sigue aprobada aunque sus requisitos no figuren como cumplidos, por ejemplo si se registró antes de cargar el historial.
   - Para cada asignatura indica qué condiciones se cumplen y cuáles faltan, el estado de cada asignatura requerida y si una condición se cumple por equivalencia. Si está bloqueada, señala la alternativa más cercana: la que menos condiciones tiene pendientes.
8. El progreso se mide **solo por asignaturas**: aprobadas (o exoneradas) sobre el total del plan actual, sin calificaciones, créditos, escalas, notas mínimas ni promedios. Cada asignatura cuenta una vez aunque se haya repetido.
9. Una modificación o nueva versión de pensum no debe reescribir silenciosamente el historial del estudiante.
10. La estimación de graduación no debe presentarse como garantía.

## 7. Requisitos no funcionales

- Compatibilidad con una gama razonable de dispositivos Android; fijar minSdk/targetSdk durante la fase de fundación según dependencias y requisitos vigentes.
- Interfaz clara, consistente, accesible y adaptable a distintos tamaños.
- Operaciones de base de datos fuera del hilo principal.
- Persistencia transaccional para operaciones relacionadas.
- Gestión segura de archivos mediante Storage Access Framework.
- Datos locales privados por defecto.
- Manejo explícito de errores, estados vacíos y carga.
- Pruebas unitarias de reglas académicas y pruebas de persistencia.
- Migraciones de base de datos verificadas.
- No depender de conectividad para las funciones principales.

## 8. Fuera del alcance de UniFlow 0.1

- Registro obligatorio.
- Backend propio.
- Sincronización automática entre dispositivos.
- Plataforma web o escritorio.
- Marketplace de universidades.
- Publicación automática de contribuciones.
- IA generativa obligatoria.
- Integración directa con sistemas internos de universidades.
- Pagos, suscripciones o publicidad.
- Garantía de extracción perfecta de cualquier documento.

## 9. Criterios de éxito del producto inicial

UniFlow 0.1 será una base funcional cuando un usuario pueda:
1. Abrir la app y completar la configuración local sin registrarse.
2. Crear al menos un programa académico.
3. Asociar o crear un pensum.
4. Registrar materias y su ubicación curricular.
5. Registrar estados e intentos sin perder historial.
6. Cerrar y volver a abrir la app conservando datos.
7. Usar las funciones implementadas sin conexión.
8. Exportar un respaldo y restaurarlo correctamente.
9. Navegar una interfaz consistente y recibir mensajes claros ante errores.
