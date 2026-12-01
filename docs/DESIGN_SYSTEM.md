# UniFlow — Sistema de diseño e identidad visual

**Estado:** guía de diseño para la implementación  
**Versión:** 1.0  
**Ámbito:** aplicación Android nativa con Kotlin, Jetpack Compose y Material 3.

Este documento define las reglas visuales compartidas de UniFlow. Es la referencia para colores, tipografía, jerarquía, espaciado, componentes, accesibilidad, estados, movimiento y adaptación a distintos tamaños de pantalla.

No copia la identidad de La Gran Sultana. De ese documento se reutilizan prácticas útiles —tokens centralizados, contraste medido, reglas explícitas, componentes consistentes y pruebas visuales—, pero no sus colores, tipografías, estilos web, Tailwind, Filament ni decisiones propias de sus paneles.

---

## 1. Principios visuales

UniFlow debe transmitir claridad, organización, confianza y acompañamiento académico. La interfaz debe ayudar a entender el estado de una trayectoria universitaria sin sentirse como un sistema administrativo pesado.

Principios obligatorios:

1. **Claridad antes que decoración.** La información académica, los próximos pasos y los estados deben reconocerse rápidamente.
2. **Jerarquía consistente.** Títulos, datos principales, metadatos, acciones y estados deben tener niveles visuales previsibles.
3. **Densidad controlada.** Evitar pantallas saturadas, tarjetas innecesarias y bloques de texto demasiado largos.
4. **Diseño adaptable.** La interfaz debe funcionar en teléfonos pequeños, teléfonos grandes y tabletas; no asumir una única resolución.
5. **Accesibilidad desde el diseño.** Contraste, tamaño de texto, objetivos táctiles, foco y semántica accesible no son correcciones posteriores.
6. **Consistencia funcional.** Un mismo tipo de acción o estado debe verse y comportarse igual en toda la aplicación.
7. **Personalidad sobria.** Los acentos visuales pueden dar identidad, pero nunca deben competir con la información académica.

## 2. Fuente de verdad y organización

Los valores visuales no deben dispersarse como colores, tamaños o radios arbitrarios dentro de las pantallas.

Organización recomendada:

```text
app/src/main/java/<package>/
└── ui/
    ├── theme/
    │   ├── Color.kt
    │   ├── Type.kt
    │   ├── Shape.kt
    │   ├── Spacing.kt
    │   ├── UniFlowTheme.kt
    │   └── ThemePreferences.kt
    ├── components/
    └── ...
```

- `Color.kt`: paletas y colores semánticos.
- `Type.kt`: escala tipográfica.
- `Shape.kt`: radios y formas.
- `Spacing.kt`: escala de espaciado y tamaños comunes.
- `UniFlowTheme.kt`: integración con Material 3, tema claro/oscuro y colores del sistema.
- `ThemePreferences.kt`: preferencia del usuario si se implementa selección de tema.

La implementación real puede variar según la estructura existente. Claude Code debe inspeccionar el proyecto antes de crear o mover archivos.

**Ubicación implementada:** `app/src/main/java/com/uniflow/app/core/designsystem/theme/`, alineada con la capa `core/designsystem` de `ARCHITECTURE.md` §5. Contiene `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt` y `UniFlowTheme.kt`. La identidad de marca está aprobada e implementada (#4, §3.5). No usa color dinámico. La escala de espaciado se consume con `UniFlowTheme.spacing` y los roles semánticos con `UniFlowTheme.semantic`.

Los componentes compartidos están en `core/designsystem/component/` (ver §7.5).

Este documento define las reglas. Los archivos Kotlin del tema son la fuente ejecutable de los valores implementados. Si hay una diferencia, debe corregirse el código o actualizarse esta especificación; no se deben mantener dos sistemas contradictorios.

## 3. Color

### 3.1 Estrategia de paleta

UniFlow utilizará Material 3 como base y una paleta de marca propia, definida mediante roles semánticos. No se deben elegir colores aislados en cada pantalla.

La paleta debe incluir, como mínimo:

- **Primary:** acciones principales y elementos de identidad.
- **OnPrimary:** contenido legible sobre Primary.
- **PrimaryContainer / OnPrimaryContainer:** superficies destacadas de baja intensidad.
- **Secondary / OnSecondary:** acciones o énfasis secundarios.
- **Tertiary / OnTertiary:** acentos complementarios, usados con moderación.
- **Background / OnBackground:** fondo general y contenido principal.
- **Surface / OnSurface:** tarjetas, hojas, diálogos y contenido.
- **SurfaceVariant / OnSurfaceVariant:** superficies y contenido secundarios.
- **Outline / OutlineVariant:** bordes y separadores.
- **Error / OnError:** errores y acciones destructivas.
- **Success, Warning, Info:** estados semánticos adicionales, si Material 3 no cubre el caso de forma adecuada.

No asignar colores por intuición a estados académicos sin una regla común. El significado debe mantenerse en toda la aplicación.

### 3.2 Significado de los estados académicos

Propuesta semántica inicial:

| Estado | Significado | Tratamiento |
|---|---|---|
| Aprobada | Resultado satisfactorio | Success |
| En curso | Actividad académica actual | Primary o Info |
| Planificada | Prevista para un período futuro | Secondary |
| Pendiente | Requiere una acción o decisión | Warning |
| Reprobada | Resultado académico no satisfactorio | Error |
| Retirada / anulada | No cuenta como aprobación ni reprobación | Neutral |
| Convalidada / equivalencia | Reconocida por equivalencia | Tertiary o Success diferenciado |
| Bloqueada | No puede cursarse todavía | Neutral o Warning, según la causa |

Los estados no deben comunicarse únicamente mediante color. Acompañarlos con texto, icono o ambos. No confundir una materia planificada con una materia matriculada o cursada.

**Implementación provisional (#26):** los resultados de los intentos se muestran con `AttemptStatusLabel` (`feature/records/AttemptStatusUi.kt`): icono y texto, leídos por TalkBack como un solo texto. Mientras no existan los roles semánticos de #4, el color usa roles de Material 3 centralizados en ese archivo:

| Estado | Icono | Color provisional |
|---|---|---|
| En curso | `schedule` | `primary` |
| Aprobada / exonerada | `check` / `done_all` | `semantic.successText` (verde, #4) |
| Reprobada | `close` | `error` |
| Retirada | `remove` | `onSurfaceVariant` (neutro) |

Una asignatura pendiente no muestra etiqueta en el plan, para no repetir "pendiente" en cada fila; en su detalle se indica con texto.

**Elegibilidad (#32):** la pantalla «¿Qué puedo cursar?» usa el mismo criterio de texto e icono, centralizado en `feature/eligibility/EligibilityScreen.kt`:

| Estado | Icono | Color provisional |
|---|---|---|
| Disponible | `lock_open` | `primary` |
| Bloqueada | `lock` | `onSurfaceVariant` (neutro: no es un error) |
| En curso / aprobada | Los mismos de los intentos | Los mismos de los intentos |

### 3.3 Reglas de uso

- Usar roles de `MaterialTheme.colorScheme` y extensiones semánticas centralizadas.
- No escribir hexadecimales ni `Color(...)` directamente en las pantallas, salvo en la definición del tema o en casos documentados.
- No usar `primary` para todas las acciones: distinguir acción primaria, secundaria, terciaria y destructiva.
- El color de marca no debe ser el único indicador de selección, error, éxito o progreso.
- Evitar grandes superficies saturadas. Reservar los tonos fuertes para acciones, selección y énfasis puntuales.
- No utilizar rojo para cualquier estado negativo neutral: una materia retirada no equivale a una reprobada.
- El tema oscuro debe tener una paleta propia coherente; no basta con invertir colores.

### 3.4 Contraste

Objetivos mínimos:

- Texto normal: **4.5:1**.
- Texto grande: **3:1**.
- Componentes visuales esenciales e indicadores de estado: **3:1** frente a colores adyacentes cuando corresponda.

Cada combinación excepcional debe documentarse con su motivo y comprobarse. No reducir los requisitos de contraste para conservar un color decorativo.

Agregar pruebas automatizadas de contraste para los pares principales del tema y revisión visual de estados en modo claro y oscuro.

**Implementado (#4):** `ColorContrastTest` comprueba, en claro y oscuro:
- los pares `on*`/contenedor;
- el texto de color (primary, error, tertiary, éxito y advertencia) sobre el fondo y sobre las tarjetas;
- los indicadores (éxito, advertencia y `outline`) a 3:1;
- el texto blanco sobre los botones y la cabecera de marca.

### 3.5 Identidad aprobada (#4, 2026-11-29)

Identidad **moderna y tecnológica**, basada en azul y violeta, con verde para el progreso académico. Se definió a partir de las vistas de referencia del usuario.

| Color | Valor | Uso |
|---|---|---|
| Azul eléctrico | `#2563EB` | Acciones principales; `primary` en tema claro; inicio del degradado de los botones |
| Azul noche | `#0B1537` | Fondo del tema oscuro, cabecera de marca y bienvenida (en ambos temas) |
| Violeta | `#7C3AED` | Acentos; `tertiary` en tema claro; exámenes y equivalencias |
| Verde | `#16A34A` | Progreso y aprobadas (`semantic.success`) |
| Blanco | `#FFFFFF` | Tarjetas en tema claro |
| Gris claro | `#F1F5F9` | Fondo del tema claro |

- **Tema oscuro con paleta propia:** fondo azul noche y tarjetas `#1C2E63`. `primary` pasa a `#60A5FA` para que los enlaces sobre fondo oscuro superen 4.5:1. Los botones principales siguen con el degradado de marca y texto blanco.
- **Roles semánticos** (`SemanticColors`): `success` y `warning` (indicadores, ≥ 3:1), `successText` y `warningText` (texto, ≥ 4.5:1), y sus contenedores.
- **Colores de marca fijos** (`BrandColors`): degradado del logo (cian, azul y violeta) y degradado de acción (azul eléctrico a índigo). Solo se usan en los componentes de marca de §7.6.
- **Categorías de eventos:** las clases van en azul (`primaryContainer`), las tareas en verde (`successContainer`) y los exámenes en violeta (`tertiaryContainer`). Siempre llevan su etiqueta de texto.

## 4. Tipografía

Priorizar la legibilidad y las escalas tipográficas de Material 3.

- **Decisión (#4): Plus Jakarta Sans**, una sans geométrica de la identidad aprobada, con licencia SIL OFL 1.1 (`assets/licenses/PlusJakartaSans-OFL.txt`). Va incluida en el APK, con cuatro pesos (regular, medium, semibold y bold, unos 515 KB), sobre la escala de Material 3. Los títulos van en bold, los subtítulos en semibold y el cuerpo en regular.
- No descargar fuentes de Google Fonts ni depender de un proveedor externo para mostrar texto.
- Incorporar una familia tipográfica personalizada solo si existe una decisión de marca justificada, licencia compatible y beneficio visual real.
- Si se agrega una fuente, incluir sus licencias y archivos necesarios en el repositorio.

Jerarquía recomendada:

| Rol | Uso |
|---|---|
| Display | Solo encabezados excepcionales; evitar en pantallas de datos |
| Headline | Título principal de pantalla o sección importante |
| Title | Títulos de tarjetas, diálogos y grupos |
| Body | Contenido, descripciones y explicaciones |
| Label | Botones, pestañas, chips y etiquetas |

Reglas:

- No usar muchos pesos tipográficos en una misma pantalla.
- Mantener una diferencia clara entre título, contenido y metadatos.
- Evitar textos secundarios tan pequeños que obliguen a ampliar la pantalla.
- Permitir escalado del sistema (font scale); no fijar alturas que recorten texto.
- Los textos largos deben poder envolver líneas sin truncarse de manera silenciosa.
- Fechas, horas y porcentajes deben usar formatos localizados y consistentes.

## 5. Escala de espaciado y dimensiones

Utilizar una escala basada en múltiplos de 4 dp. Centralizarla en `Spacing.kt` y evitar valores arbitrarios repetidos.

Escala de referencia:

| Valor | Uso típico |
|---:|---|
| 4 dp | Separación mínima entre icono y texto |
| 8 dp | Elementos relacionados dentro de un componente |
| 12 dp | Separación compacta |
| 16 dp | Padding estándar de pantalla o tarjeta |
| 20 dp | Separación intermedia |
| 24 dp | Separación entre grupos |
| 32 dp | Separación amplia entre secciones |
| 40 dp | Separación excepcional |
| 48 dp | Separación de bloques principales |

No es obligatorio utilizar todos los valores en cada pantalla. La escala evita decisiones inconsistentes, no crea una cuadrícula rígida.

Reglas:

- Mantener márgenes laterales coherentes.
- Agrupar datos relacionados dentro de un mismo bloque.
- Evitar tarjetas anidadas sin una necesidad clara.
- No usar espaciado para sustituir títulos o separadores cuando la relación entre elementos no sea evidente.
- En tabletas, aprovechar el ancho con columnas o paneles cuando mejore la lectura; no estirar tarjetas o líneas de texto de forma excesiva.

## 6. Formas, superficies y elevación

Material 3 proporciona formas y elevaciones base. UniFlow debe definir una escala pequeña y consistente.

**Implementado (#4):** `extraSmall` 10 dp (campos de texto y menús), `small` 10 dp, `medium` 14 dp, `large` 20 dp (tarjetas) y `extraLarge` 28 dp. Los botones son píldoras. La cabecera de Inicio tiene las esquinas inferiores de 32 dp.

Usos recomendados:

- **Radio pequeño:** chips, etiquetas y elementos compactos.
- **Radio medio:** campos, botones y contenedores pequeños.
- **Radio grande:** tarjetas y superficies principales.
- **Píldora:** chips, filtros e indicadores compactos cuando su semántica lo justifique.

Reglas:

- Las tarjetas no necesitan sombra por defecto.
- Usar elevación para comunicar jerarquía o superposición, no como decoración.
- Los diálogos, menús y hojas deben distinguirse claramente del contenido de fondo.
- Evitar mezclar radios muy distintos en una misma pantalla sin razón.
- Los bordes deben ser visibles sin competir con el contenido.
- Preferir superficies tonales y separaciones limpias frente a una interfaz llena de bordes.

## 7. Componentes y patrones de interfaz

Usar componentes de Material 3 siempre que cubran el caso. Los componentes personalizados deben resolver una necesidad real y reutilizarse.

Componentes principales:

- `PrimaryButton`, acciones secundarias y destructivas basadas en componentes Material 3.
- Campos de texto con etiquetas, ayuda y errores asociados.
- Cards para programas, materias, períodos y resúmenes.
- Chips para filtros y estados; no sustituir con chips información que requiere explicación.
- Dialogs y bottom sheets para decisiones contextuales.
- Tabs o navegación inferior solo cuando exista una estructura real de destinos.
- Progress indicators para procesos o avance cuantificable.
- Empty states con explicación y una acción útil cuando corresponda.
- Snackbar para confirmaciones breves; errores importantes deben permanecer visibles y accionables.

### 7.1 Botones y acciones

- Una acción primaria dominante por contexto.
- Acciones secundarias visualmente menos prominentes.
- Las acciones destructivas deben usar el rol de error y solicitar confirmación cuando la pérdida sea relevante.
- No colocar demasiadas acciones en una tarjeta. Priorizar la más frecuente y agrupar el resto en un menú contextual.
- Las acciones deshabilitadas deben explicar el motivo cuando el usuario pueda esperar razonablemente poder utilizarlas.

### 7.2 Formularios

- Agrupar campos por tema.
- Ordenar de lo más importante a lo complementario.
- Usar etiquetas persistentes; no depender exclusivamente del placeholder.
- Mostrar errores junto al campo correspondiente y explicar cómo corregirlos.
- Mantener los valores ingresados si falla una validación.
- Confirmar antes de descartar cambios no guardados.
- En pantallas pequeñas, una columna es la disposición predeterminada.
- No usar formularios extensos en diálogos pequeños.

### 7.3 Tarjetas académicas

Una tarjeta de materia debe priorizar la información que permite identificarla y decidir qué hacer:

1. Nombre de la materia.
2. Código, si existe.
3. Período curricular original, cuando sea relevante.
4. Estado actual o resultado académico.
5. Próxima acción o información contextual.

No mostrar todos los metadatos en cada vista. El contenido debe adaptarse al contexto: catálogo, historial, planificación o período actual.

### 7.4 Estados vacíos, carga y error

Toda pantalla que dependa de datos debe contemplar:

- Carga inicial.
- Contenido disponible.
- Sin registros todavía.
- Búsqueda sin resultados.
- Error recuperable.
- Error que requiere intervención.
- Datos incompletos o importados pendientes de revisión.

Los estados vacíos deben explicar qué significa la ausencia de datos y ofrecer una acción útil. No mostrar datos de ejemplo como si fueran información real del estudiante.

### 7.5 Componentes implementados

En `core/designsystem/component/` (issue #3). Las pantallas deben reutilizarlos en lugar de reimplementar estos patrones:

| Componente | Base Material 3 | Uso |
|---|---|---|
| `PrimaryButton` | `Button` | Acción primaria dominante del contexto |
| `SecondaryButton` | `OutlinedButton` | Acciones secundarias |
| `DestructiveButton` | `Button` con roles `error`/`onError` | Acciones destructivas; la confirmación la gestiona la pantalla |
| `LoadingState` | `CircularProgressIndicator` | Carga inicial; se anuncia una vez a TalkBack con su mensaje o "Cargando…" |
| `EmptyState` | — | Sin registros o búsqueda sin resultados: título (encabezado), explicación y `StateAction` opcional |
| `ErrorState` | — | Error recuperable con reintento, o sin reintento cuando requiere otra intervención |
| `DateRow`, `CalendarDatePickerDialog`, `rememberDateFormatter` | `DatePickerDialog` | Fechas de calendario opcionales en formularios (#24); formato según el idioma del dispositivo |

Con la identidad de #4, `PrimaryButton` es una píldora con el degradado de acción y texto blanco, y admite un icono final. `SecondaryButton` y `DestructiveButton` también son píldoras.

Reglas de implementación:

- Solo usan `MaterialTheme` y `UniFlowTheme.spacing`; el ancho máximo de los bloques de texto es `spacing.maxContentWidth` (480 dp).
- Los estados ocupan el espacio disponible, centran el contenido y se desplazan verticalmente, de modo que el texto escalado no se recorta. Las etiquetas de botón pueden ocupar varias líneas.
- El objetivo táctil de 48 dp lo aporta Material 3 (`minimumInteractiveComponentSize`); no se fuerza la altura visual.
- Los textos predeterminados ("Cargando…", "Reintentar") están en `strings.xml`. Los títulos y mensajes los aporta cada pantalla.
- No incluyen iconos. Los iconos son vectores de Material Icons en `res/drawable` (sin dependencia extra), con su licencia anotada en cada archivo (§8).

### 7.6 Componentes de marca (#4)

En `core/designsystem/component/UniFlowBrand.kt`:

| Componente | Uso |
|---|---|
| `UniFlowLogo` | Birrete con degradado (`ic_uniflow_logo`). Decorativo |
| `UniFlowWordmark` | «Uni» en el color del contenido y «Flow» con el degradado. TalkBack lee «UniFlow» |
| `BrandBackground` | Fondo azul noche con formas curvas azul y violeta. Bienvenida y cabecera de Inicio |
| `ProgressRing` | Anillo de avance con el verde de progreso; el texto accesible lo aporta quien lo usa |
| `IconCircle` | Icono decorativo en un círculo de color |
| `StatusPill` | Etiqueta píldora con texto (tipo de evento, estado del programa) |
| `Modifier.actionGradient` | Tarjeta destacada con el degradado de acción (programa actual) |
| `LightStatusBarIcons` (`SystemBars.kt`) | Iconos claros en la barra de estado sobre la cabecera oscura |

Los adornos se ocultan a TalkBack, y ningún estado se comunica solo con color.

**Pantallas con la disposición de la identidad (#4):**
- **Bienvenida e Inicio** (parte 1).
- **Pensum** (parte 2):
  - tarjeta de resumen con el programa, la versión y el anillo de avance total (aprobadas, en curso y por cursar);
  - debajo, los períodos como **línea de tiempo**: un punto ✓ verde si está completado, azul con anillo si está en curso, violeta si es parcial y gris si está pendiente, siempre con su etiqueta de texto y «x de y aprobadas»;
  - el período en curso lleva borde azul;
  - los completados empiezan plegados y el resto abiertos; tocar el período los pliega o abre;
  - en el modo de selección se abren todos.
- **Mis programas** (parte 2): tarjeta con icono y, en el programa actual, la etiqueta «Actual» y una ✓ verde. Se dice «Actual» y no «Activo» porque en la app «activo» significa «no archivado».
- **Horario** (#133):
  - cabecera «Horario / Tu semana académica» y botón para alternar día y semana;
  - el período y el estado del horario en una tarjeta;
  - fichas de igual ancho con el día y la fecha de la semana actual: la elegida con el degradado de acción y la de hoy con un punto;
  - línea de tiempo con la hora de inicio a la izquierda y cada bloque como tarjeta con barra lateral e icono del color de su asignatura (azul, violeta, verde o ámbar, estable por asignatura), aula con icono y estado **En curso** o **Próxima** (solo en el período en curso);
  - tarjeta **«Próxima clase»** con «Ver detalle»;
  - botón flotante + redondo.
- **Tareas y exámenes** (#133):
  - cabecera con icono, título y «Organiza tus actividades académicas»;
  - pestañas Tareas / Exámenes en forma de píldora, con la elegida en el degradado de acción;
  - fichas de resumen con icono de color: en tareas Total, Pendientes, Completadas y Vencidas; en exámenes Total, Próximos y Pasados;
  - tarjeta **«Próximo examen»** con la cuenta atrás (Hoy, Mañana, En N días);
  - tarjetas con barra lateral e icono de color (tareas: prioridad alta violeta, media azul, baja verde, vencida rojo, completada apagada; exámenes: violeta, pasados apagados), píldora de prioridad o «Vencida», fecha con icono y casilla para completar a la derecha;
  - botón flotante + redondo.
- **Períodos académicos** (#133):
  - cabecera con subtítulo «Los semestres en que cursas»;
  - tarjeta **«Período actual»** con el primero en curso: tipo, fechas con icono, píldora de estado, barra de **progreso por días transcurridos** (solo si tiene inicio y fin) y su acción rápida;
  - **«Historial de períodos»** en orden cronológico como línea de tiempo: el icono del estado en un círculo (cerrado ✓ verde, en curso reloj azul, planificado reloj de arena violeta) unido por una línea vertical, y una tarjeta con nombre, tipo, fechas, píldora y acción rápida (el actual va con borde y sin repetir la acción);
  - botón flotante «Añadir período» redondeado en azul eléctrico.
- **¿Qué puedo cursar?** (#133):
  - cabecera con subtítulo «Según tus requisitos y tu historial»;
  - tarjeta de resumen con las asignaturas **disponibles** y **bloqueadas** (número grande e icono de candado);
  - filtros en forma de píldora con su contador (Disponibles, Bloqueadas, En curso, Aprobadas): el elegido con el degradado de acción y los demás con borde;
  - tarjetas con barra lateral e icono del color del estado (disponible verde, bloqueada violeta —no es un error—, en curso azul, aprobada apagada), píldora de estado con icono y lo que falta en un recuadro tintado con icono de información;
  - el criterio de cálculo al final de la lista, con icono de información.
- **Planificación** (#133):
  - cabecera con subtítulo «Tus próximos períodos»;
  - la carga máxima por período en una tarjeta con icono y «Cambiar»;
  - cada período en una tarjeta con icono, nombre, contador y, si hay carga máxima, un **anillo de carga** (asignaturas planificadas sobre la máxima, verde o ámbar si la supera) y la píldora «Dentro de tu carga» o «Sobrecargada»;
  - «Asignaturas planificadas» como filas tintadas con barra e icono del color de su elegibilidad (los mismos tonos que ¿Qué puedo cursar?) y el botón para quitarlas;
  - la estimación de graduación y la explicación, debajo de los períodos.
- **Mis programas** (#133):
  - cabecera con subtítulo «Tu avance en cada programa» y pestañas Activos / Archivados en forma de píldora;
  - el **programa actual** destacado arriba (solo en Activos): icono, datos, píldora «Programa actual», **anillo con el porcentaje de avance** y «X de Y asignaturas aprobadas» (y las que están en curso); sin plan, «Sin plan de estudios todavía»;
  - «Otros programas» debajo, cada uno con un anillo pequeño violeta con su porcentaje y «X de Y asignaturas aprobadas»; los archivados mantienen «Restaurar»;
  - el avance de cada programa se calcula como en Inicio (solo asignaturas, sin créditos);
  - botón flotante «Añadir programa» redondeado en azul eléctrico.
- **Acerca de** (Más → General):
  - logo, nombre, eslogan y versión instalada en una píldora;
  - creador (ChristopherMendoz), código fuente y «Reportar un problema», que abren GitHub en el navegador;
  - una nota de privacidad;
  - las tecnologías como píldoras;
  - las licencias de código abierto de lo que va en el APK, cada una con el enlace a su texto completo.
- El resto de pantallas usa la paleta, la tipografía, las formas y los botones nuevos con su disposición anterior.

**Icono de la app:** birrete sobre azul noche (icono adaptable, con versión monocroma para los iconos temáticos). La pantalla de inicio del sistema (Android 12+) usa el azul noche.

**No se adoptaron** elementos de las vistas de referencia que la app no tiene o que contradicen sus reglas:
- inicio de sesión (no hay cuentas);
- centro de notificaciones y foto de perfil;
- calificaciones;
- estadísticas y ayuda;
- universidad de ejemplo;
- banners promocionales.

Las ilustraciones (persona y libros) quedan fuera: son ilustraciones rasterizadas que pesarían en el APK.

## 8. Iconografía e ilustraciones

- Preferir iconos consistentes de Material Symbols/Material Icons disponibles en el proyecto. Con #4 se usan los **Material Icons Round** (Apache 2.0, en `res/drawable`), cuyas formas redondeadas encajan con la identidad.
- No mezclar familias visuales de iconos sin justificación.
- Mantener tamaños y alineación coherentes.
- Los iconos decorativos deben ser semánticamente ocultos para lectores de pantalla.
- Los iconos que ejecutan acciones deben tener descripción accesible.
- No utilizar un icono como único medio para expresar un estado académico.
- Las ilustraciones son opcionales; no deben aumentar el peso ni distraer de tareas frecuentes.

## 9. Movimiento y transiciones

El movimiento debe confirmar una acción, mostrar una transición espacial o ayudar a comprender un cambio de estado.

- Preferir las animaciones estándar de Material 3.
- Evitar animaciones constantes o decorativas.
- No animar cambios de datos de forma que dificulten la lectura.
- Mantener transiciones breves y consistentes.
- Respetar `prefers-reduced-motion` equivalente en Android: configuración de animación del sistema y escalas de animación reducidas.
- Nunca depender de una animación para comunicar un resultado o una alerta.

## 10. Adaptabilidad y navegación

- Diseñar primero para teléfono, sin asumir que todos los dispositivos tienen la misma densidad o tamaño.
- Respetar insets del sistema y barras de estado/navegación.
- Asegurar que el contenido no quede oculto por teclado, barras o bottom sheets.
- Usar layouts adaptativos para tabletas y ventanas grandes.
- Mantener el orden de lectura y foco igual al orden visual.
- Evitar desplazamiento horizontal en pantallas comunes.
- Los objetivos táctiles deben ser de al menos **48 × 48 dp** cuando sea posible.
- La navegación debe comunicar dónde está el usuario y permitir volver sin perder cambios.

**Navegación inferior (#4, decisión del usuario):**
- `UniFlowBottomBar`, con cuatro destinos: **Inicio · Pensum · Planificación · Más**.
- Solo se muestra en esos cuatro destinos; formularios y detalles ocupan toda la pantalla.
- Cambiar de pestaña vuelve sobre Inicio y guarda y restaura el estado de cada pestaña.
- **Más** agrupa Horario, Tareas y exámenes, ¿Qué puedo cursar?, Períodos, Mis programas y Ajustes.

### 10.1 Diseño adaptable (#145, 2026-12-01)

La interfaz se adapta al **ancho de la ventana**, no al tipo de dispositivo, así que también cambia al rotar, plegar o redimensionar en multiventana. `WindowWidthClass` (`core/designsystem/adaptive/`) calcula la clase con los umbrales de Material 3, sin dependencias nuevas.

| Clase | Ancho | Casos típicos | Navegación | Ancho máximo del contenido |
|---|---|---|---|---|
| Compacta | < 600 dp | Teléfono en vertical | Barra inferior | 480 dp |
| Mediana | 600 a 839 dp | Tableta pequeña, plegable abierto, teléfono en horizontal | Riel lateral | 600 dp |
| Expandida | ≥ 840 dp | Tableta, ventanas grandes | Riel lateral | 720 dp |

- **Navegación:** `UniFlowNavigationScaffold` muestra la barra inferior o el riel solo en los cuatro destinos de primer nivel (Inicio, Pensum, Planificación y Más). Los formularios y detalles ocupan toda la ventana.
- **Ancho del contenido:** `UniFlowTheme.spacing.maxContentWidth` toma el valor de la tabla. Todas las pantallas que ya limitaban su contenido (listas, formularios y tarjetas) lo siguen: se centran y no estiran líneas ni tarjetas.
- **Estado:** rotar o redimensionar recrea la actividad. La pila de navegación y el estado guardado de cada pantalla se restauran (`UniFlowNavHostTest`).
- **Pruebas:** `WindowWidthClassTest` y `AdaptiveNavigationTest` (barra o riel, destinos, selección y ancho del contenido en cada clase, con `@Config(qualifiers)` de Robolectric).
- **Paneles y columnas (#147), solo en ventanas expandidas:**
  - **Pensum:** `ListDetailPane` pone la lista a la izquierda (42 %) y el detalle de la asignatura a la derecha. El detalle reutiliza la ruta y el ViewModel de siempre con un `NavHost` anidado (`SubjectDetailPane`); sin selección muestra «Elige una asignatura». Atrás del sistema cierra el detalle y la selección se conserva al rotar. Registrar un intento o una convalidación sigue a pantalla completa.
  - **Inicio:** avance y accesos rápidos a la izquierda, próximos eventos a la derecha, con un ancho máximo del doble del contenido.
  - **Pruebas:** `SubjectDetailPaneTest` y `HomeAdaptiveTest`.
- **Sin paneles aún:** Tareas, Períodos y ¿Qué puedo cursar?; el detalle se abre a pantalla completa.

## 11. Accesibilidad

Checklist mínimo por pantalla:

- [ ] Contraste suficiente en texto y componentes.
- [ ] Tamaño de texto escalable.
- [ ] Objetivos táctiles suficientes.
- [ ] Descripciones para controles solo de icono.
- [ ] Estados comunicados mediante texto/icono además del color.
- [ ] Orden de lectura y foco lógico.
- [ ] Etiquetas y errores asociados a los campos.
- [ ] Compatibilidad revisada con TalkBack.
- [ ] Contenido no recortado con fuentes grandes.
- [ ] Movimiento no imprescindible para comprender la interfaz.

## 12. Modo claro, oscuro y preferencias

- Soportar tema claro y oscuro de forma coherente.
- Considerar una opción de seguir el sistema y, si el alcance lo permite, selección explícita claro/oscuro.
- **Implementado (#4):** por defecto sigue al sistema. **Ajustes → Apariencia** permite elegir Sistema, Claro u Oscuro, y la elección se guarda en DataStore (`theme_mode`). La bienvenida y la cabecera de Inicio son siempre oscuras (marca).
- Guardar preferencias simples en DataStore.
- La selección de tema no debe alterar datos académicos ni requerir conexión.
- Revisar todos los estados semánticos en ambos temas.
- No asumir que una paleta clara funciona correctamente al invertirla.

## 13. Pruebas de diseño

La consistencia visual debe comprobarse, no depender solo del criterio manual.

Pruebas recomendadas:

1. Contraste de roles de color y estados semánticos.
2. Pruebas Compose para componentes compartidos.
3. Capturas de referencia (screenshot tests) de pantallas clave.
4. Revisión en tamaños pequeños y grandes.
5. Revisión con escalado de fuente.
6. Revisión de tema claro y oscuro.
7. Revisión TalkBack de flujos importantes.

Pantallas mínimas para una revisión visual:

- Onboarding y creación del perfil local.
- Selector y lista de programas académicos.
- Resumen/dashboard de un programa.
- Vista de plan curricular.
- Detalle de materia.
- Historial de intentos.
- Planificación de período.
- Horario semanal.
- Importación y revisión de currículo.
- Ajustes y copias de seguridad.

**Implementado:** `UniFlowComponentsTest` (Robolectric con Compose UI test) verifica acciones, objetivo táctil, semántica de encabezado y descripción accesible. También comprueba que ningún texto se desborde con escala de fuente 2× en un ancho de 320 dp. Esa prueba usa `@GraphicsMode(NATIVE)`, porque el modo gráfico predeterminado de Robolectric no mide texto real.

### 13.1 Revisión de accesibilidad y consistencia (#57, 2026-11-30)

Revisión estática del código de todas las pantallas, con atención a las rediseñadas en #133, y del contraste de los colores del tema.

**Contraste (WCAG, texto sobre la tarjeta):**

| Color de texto | Claro (tarjeta blanca) | Oscuro (tarjeta #1C2E63) |
|---|---|---|
| `primary` | 5,2 | 5,1 |
| `tertiary` | 5,7 | 7,0 |
| `onSurfaceVariant` | 7,6 | 7,3 |
| `error` | 4,8 | 4,7 |
| `successText` | 5,0 | — |
| `success` (solo iconos y texto grande) | 3,3 | — |

- Las píldoras (texto `onSurface` sobre el acento al 20 %) superan 7:1.
- El texto blanco sobre el degradado de acción supera 5:1.

**Corregido:**
- **Pistas de progreso invisibles en el tema claro.** `surfaceContainerHigh` y `surfaceContainerHighest` son blancos en ese tema, igual que las tarjetas. Afectaba a los anillos y barras de Períodos, Planificación y Mis programas, y al fondo de las asignaturas planificadas. Ahora usan `surfaceVariant`. **Regla:** dentro de una tarjeta, no usar `surfaceContainer*` como fondo ni como pista.
- **Fichas de día del horario sin seleccionar.** Llevan borde `outlineVariant`, porque en el tema claro casi no se distinguían del fondo.
- **Textos recortados con fuente grande.** La hora del horario y las etiquetas de las fichas de Tareas se parten en líneas en lugar de recortarse.
- **Contador de disponibles.** En ¿Qué puedo cursar? usa `successText`.

**Revisado sin hallazgos:**
- Todos los `IconButton` tienen descripción.
- Los estados académicos llevan texto o icono además del color.
- Pestañas, filtros y fichas se declaran `selectable` con su rol.
- Los objetivos táctiles miden 48 dp o más.
- Las tarjetas de resumen se leen como un solo texto, por ejemplo «Pendientes: 2».

**Pruebas automatizadas:** `RedesignedScreensFontScaleTest` comprueba que no se recorte ningún texto en ¿Qué puedo cursar? y en Tareas, con fuente 2× y 320 dp de ancho.

**Estrategia de capturas de referencia:** no se añade infraestructura de screenshot tests por ahora, para no sumar dependencias pesadas. El paso gradual sería:
1. Previews de Compose de las pantallas clave, en tema claro y oscuro.
2. Pruebas de desborde con fuente grande como la anterior.
3. Capturas con Robolectric (`captureRoboImage`) cuando la CI (#7) esté activa.

**Pendiente:** una pasada manual con TalkBack y con la fuente al máximo en un teléfono, en las pantallas mínimas de arriba.

Las pruebas deben validar el resultado real del proyecto y no crear dependencias de herramientas pesadas sin necesidad. Si el proyecto todavía no tiene infraestructura de screenshot testing, documentar una estrategia gradual.

## 14. Reglas para Claude Code

Antes de implementar o rediseñar una pantalla:

1. Leer `CLAUDE.md`, este documento y la documentación funcional/arquitectónica pertinente.
2. Inspeccionar el tema, componentes y patrones ya existentes.
3. Identificar qué componentes pueden reutilizarse.
4. Proponer cambios acotados y evitar rediseñar funcionalidades no solicitadas.
5. Mantener estados, navegación, persistencia y reglas de negocio intactos cuando el alcance sea visual.
6. No introducir colores, fuentes, dependencias o animaciones nuevas sin justificarlo.
7. Comprobar tema claro/oscuro, tamaños de pantalla y accesibilidad.
8. Actualizar este documento si cambia una regla global.

No copiar clases CSS, Tailwind, Blade, Filament, Livewire, tokens web ni medidas expresadas en rem desde el documento de origen. Traducir las ideas a dp/sp, Compose y Material 3.

### Restricciones de alcance

- Un rediseño visual no autoriza cambios de esquema Room, lógica académica, navegación funcional o persistencia.
- No reemplazar datos reales por mocks.
- No modificar reglas de negocio para facilitar una composición visual.
- No eliminar estados o acciones existentes sin aprobación.
- Si una mejora requiere modificar comportamiento, separarla y solicitar autorización antes de implementarla.

## 15. Checklist de aceptación visual

- [ ] La pantalla respeta la paleta semántica centralizada.
- [ ] La jerarquía tipográfica es clara.
- [ ] El espaciado pertenece a la escala definida.
- [ ] Las tarjetas y superficies tienen una razón funcional.
- [ ] La acción principal se identifica rápidamente.
- [ ] Los estados académicos no dependen solo del color.
- [ ] No hay textos cortados ni controles inaccesibles.
- [ ] Se adapta a teléfono pequeño y grande.
- [ ] Se revisó el modo claro y oscuro.
- [ ] Se respetan las funciones y los datos existentes.
- [ ] Las pruebas o validaciones realizadas se reportan con honestidad.

---

## 16. Decisiones pendientes de UniFlow

Este documento establece reglas de consistencia, pero no inventa una identidad final que todavía no haya sido aprobada.

Antes de fijar valores definitivos, deben decidirse y probarse:

- Color principal de marca y paletas derivadas.
- Si UniFlow tendrá una identidad más académica/institucional o más moderna/tecnológica.
- Si se utilizará tipografía del sistema o una familia local.
- Si habrá ilustraciones propias y qué estilo tendrán.
- Si la aplicación ofrecerá tema claro, oscuro y seguimiento del sistema desde el MVP.

Mientras estas decisiones no estén aprobadas, utilizar los roles predeterminados de Material 3 de forma coherente y mantener todos los valores centralizados.

**Resueltas (#4, 2026-11-29):**
- color principal (azul eléctrico) y paletas clara y oscura (§3.5);
- identidad moderna y tecnológica;
- familia local Plus Jakarta Sans (§4);
- tema claro, oscuro y seguir al sistema con selector (§12);
- sin ilustraciones por ahora (§7.6).
