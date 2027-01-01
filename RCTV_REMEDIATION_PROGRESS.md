# RCTV: progreso

> Este archivo se volvió a crear el 12 de noviembre de 2026. El anterior se perdió cuando se reemplazó
> el contenedor de trabajo (los repos locales con su historial también). El código de la app se
> recuperó de GitHub (`dev`); el del website, de los zips enviados. Lo de abajo resume lo hecho desde
> entonces y lo que queda pendiente.

## Reglas que siguen vigentes

- Nada de llaves, contraseñas ni links con credenciales en el código o en los commits.
- No se hace push ni merge sin permiso (GitHub responde 403 desde aquí: el dueño sube los zips).
- No se cambian firma, keystores ni configuración de publicación sin permiso.
- No se dice que algo funciona en la TV o que el build pasa sin prueba.
- Un chequeo con stubs no es un build de Android.

## App (Android TV)

| Cambio | Estado |
| --- | --- |
| Addons de cada cuenta (website → TV, en orden) | Hecho, sin probar en TV |
| Search: solo Movies y Series de Cinemeta (sin "Popular"), más equipos, ligas y canales | Hecho, sin probar en TV |
| "Creating Your Experience" (logo azul, barra que se llena) | Hecho, sin probar en TV |
| Guía curada del Excel (US/PR, Internacional con países, versiones con cambio automático) | Hecho, sin probar en TV |
| Arreglo del build (`LastPlaybackDiagnostics`) | Hecho; zip RCTV-build-fix |
| Arreglo del build (Seekr: la duración del video venía de un campo que no existe) | Hecho; zip RCTV-build-fix2; falta que el build pase |
| "Customize your experience" (ligas → equipos → canales → series → Finish) | En la TV: sale (confirmado por el dueño) |
| Hero que desaparecía (sus catálogos ya no están en ningún addon instalado) | Arreglado: usa los títulos de las filas; sin probar en TV |
| Canales: se guardan en la TV en cuanto cargan (no solo después de la guía de programas) | Hecho; sin probar en TV |
| Hero: el de la última vez sale al instante (por perfil) mientras cargan los catálogos | Hecho; sin probar en TV |
| Colecciones de banners en tarjetas horizontales 16:9 | Hecho; sin probar en TV |
| Guía: ABC, NBC, FOX, CBS y CW primero, con el logo oficial de cada cadena y la señal de Nueva York (WABC, WNBC, WNYW, WCBS, WPIX) | Hecho en la lista curada; sin probar en TV |
| Perfil de canal: abre al instante (buscar su familia de canales era lento con miles de canales; mismo resultado, ~30 veces más rápido en prueba con la lista real) | Hecho; sin probar en TV |
| Show en vivo → su página abre en la temporada y el episodio que está pasando (Player "More info", Guía y perfil de canal); el episodio se saca de los números de la guía ("(S1, ep 8)", "S01E08") o del nombre al principio de la descripción | Hecho; sin probar en TV |
| Seekr (seekr.tv): fotos del timeline al adelantar/atrasar películas y episodios, con la llave de cada cuenta (website → Services); si Seekr no tiene el título, las fotos propias de la TV | Hecho; chequeo con stubs sin errores; sin probar en TV ni con una llave real |
| Páginas de las ligas ("Couldn't load this league right now"): ESPN dejó de aceptar un rango de días en una sola pregunta (comprobado: un día o un mes sí, un rango no); ahora la página de la liga pide día por día (rangos cortos) o mes por mes (los largos); las filas de Sports dejan de pedir el rango y usan el marcador actual, como ya hacían al fallar; golf y carreras buscan también por su día | Hecho; prueba de la lógica con un ESPN falso (no es un build); sin probar en TV |
| "Creating Your Experience" espera también los programas de la guía (EPG; los juegos buscan su canal ahí) y después busca en TMDB lo que pasa ahora y después en los primeros 40 canales; máximo 3 minutos (antes 25 s); los deportes, máximo 1 minuto. La primera vez puede tardar; después la guía sale guardada de la TV | Hecho; chequeo con stubs y prueba con datos falsos (no es un build); sin probar en TV |
| Canal en vivo (o juego) que no da imagen al abrir: antes se quedaba cargando para siempre (solo había vigilancia después de un reintento); ahora a los 15 s lo abre de nuevo (8 s si el canal tiene otra versión), cada intento espera 12 s y a los 3 intentos dice "Couldn't open … Try again." (~50 s en vez de minutos) | Hecho; sin probar en TV ni compilar |
| Guía: se vuelve a leer cada 6 horas (antes cada 2) y nunca mientras se ve un video (leer la guía grande en la Mi Box puede trabar la imagen); la que ya está sigue saliendo | Hecho; sin probar en TV ni compilar |
| Guía: sin los botones "Manage sources" y "Channels" (el IPTV es el de la cuenta; el logo de cada canal abre su perfil); solo la guía de muestra, sin IPTV, ofrece añadir uno | Hecho; sin probar en TV |
| Después del código de activación ya no sale la página de Nuvio (QR para entrar a una cuenta de Nuvio): va directo a los perfiles | Hecho; sin probar en TV ni compilar |
| Sin Nuvio: todos los textos dicen RCTV en vez de Nuvio (todos los idiomas, ~1,570); Settings → Account ya no tiene la cuenta de Nuvio (solo IMDb; en Light no sale Account); sin "Support Nuvio" ni la política de privacidad de nuvio.tv en About; TorBox pide aprobar "RCTV". Sin tocar: el nombre interno com.nuvio.tv, el User-Agent "Nuvio/…" que reciben los addons y los valores por defecto del build | Hecho; sin probar en TV ni compilar |
| Sports: botón "Hide scores" / "Show scores" en el banner de arriba; con los resultados ocultos no salen en las tarjetas de juegos, el banner, la página del juego ni la del equipo (tampoco quién ganó); se guarda en la TV | Hecho; sin probar en TV ni compilar |
| Caricaturas por mitades (SpongeBob, etc.): (1) si IMDb no contesta en la TV, los segmentos que salieron al aire el mismo día se juntan en un episodio ("Help Wanted / Reef Blower / Tea at the Treedome"), como IMDb; (2) Auto Stream y la lista de fuentes ya no aceptan un archivo de otro episodio: los nombres de los segmentos en el archivo deciden, y un archivo de varios números ("S01E01-E03") solo vale si son los segmentos de este episodio. Probado con ejemplos reales de Torrentio. Phineas and Ferb: solo si IMDb contesta (sus fechas no coinciden) | Hecho; prueba de la lógica (no es un build); sin probar en TV |
| Juegos en inglés: el canal de un juego es de EE. UU. primero (o el canal del proveedor con el nombre del juego), después del Reino Unido, después otro país de habla inglesa; nunca uno en otro idioma (SporTV de Brasil para TNF). También los canales de cada equipo ("NFL | Washington Commanders") durante su juego. La fila Networks del player tiene los canales de la guía aunque el juego se abra desde Sports. Stats del juego: si el servidor de datos manda el resumen sin los jugadores, se lee el de ESPN directo (box score de cada equipo y líderes) | Hecho; sin probar en TV ni compilar |
| Home nuevo (el de toda la app, como el diseño del dueño): banner grande arriba que rota (banners del website para "Home · Banner de arriba", lo que está en vivo, tendencias de TMDB) con el siguiente al lado; Live Now (juegos en vivo, canales favoritos, ABC/NBC/FOX/CBS/CW con lo que pasan), Continue Watching, Recommended for You (TMDB, como lo último que se vio), Browse by Category, Trending on RCTV, Recently Added, Popular on RCTV (TMDB), Favorite Networks (los canales favoritos), Featured Collection (la primera colección del website); banners del website después de cada fila ("Home · …"). Movies & TV se queda con el Home de antes. Light y Kids siguen con el de antes | Hecho; sin compilar ni probar en TV |
| Todo en inglés (la app es de EE. UU.); solo La Liga y la Champions League se pueden ver también en español: en el player, el botón Audio (globo) ofrece English / Español y busca el mismo juego en un canal en español (ESPN Deportes, TUDN, Univision... de EE. UU. primero, después España, después Latinoamérica). Las películas en español no se tocaron | Hecho; sin compilar ni probar en TV |
| Banner de juego del website: PLAY pone el juego en vivo directo (en el canal que lo pasa, como en Sports); si todavía no empieza o ningún canal lo pasa, abre la página del juego | Hecho; sin compilar ni probar en TV |
| Auto Stream elegía 720p casi siempre: la prueba de velocidad se olvidaba a los 15 minutos (después mandaba la adivinanza del Wi-Fi, "lento" → tope de 720p), se medía mientras la app cargaba la guía (leía bajo), contaba el arranque lento de la descarga, y un buffering (aunque fuera del servidor) bajaba el tope por 3 días sin forma de subir. Ahora: la prueba vale un día y se repite cada 6 h sin interrumpir lo que se ve; no cuenta el arranque; el Wi-Fi solo se toma como lento si su enlace es muy débil; un buffering con internet medido de sobra no baja el tope (los topes viejos se borran); un 4K/2K/1080p que la velocidad medida aguanta va antes que un 720p; un 720p nunca se escoge sin esperar a los demás addons en una TV de 1080p o más. 5.1 y el archivo más pequeño siguen primero; los subtítulos no se tocaron | Hecho; 74 pruebas de Auto Stream pasan en un arnés aparte (no es un build de Android); sin compilar ni probar en TV |
| Addon LATAM / LatinoDebrid sin links en novelas: el app solo reconocía esos servidores por el QR del teléfono o por su nombre; los que pone el website (Services) ahora siempre cuentan como LATAM y LatinoDebrid (si no, sus links se descartaban como "no listos en debrid"). Un link de servidor en español que dice solo "Episodio 45" se acepta si es el episodio pedido. En el website, Probar (LatinoDebrid / Addon LATAM) pide links reales (El Señor de los Cielos 1x01 y Coco) y dice cuántos, cuánto tardó y hasta 3 nombres (nunca direcciones). Causa exacta sin confirmar: falta la prueba del website | Hecho; prueba nueva pasa en el arnés aparte (no es un build de Android); sin compilar ni probar en TV |
| El website dice qué servidor es cada addon de la cuenta (AIO Stream Main / IMAX / Extended / Dubbed, Torrentio Real-Debrid / TorBox / Premiumize, LatinoDebrid, Addon LATAM, Otro): lo detecta solo por su manifest y su link, el dueño lo puede cambiar, y va a la TV con el link. El app lo usa por encima del QR del teléfono, así lee, ordena y pide cada link como ese servidor aunque el addon se llame distinto | Hecho; prueba del parser pasa en el arnés aparte (no es un build de Android); sin compilar ni probar en TV |
| Live TV, series: el episodio de TMDB más rápido y más seguido. La guía ahora guarda el número de episodio (episode-num) y el día que salió por primera vez (previously-shown / date) cuando el EPG los trae; con eso un rerun se busca en 1 o 2 pedidos. El título ya encontrado no se busca otra vez, película y serie se buscan a la vez, los datos de la serie se guardan, y los nombres se comparan también en inglés (Part 1 = (1), & = and). Un episodio diario usa el día exacto antes que el de al lado. Si TMDB no contesta, se vuelve a pedir | Hecho; reglas probadas con ejemplos en el arnés aparte (no es un build de Android); sin compilar ni probar en TV |
| Seekr: las direcciones firmadas de Seekr vencen ("exp"); el app las seguía usando 30 min fijos y la película entera, así que las fotos del timeline se podían parar a mitad. Ahora se vuelven a pedir un minuto antes de vencer, y si Seekr no contestó (red, demora) se vuelve a preguntar a los 30 s en vez de nunca. Sin resolver: Seekr no tiene todos los títulos y su beta tiene límite diario por llave (20 películas y 70 episodios, según otra app que lo usa); sin Seekr, las fotos propias de la TV no salen con algunos archivos (Dolby Vision, algunos 4K/MKV en el Mi Box) | Hecho; compila con stubs (no es un build de Android); sin probar en TV ni con una llave real |
| Páginas de ligas con el diseño del dueño (todas las ligas): fondo azul oscuro del Home nuevo; arriba el juego de la semana (los juegos en vivo rotan cada 8 s con puntitos, se detiene cuando está seleccionado) con los logos grandes de los dos equipos, LIVE NOW, score (respeta Hide scores), tiempo, cadena, WATCH LIVE y ADD TO LIBRARY; menú en una barra (Home, Games, Teams, Standings, News, Highlights); filas de Home con el título a la izquierda y raya roja: Live (tarjetas con colores de los equipos, logos, score, cadena, Watch), Schedule (con ‹ semana › debajo del título), Channels (tarjetas anchas de color), Game Replays y Highlights (con su foto). Golf, carreras y peleas siguen con su banner. La cadena de cada juego (FOX, CBS…) sale de ESPN cuando la manda. Sin la lupa del diseño (no hay búsqueda por liga) | Hecho; el archivo nuevo compila con stubs (no es un build de Android); sin compilar ni probar en TV |
| Live TV como YouTube TV: Arriba en pantalla completa abre los controles con la barrita de progreso seleccionada (crece y sale una bolita blanca donde va el canal; izquierda/derecha no la mueven); Arriba otra vez va a la bolita de estadísticas del juego, y si no hay, vuelve a pantalla completa; Arriba en la bolita de estadísticas vuelve a pantalla completa; desde las pestañas, Arriba va a la barrita y Abajo de la barrita vuelve a la pestaña. Un canal sin guía muestra la barrita llena | Hecho; sin compilar ni probar en TV |
| Live TV: al salir del canal y volver a la Guía, el canal sigue sonando y viéndose detrás de la Guía (la Guía se vuelve un poco transparente, más arriba). Es un reproductor pequeño propio (buffer corto por la memoria del Mi Box) que suelta la conexión antes de abrir otro canal (proveedores de una conexión), reintenta una vez si el proveedor tarda en soltarla, se pausa si la app va al fondo y cuenta como uno de los 2 IPTV de la cuenta | Hecho; sin compilar ni probar en TV |
| Live TV: si se sale de la app viendo un canal (botón Home, TV apagada), al volver sigue ese canal. Con la app viva en el fondo: el player vuelve a sintonizar el canal en vivo en vez de quedarse en pausa. Si Android cerró la app: al abrir, el Home nuevo pone el último canal (una vez por arranque, dentro de 12 horas, por perfil, si la Guía todavía lo tiene). Salir del player con Back lo olvida. No guarda nada corriendo mientras la app está cerrada (no gasta memoria) | Hecho; sin compilar ni probar en TV |
| Revisión general (13-nov-2026), "Creating Your Experience": con el Home nuevo la barra se quedaba esperando hasta 3 minutos (el Home nuevo nunca avisaba que ya estaba listo, solo el viejo lo hacía). Ahora avisa apenas llegan sus filas de TMDB (o a los 20 s como máximo) y la pantalla sigue con lo demás (guía, deportes, títulos). El canal que se reanuda al abrir la app empieza después de esa pantalla, no debajo de ella | Hecho; sin compilar ni probar en TV |
| Revisión general: mientras sale "Creating Your Experience", lo que está dando ahora en los primeros canales de la Guía se busca primero en TMDB, y si es una serie también su episodio (al abrir su página ya no sale "Looking for TMDB"); hasta 30 s para esto (antes 20) | Hecho; sin probar en TV |
| Revisión general: la prueba de velocidad que salió baja (menos de 25 Mbps, puede ser la propia carga de la app) se repite a la hora, no a las varias horas; nunca mientras se ve algo | Hecho; sin probar en TV |
| Revisión general: el canal detrás de la Guía usa una superficie de video (más liviana en la TV que la que usan los trailers) | Hecho; sin probar en TV |
| Revisión general, Sports: ESPN ya no acepta pedir varios días juntos (verificado hoy: un rango de días da error, un día solo funciona). Las filas de Sports caían a "solo hoy" y los deportes sin juegos hoy salían vacíos. Ahora cada liga pide hoy y los 2 días siguientes uno por uno (la NFL, por semana, sigue con su semana) | Hecho; sin compilar ni probar en TV |
| "Please Update Your Experience": un día después de la última carga completa (abrir la app con "Creating Your Experience" o el último update), en Home sale un aviso con Update / Later. Update muestra "Updating Your Experience…" con la barra y vuelve a cargar todo: canales y guía del IPTV (leídos de nuevo ya), lo del website (plan, addons, login del IPTV, banners, mensajes), las filas de TMDB del Home y los catálogos de Movies & TV, los juegos y los títulos de TMDB de lo que está dando ahora. La pantalla se va cuando está todo (o a los 2 minutos; lo demás sigue cargando detrás); Back la quita y el update termina detrás. Later vuelve a preguntar en 4 horas. Nunca sale durante un video (solo en Home) | Hecho; sin compilar ni probar en TV |
| IPTV automático: los canales y la guía se vuelven a leer solos cada 3 horas (antes cada 6, y solo al abrir la Guía), solo con la app en pantalla y nunca mientras se ve un video; la guía que está sigue mientras llega la nueva. Ojo: leer la guía grande en la Mi Box puede poner los menús un poco lentos por un rato (por eso antes era cada 6 horas) | Hecho; sin probar en TV |
| Skip Intro: la app ya tenía el botón Skip Intro / Skip Recap / créditos (Settings → Playback, encendido de fábrica), pero en series y películas normales solo funciona si el build trae la dirección de IntroDB (INTRODB_API_URL en local.properties); sin ella solo funcionaba en anime. Ahora, si el build no la trae, usa la dirección pública de IntroDB (introdb.app: leer no pide clave ni cuenta; verificado hoy: Breaking Bad 1x2 devuelve intro 5:14–5:31 y créditos). Solo sale en lo que IntroDB tiene marcado | Hecho; sin probar en TV |
| Sistema de bug report (sin el ícono todavía): lista de 24 problemas (en inglés en la app; es/es-419 traducidos); la persona escoge uno y la app sola junta todo: app y versión, TV (modelo, Android, pantalla, memoria, espacio), conexión (Wi-Fi/cable, velocidad, última prueba), plan, perfil, número propio de la instalación, pantalla actual y las anteriores, lo que se está viendo o se vio (título, IDs, temporada/episodio, sitio y tipo de la fuente, imagen, sonido, subtítulos, errores, pausas por carga, ajustes del player), los últimos momentos de la app, el último cierre/crash y el log propio de la app. Todo texto se limpia: ninguna dirección pasa de su sitio, nunca login/clave/token/correo (probado con 12 casos). Se guarda en el TV y se envía a Sentry (un issue por tipo de problema, cada reporte con su número RC-XXXXXX como etiqueta y el reporte completo adjunto en JSON); Firebase se añade a la misma lista cuando se conecte. Lo que no se pudo enviar se reintenta al abrir la app. La persona ve "¡Gracias! Tu reporte RC-XXXXXX fue enviado" (o "se guardó y se enviará solo"). Para abrirlo, cualquier botón llama a bugReports.open() | Hecho; sin compilar ni probar en TV (el núcleo compiló aparte con piezas de prueba) |
| El reporte de reproducción que ya traía la app ahora también limpia sus líneas internas del player (podían llevar la dirección completa de la fuente) | Hecho; sin probar en TV |
| Bug report, revisado contra cada tipo de problema: ahora dice de qué cliente es (el website le dice al TV el nombre de la cuenta, el dueño y el TV; device-config "report"; nunca se muestra en la app) y cómo fue la última consulta al website. Añadido: Live TV (fuentes: tipo y sitio; guía: canales, programas, hace cuánto cargó, error), Sports (ligas, equipos, juegos, hace cuánto, si ESPN rechaza rangos), addons instalados (nombre, servidor, sitio, activo; nunca su link), Búsqueda (lo buscado y qué devolvió cada catálogo), Favoritos e historial (cuántos y los últimos), cada búsqueda de Auto Stream y de la lista de fuentes (links por addon, cuántos sirven, por qué no los otros, qué escogió) y las llamadas de la app que fallan o tardan más de 4 s (solo el sitio). Lo último que se vio se guarda en el TV aunque se cierre la app. Líneas repetidas se juntan ("×12") | Hecho; sin compilar ni probar en TV |
| Pendiente (necesita permiso): en el build de release los nombres del código salen cifrados en los crashes; para leerlos hace falta el archivo "mapping" de cada build (añadirlo a lo que guarda GitHub Actions es un cambio de la configuración de release) | Sin hacer: pedir permiso |
| Guía de Puerto Rico: los canales de PR que el IPTV deja sin programación toman la guía de TV abierta de San Juan (ZIP 00901; la misma de las guías de TV por código postal, de Gracenote; la página de Channel Master no se pudo abrir desde aquí). Por canal: Telemundo y Telemundo 2 → WKAQ 2.1, Punto 2 TV → 2.2, NBC → 2.3, WAPA → 4.1, Wapa DEPORTES → 4.2, Wipr Canal 6 → 6.1, CANAL TIVA → 8.1, CANAL 11 → Teleonce 11.1, AMERICATEVE → 20.1, CANAL 34 → 34.1. Sin guía abierta: Univision, Mega Tv, Wapa AMERICA, CTNI, ESTRELLA TV Miami, BORICUA TV, CANAL 25, CANAL LA X, CDM, TELENORTE. La lee el TV con el resto de la guía (unas 27 horas); si falla, queda la anterior. Un canal al que el IPTV sí le da programación se queda con la del IPTV | Hecho; probado aparte con datos reales de la guía; sin compilar ni probar en TV |
| Guía nueva del dueño (Excel "RCTV_Guia_Final_6_PR_5_Cadenas_US", 14-nov-2026): categorías Entertainment (166), Movies & Events (25), News & Information (107), Family & Kids (21), Latino (49), Sports (86), Premium (43) e International (igual que antes). Cada canal con su nombre visible y su territorio (US o PR); la Guía empieza con ABC, NBC, FOX, CBS y CW (las de Nueva York). 24/7 borrado (ni en la Guía ni adentro). Las 957 emisoras locales (946 de EE. UU. y 11 de PR) quedan adentro para Sports, igual que juegos, eventos, ligas y PPV. Perfil Kids: Family & Kids. La guía guardada en el TV con la lista anterior se vuelve a cargar | Hecho; probado aparte con la lista real (496 canales en la Guía, 957 locales adentro, 0 de 24/7) y las pruebas de la lista (5 de 5); sin compilar ni probar en TV |
| Página de canal de ABC, CBS, FOX y NBC: una fila con todas sus emisoras locales (ABC 191, CBS 174, FOX 175, NBC 167 en la lista), por estado y ciudad, aunque ya no estén en la Guía | Hecho; probado aparte con la lista real; sin probar en TV |
| Guía de PR (San Juan) con los nombres nuevos: WAPA PR, Telemundo PR, Punto 2 PR, Wapa Deportes PR, TeleOnce PR y WIPR | Hecho; sin probar en TV |
| Home nuevo, como YouTube TV: una fila por categoría de la Guía con sus canales en vivo (Live Entertainment, Live Movies & Events, Live News & Information, Live Family & Kids, Live Latino, Live Sports, Live Premium), cada tarjeta con la imagen del programa (o el logo), el logo del canal en la esquina, LIVE, el programa, su hora y la barra de cuánto va; primero los que tienen programa ahora, hasta 20 por fila; se actualizan cada minuto. Enter pone el canal; mantener apretado abre su página. Van después de Favorite Networks, antes de Popular. Perfil Kids: solo Family & Kids | Hecho; sin compilar ni probar en TV |
| Home, categorías: Live TV → la Guía; Shows → Discover solo con series; News → la página nueva de News; Sports → Sports; Movies → Discover solo con películas; Documentaries → Discover con el género Documentary; Kids → Discover con el género Family | Hecho; sin compilar ni probar en TV |
| Página de News (como la de YouTube TV, con el estilo de RCTV): chips arriba (All, Political news, los canales de noticias principales que estén en la Guía, Finance news, Gossip & entertainment, Crime, Weather; cada uno solo si tiene algo), Picked for you (los shows de los canales de noticias; abre la página del show con sus horarios en la Guía), On now & upcoming (LIVE con su barra roja, fecha, hora y canal) y una fila por canal de noticias. La imagen es la de la guía o la de TMDB; si no hay, el logo del canal. Enter pone el canal (o abre el show); mantener apretado abre la página del canal | Hecho; la lógica probada aparte con una guía de ejemplo; sin compilar ni probar en TV |
| Página de una serie: la temporada que se está viendo tiene un borde blanco y el nombre en negrita, aunque el foco esté en los episodios (antes no se distinguía de las otras) | Hecho; sin probar en TV |
| Error de compilación en GitHub (build fullDebug): `statusLine` estaba dos veces en el paquete de deportes (GameDetailScreen.kt y SportsComponents.kt); se quitó la copia de GameDetailScreen (era igual) | Corregido; falta que GitHub vuelva a compilar |
| Build de GitHub 14-nov-2026: el APK sale (verde); fallaron 9 de 203 pruebas en el paso "solo reporte". Arreglado: (1) MKV: las pruebas esperaban un Cluster vacío y la app ahora pone uno con tiempos (2 pruebas; MatroskaAfrProbeTest pasa 9 de 9 aquí); (2) ESPN: el ESPN falso de las pruebas contestaba también a los servidores de la app (rctv-datos, rctv-ligas, RCTV Core), que se preguntan primero; ahora esos no contestan y se pregunta a ESPN directo, como cuando un servidor está caído (6 pruebas); (3) Reproductor: la lista de dominios de OkHttp no se puede leer en una prueba de JVM (es un archivo de Android); las pruebas usan unas pocas reglas, y en la app, si esa lista no se pudiera leer, las credenciales se quedan en el mismo host en vez de fallar el pedido (2 pruebas) | Hecho; las de ESPN y del reproductor no se pudieron correr aquí (falta OkHttp); falta que GitHub las corra |
| Movies & TV sin hero (banner y fondo) en el build del 14-nov-2026: el hero salía solo de los catálogos de los addons; si ninguno le daba títulos con fondo (o no había catálogos), la página empezaba sin hero. Ahora: (1) si los primeros catálogos no tienen fondos, usa títulos con fondo de cualquier fila de los addons; (2) si aun así no hay, usa los títulos de las filas de TMDB de la misma página (Trending Now primero), con su logo cuando se encuentra | Hecho; no se sabe cuál de las dos causas era en el TV del dueño; sin compilar ni probar en TV |
| Home nuevo con el estilo de Movies & TV (pedido del dueño, 14-nov-2026): el hero grande con el fondo detrás de la página (canales en vivo con foto, títulos con su logo y los banners del website; sin el botón (+) en lo que no es un título), y las filas en este orden: Live Now, Continue Watching (la misma de Movies & TV), Recommended for You, Browse by Category (cuadros e íconos más pequeños), Trending on RCTV, Recently Added, Live Entertainment, Live Movies & Events, Live News & Information, Live Family & Kids, Live Latino, Live Sports, Live Premium, Favorite Networks, Popular on RCTV y Featured Collection. Las tarjetas de películas y series tienen el logo de TMDB en la foto (como Movies & TV); las de canales en vivo, su foto y su logo. Tarjetas del tamaño y el foco de Movies & TV | Hecho; sin compilar ni probar en TV |
| Customize your experience, página Networks (pedido del dueño, 14-nov-2026): ya no muestra los canales del IPTV sino una lista de RCTV de unos 100 networks con su logo normal (los logos que trae la app, como en las páginas de canales), grandes y solos en cada cuadro; categorías Entertainment, News & Information, Sports, Family & Kids, Lifestyle & Food, Latino y Premium; ABC, NBC, FOX, CBS y The CW primero. El orden de las páginas sigue: Leagues, Teams, Networks, Shows. Al terminar, "Creating Your Experience" busca el canal de cada network escogido en el Guide (por su nombre: "FOX" → el FOX del Guide) y lo pone en Favorite Networks; si el Guide no lo tiene, se queda fuera. Sin logo todavía (sale el nombre): CNN en Español, WAPA, WIPR y Teleonce. Con la lista del dueño, 99 de los 102 networks encuentran su canal (no: Univision principal, PBS, MotorTrend) | Hecho; sin compilar ni probar en TV |
| "Creating Your Experience" esperaba como máximo 3 minutos: después de borrar el caché (el Guide guardado está en el caché) o de instalar de nuevo, la primera carga de canales y programas en un Mi Box puede tardar más, y la app abría sin canales. Ahora: espera hasta 10 minutos (solo de seguridad); si los canales no cargan (el proveedor no contestó), los pide otra vez hasta 3 veces; con una cuenta activada cuyo IPTV aún no llegó del website (instalada de nuevo), lo espera hasta 60 s (antes 5 s); deportes hasta 3 min (antes 1) | Hecho; sin compilar ni probar en TV |
| Favoritos de cada perfil guardados en la cuenta (pedido del dueño, 14-nov-2026): deportes y ligas (My Sports), equipos (My Teams), juegos guardados, Favorite Networks (Custom del Guide), el link público de IMDb y si ya hizo "Customize your experience". Otra TV activada con la misma cuenta los baja al abrir el perfil (y no le sale Customize otra vez); un cambio sube en segundos y las otras TVs lo ven en unos minutos. La primera vez en una TV se juntan los de la cuenta y los de esa TV; después gana el último cambio. Nunca sube el login del IPTV ni el inicio de sesión de IMDb (solo su link público). Películas, series, vistos y progreso ya se guardaban (watch-sync). Website: supabase-profile-prefs.sql y la función profile-prefs (hay que correr el SQL y subir la función) | Hecho; lógica de juntar probada aparte (13/13); sin compilar ni probar en TV; SQL y función sin correr |
| Library: el botón Cloud (archivos de los servicios de debrid) ya no sale para nadie; solo para un perfil al que el dueño le prende "Cloud" en el website (Cuentas > la cuenta > Perfiles). El permiso llega con los perfiles en device-config (en unos minutos) y se guarda en la TV; la TV no lo puede cambiar. Website: supabase-cloud.sql (columna cloud_allowed, apagada) | Hecho; sin compilar ni probar en TV; SQL sin correr |
| Al salir del player de un canal en vivo al Guide había un corte (la imagen se iba hasta que el canal volvía a salir detrás). Ahora el player guarda la última imagen del canal al salir (pequeña, 960 px) y el Guide la muestra detrás desde el primer momento, hasta que el canal vuelve a tener imagen ahí; entonces se funde con el video. Si la imagen no se puede leer (superficie protegida o lenta, máx. 250 ms), queda como antes | Hecho; sin compilar ni probar en TV (falta ver en el Mi Box si PixelCopy lee la imagen del video) |
| Sentry y Firebase conectados (pedido del dueño, 15-nov-2026). Sentry: el build de prueba (pr-full-debug-build.yml) ahora usa el secreto SENTRY_DSN de GitHub (proyecto rctv-tv). Firebase: la app trae Crashlytics y Analytics, pero solo se conectan si el build tiene el google-services.json del proyecto RCTV (secreto GOOGLE_SERVICES_JSON, nunca en el repo); sin él, Firebase no hace nada. Crashlytics recibe los crashes y los bug reports (un issue por tipo de problema, con los mismos datos que Sentry). Analytics cuenta las pantallas abiertas y qué tipo de cosa empieza a reproducirse (película, episodio o en vivo); nunca links, servidores, cuentas, logins ni títulos, y sin ID de publicidad ni del aparato. Los dos respetan el interruptor de reportes de crash en Settings. El build release no se tocó (falta el permiso del dueño) | Hecho; sin compilar ni probar en TV; falta el secreto GOOGLE_SERVICES_JSON y ver que lleguen reportes |
| Botón de bug (Report a Problem) en el player, donde dijo el dueño (15-nov-2026): en Live TV, en el menú de los tres puntos, después de Stats for nerds; en películas y series, arriba a la derecha, al lado derecho del engranaje de Settings. Abre la lista de problemas de siempre (el reporte va a Sentry y, si el build está conectado, a Firebase) | Hecho; sin compilar ni probar en TV |
| Página Audio & Subtitles de películas y series (pedido del dueño, 15-nov-2026): las barras "Audio" y "Subtitles" ahora son atajos: Audio abre Audio settings y Subtitles abre Subtitle settings (los mismos del menú Settings). Se llega a cada barra subiendo desde la primera opción de su columna | Hecho; sin compilar ni probar en TV |
| Home (pedido del dueño, 15-nov-2026): estando en el medio o abajo de la página, Back sube hasta arriba y pone el foco en el banner (Play); el siguiente Back abre el menú, como en Movies & TV. Con el menú abierto, Back es del menú | Hecho; sin compilar ni probar en TV |
| Settings > About (pedido del dueño, 15-nov-2026): el logo de Nuvio cambiado por el logo de RCTV, quitado "Made with ❤️ by Tapframe and friends"; abajo solo queda la versión | Hecho; sin compilar ni probar en TV |
| Game center, Stats (pedido del dueño, 15-nov-2026): seguían sin salir los líderes y el box score de cada equipo (como YouTube TV) en un juego de college football. Ahora, si el resumen del servidor de datos no trae los jugadores (aunque traiga la lista vacía o recortada), la app lee el resumen de ESPN directo (máximo una vez por minuto si ESPN tampoco los tiene). Quitada la pestaña Key plays por ahora (quedan Scores y Stats) | Hecho; sin compilar ni probar en TV; la causa exacta no se pudo confirmar desde aquí (ESPN bloqueado en este entorno) |
| Página de cada liga, pestaña Home (pedido del dueño, 15-nov-2026: "está bien pequeño, no se ve"): las filas (Live, Schedule, Channels, Game Replays, Highlights) se dibujan 1.5 veces más grandes, tarjetas y letras; el margen izquierdo queda alineado con el banner. El banner y la barra del menú no cambian | Hecho; sin compilar ni probar en TV |
| Standings de las ligas (pedido del dueño, 15-nov-2026: "¿dónde están los wins y los losses?"): ESPN cambió el orden de sus estadísticas y la app tomaba las primeras cinco (DIFF, GB, L, POS, DIFF). Ahora escoge las columnas por nombre según el deporte: fútbol americano W, L, T, PCT, DIFF; soccer GP, W, D, L, GD, P; hockey GP, W, L, OTL, PTS; los demás W, L, PCT, GB, STRK (MLB sigue con su propia fuente). Si una liga no las trae, queda como antes | Hecho; sin compilar ni probar en TV |
| Página de cada liga, pestañas Games y Teams (pedido del dueño, 15-nov-2026): los juegos ahora son las tarjetas de la página Sports (equipo vs equipo en sus colores, la hora o LIVE, la liga debajo), 3 por fila; los equipos son las tarjetas de My Teams (logo sobre el color del equipo, estrella si es favorito, nombre debajo), 4 por fila. Dejar OK presionado en un equipo lo añade o lo quita, como en My Teams | Hecho; sin compilar ni probar en TV |
| Páginas de las ligas en el color de la app (pedido del dueño, 15-nov-2026): el fondo pasa del azul marino al fondo de la app (#17161B), la barra del menú y las tarjetas al color de contraste de la app (#2B2F37), y el banner de arriba sin el tono azul | Hecho; sin compilar ni probar en TV |
| Canales de las ligas (pedido del dueño, 15-nov-2026: NFL RedZone en la página de la NFL decía "Couldn't open this channel"): los canales sí se buscan en el IPTV por nombre; al abrir uno, ahora se usan las fuentes del IPTV de ese momento (no solo las de cuando abrió la página) y, si su dirección no sale, la copia del Guide o una de sus otras versiones, como hace el Home. Si aun así falla, el log del próximo bug report dice por qué (sin la dirección). La causa exacta no se pudo ver desde aquí | Hecho; sin compilar ni probar en TV |
| App como release con updates (pedido y autorización del dueño, 15-nov-2026): nuevo workflow RCTV Release (.github/workflows/rctv-release.yml; android-release.yml no se tocó). Construye la app real (com.nuvio.tv, fullRelease con R8) firmada siempre con la llave de RCTV (secretos RCTV_RELEASE_KEYSTORE y RCTV_RELEASE_PASSWORD, la crea el dueño en su Mac; nunca en el repo), versión "1.2" -> 1.2.0-beta y número de build 2000 + corrida. Sin "publish": solo los APK para probar. Con "publish": release de GitHub "RCTV Beta 1.2" (prerelease) que el updater de la app encuentra (canal Beta por ser -beta). build.gradle.kts: versionCode/versionName salen de RCTV_VERSION_CODE/RCTV_VERSION_NAME cuando el workflow los da. Firebase solo si el secreto trae com.nuvio.tv | Hecho; sin correr el workflow ni probar el APK release (R8) en TV; falta la llave y los secretos |
| Nombre y logo de la app (pedido del dueño, 15-nov-2026): el ícono, el banner de Android TV (y sus 5 variantes de color del selector de ícono), el ícono de Android 12+ al abrir y los logos dentro de la app (todos los temas) ahora son el logo de RCTV, sin Nuvio. La app release se llama RCTV; la de prueba (debug) "RCTV Test" (era "Nuvio Debug") | Hecho; sin compilar ni probar en TV |
| Programas del Guide con el episodio en el título (pedido del dueño, 15-nov-2026: "Naked and Afraid : Enter the Queen" salía "Not on TMDB" y no se podía añadir): si el título completo no es un título de TMDB, se busca la parte de la serie (antes de " : ", ": ", " - ") y la parte después se usa como nombre del episodio (además del S18 E07 de la descripción). Probado el corte del título aparte | Hecho; sin compilar ni probar en TV |
| Watch From Beginning (pedido del dueño, 15-nov-2026: en el Guide, una película salía "Looking for it…" y después desaparecía, aunque su página sí la tenía): la búsqueda rápida de fuentes por adelantado ya no decide si se ofrece. En cuanto TMDB tiene la película o el episodio, el Guide y el player en vivo muestran "Watch From Beginning" y se puede escoger enseguida; abre la página de fuentes, que las busca todas (como la página del título). Si TMDB no la tiene, sigue saliendo solo Watch Live | Hecho; sin compilar ni probar en TV |
| Perfiles al abrir (pedido del dueño, 15-nov-2026: "entra y sale Profile 1, vuelve a cargar, y así hasta que sale el perfil que es"; peor con VPN): en una TV nueva en la cuenta (instalada o con datos borrados) la app abría con el "Profile 1" de fábrica mientras los perfiles de la cuenta venían del website, y al llegar cambiaban debajo. Ahora espera en "Creating Your Experience" (20 s máximo) a tener los perfiles de la cuenta y el último perfil usado antes de abrir uno; en las TVs que ya los tienen no espera nada. La causa exacta en la TV no se pudo confirmar | Hecho; sin compilar ni probar en TV |
| Cierre al entrar a News (dueño, 16-nov-2026: "Key rctv-account:xtream_…|… was already used"): un canal repetido en la lista o un programa repetido en la guía hacía dos tarjetas con la misma llave en una fila. Ahora cada canal, cada programa y cada tarjeta de cada fila sale una sola vez | Hecho; sin compilar ni probar en TV |
| Library (pedido del dueño, 17-nov-2026): el tipo "Shows" ahora se llama "TV Shows" (en español sigue "Series") | Hecho; sin compilar ni probar en TV |
| Guide, lista Custom (pedido del dueño, 17-nov-2026): muestra todos los canales que la persona puso en favoritos, de cualquier país (antes solo los de Estados Unidos y Puerto Rico; los de International no salían) | Hecho; sin compilar ni probar en TV |
| Detalles de una serie, fila de episodios (pedido del dueño, 17-nov-2026): al enfocar un episodio la página ya no baja la fila ni corta la descripción; solo se mueve lo necesario para que se vea la tarjeta entera con su nombre y descripción (si ya se ve, no se mueve) | Hecho; sin compilar ni probar en TV |
| Continue Watching (pedido del dueño, 17-nov-2026): debajo de cada tarjeta sale el nombre de la serie o película; si es serie, debajo "S1:E3 nombre del episodio"; y al final cuánto falta ("44min remaining"), como Disney+. El logo y la línea de progreso siguen en la foto | Hecho; sin compilar ni probar en TV |
| Detalles de una serie, episodios (pedido del dueño, 17-nov-2026): debajo de la descripción, si ya salió: "Aired: November 15, 2026"; si no ha salido: "45 min · Upcoming" y "Releases November 24, 2026" (sin repetir la duración junto al nombre). Si el add-on pone "Fecha de lanzamiento: ..." en lugar de la descripción, no se muestra (para no repetir la fecha) | Hecho; sin compilar ni probar en TV |
| Player, lista de Episodes (pedido del dueño, 17-nov-2026): al escoger un episodio empieza solo, como cualquier episodio o película (se escoge la mejor fuente igual que para el próximo episodio, sin cuenta regresiva); ya no sale la lista de Streams. Solo si no se encuentra ninguna fuente sale la lista, para poder escoger | Hecho; sin compilar ni probar en TV |
| Player de Live TV, tab "More to Watch" (pedido del dueño, 17-nov-2026): siempre el último tab (después de Networks, o de Episodes cuando hay). Muestra tarjetas como las del Home con títulos escogidos así: primero y más, parecidos a lo que está en el guide ahora (recomendaciones de TMDB de esa película o serie); después, populares del mismo género (géneros de TMDB, o la categoría del guide: Action, Comedy, News...); y parecidos a lo último que se vio en el perfil. Si no sale nada, lo que es tendencia. Al escoger uno abre su página. Nada del resto del player cambió | Hecho; sin compilar ni probar en TV |
| More to Watch (pedido del dueño, 17-nov-2026): una película escogida empieza directo, como cualquier película (con su mejor fuente; si ya se había empezado, sigue donde se quedó). Una serie abre su página. Si TMDB no sabe el IMDb de la película, abre su página | Hecho; sin compilar ni probar en TV |
| Home al entrar al perfil (pedido del dueño, 17-nov-2026): abre arriba, en el banner, aunque el banner llegue después de las filas (antes se quedaba en Continue Watching). Si la persona ya empezó a moverse por la página, no la sube | Hecho; sin compilar ni probar en TV |
| Reproducción que sigue mientras se navega (pedido del dueño, 17-nov-2026, como YouTube TV), primera parte: Back en el player ya no lo para: sigue sonando (canal, película o episodio) y arriba de todas las páginas sale el banner "Now Playing" (logo del canal + LIVE + lo que dan, o póster + título + episodio). Escoger el banner (o Play en el control) vuelve al player sin reiniciar nada (misma posición, audio, subtítulos, velocidad). Un solo player en toda la app: empezar otra cosa para lo anterior primero; en la Guía el canal sigue detrás con el mismo player (no reconecta); los trailers no suenan mientras tanto; al salir de la app se para; cuenta para RCTV Control. No aplica con el motor MPV, con error, ni cuando ya terminó (ahí Back cierra como antes) | Hecho; sin compilar ni probar en TV |
| Ojo de "visto" en las tarjetas (pedido del dueño, 17-nov-2026): al marcar una película como vista en su página, el ojo sale enseguida en sus tarjetas de todas las filas y páginas (Home, Discover, categorías…), con cualquiera de sus IDs ("tmdb:…" o IMDb). Antes había que esperar a que se guardara y sincronizara | Hecho; sin compilar ni probar en TV |
| Check de "en la Library" en las tarjetas (pedido del dueño, 17-nov-2026): al añadir (o quitar) una película o serie de la Library en su página, el check sale (o se quita) enseguida en sus tarjetas de todas las filas y páginas. Además la app aprende los distintos IDs de cada título ("tmdb:…" de las filas de TMDB y el IMDb que carga su página) y los guarda en la TV, así el check y el ojo salen también en tarjetas que usan el otro ID | Hecho; sin compilar ni probar en TV |
| Lista de IMDb (pedido del dueño, 17-nov-2026): en las tarjetas el sello ahora es círculo amarillo con check negro (antes círculo negro con check amarillo). En la página de la película o serie, si está en la lista de IMDb (y no en la Library), el botón de Library sale igual: círculo amarillo con check negro; al escogerlo la añade a la Library | Hecho; sin compilar ni probar en TV |
| Search, fila del guide (pedido del dueño, 17-nov-2026): ahora se llama "Upcoming" (antes "On the Guide"). Cada tarjeta tiene foto: la del guide, si no la de la película o serie en TMDB (por su nombre); si ninguna tiene, el logo del canal en grande | Hecho; sin compilar ni probar en TV |
| Cada cuenta de RCTV Control es solo suya (pedido del dueño, 17-nov-2026, importante): al poner un código en un TV, el TV empieza limpio ANTES de sincronizar nada: se borra lo que tenía (Library, Continue Watching, historial, progreso, IMDb y Trakt conectados, favoritos, búsquedas, canales recientes, filas del launcher, lo acordado con la cuenta anterior, cookies de IMDb). Antes, el TV subía lo que tenía a la cuenta nueva (por eso la cuenta de otra persona salía con lo del Admin). Después baja solo lo de esa cuenta, y lo primero que sale es "Who's watching?" para escoger/nombrar el perfil. En la web cada cuenta ya estaba separada | Hecho; sin compilar ni probar en TV |
| News (pedido del dueño, 17-nov-2026): más pequeño y con el estilo de la app: tarjetas del tamaño y look de las del Home (las filas de canales en vivo), títulos de fila como en el Home, botones de filtro más pequeños. Nada se repite: un programa que sale en una fila de arriba no vuelve a salir abajo (Picked for you, luego On now & upcoming, luego cada canal) | Hecho; sin compilar ni probar en TV |
| Página de cada juego (pedido del dueño, 17-nov-2026, todos los deportes): nuevo look como la imagen que mandó: cajas de vidrio sobre fondo azul noche con luces azul y morada. Arriba el juego (logo y nombre de la liga, logos y nombres de los equipos, VS o el marcador, fecha/hora y estadio, Watch Recap azul). Botones en píldoras de vidrio. Team Comparison en una caja con las primeras 3 estadísticas y barras que se juntan en el medio; al escogerla se abre completa (y se recorre con el control) y se cierra otra vez. Debajo, una caja por cada parte de cada equipo (jugadores: pases, carreras, recepciones, defensa…; en baloncesto los jugadores), cada una se abre igual. En vivo se actualiza cada minuto | Hecho; sin compilar ni probar en TV |
| Menú de la versión Light (pedido del dueño, 17-nov-2026): en este orden Home, Search, Library, Settings, y repartidos a lo largo del lado (más espacio entre ellos) en vez de todos juntos. Mismo menú y mismo estilo; Full no cambia | Hecho; sin compilar ni probar en TV |
| PlayIMDb como fuente de último recurso: solo ese plugin (del repositorio All-in-One-Nuvio), integrado en la app aparte de los plugins de Settings; corre en su propio hilo sin esperar a los demás, empieza a buscar si en 1,5 s no ha llegado nada y se detiene en cuanto aparece algo; si todo termina vacío, sus streams salen enseguida bajo el nombre RCTV (sin mostrar el nombre de la fuente); el script se guarda en la TV y se renueva una vez al día; solo versión full | Hecho; sin compilar ni probar en TV |
| Último recurso ampliado para series en inglés (incluidas las de los networks de EE. UU.) y películas: además de PlayIMDb, VidEasy, VidLink y VidSrc (del mismo repositorio All-in-One-Nuvio), que buscan por el ID de TMDB; los cuatro corren a la vez, cada uno en su hilo, y lo que cada uno encuentra sale apenas lo tiene, bajo el nombre RCTV (sin mostrar los nombres de las fuentes); siguen sin correr si otra fuente ya encontró algo | Hecho; sin compilar ni probar en TV |
| PIN de perfil desde la TV: con una cuenta RCTV, el PIN se pone, se cambia, se quita y se revisa en RCTV Control (antes iba al servidor de Nuvio, que las cuentas RCTV no usan, y por eso fallaba al confirmar); vale en todas las TVs de la cuenta; la TV recuerda qué perfiles tienen PIN para pedirlo desde que abre la app; el website puede cambiarlo o quitarlo; el servidor guarda solo la huella (bcrypt) y espera 60 s tras 5 intentos malos (supabase-profile-pin.sql probado en un Postgres local) | Hecho; sin compilar ni probar en TV |
| Catch-up (repetición) del IPTV: la app lee qué canales graba el proveedor Xtream (tv_archive y sus días) y, en esos canales, el reproductor en vivo tiene la pestaña Catch Up junto a Networks con los programas grabados, del más nuevo al más viejo (el que está en vivo dice "Start over"); al escoger uno se reproduce la grabación del proveedor como un show (pausa, atrás y adelante), sin entrar a Continue Watching y contando como TV en vivo para los límites de la cuenta; la dirección se arma con la cuenta del IPTV sin escribirla nunca en los registros | Hecho; sin compilar ni probar en TV |
| Catch-up como DVR de YouTube TV: en el Guide, el iconito de catch-up al lado del nombre de los programas grabados (nada más cambia); al abrir un canal grabado con el programa empezado pregunta "Watch From Beginning" o "Watch Live"; la barra del tiempo va para atrás y para adelante por la grabación (más rápido si se deja presionado; arranca de ahí al soltar o con OK), muestra la hora y cuánto va detrás del vivo, y "Go Live" vuelve al vivo; al pausar el vivo y seguir, sigue desde donde se pausó; al llegar al final de la grabación vuelve al vivo solo (o sigue con la próxima parte); la grabación se pide al proveedor con su propia hora (zona del servidor); en el Home, la fila "Catch Up" con los programas grabados de los canales que el perfil ve, que se ponen desde el principio en su canal | Hecho; sin compilar ni probar en TV |
| Películas largas aceptan archivos grandes: el límite de tamaño sube a 20 GB pasadas las 2 h 30 min, 30 GB pasadas las 3 h y 40 GB pasadas las 3 h 30 min (las cortas y los episodios siguen igual); si ningún archivo de la película cabe en el límite, se ofrecen sus archivos más grandes en la lista de fuentes y en la del reproductor en vez de nada (nunca otra película del mismo nombre); pruebas unitarias añadidas y ajustadas | Hecho; sin compilar ni probar en TV |
| Arreglo de compilación: XtreamClient usaba "in" sobre un ConcurrentHashMap (Kotlin lo rechaza); ahora containsKey. El build de PR Full Debug falló solo por esto | Hecho; sin compilar ni probar en TV |
| Banner de Now Playing: al salir del reproductor con Back el programa sigue sonando detrás (antes se pausaba como si la app se fuera a segundo plano); desde el banner, Abajo vuelve al lugar de la página donde estaba (y Izquierda/Derecha nunca se quedan trabadas) | Hecho; sin compilar ni probar en TV |
| Now Playing como YouTube TV: una barra negra a lo ancho arriba con el programa o la película corriendo detrás (oscurecido) y oyéndose; el logo del canal a la izquierda y el nombre en el medio, que se pone blanco al subir; OK o Play lo abre otra vez sin empezar de nuevo; las páginas empiezan debajo de la barra (en la Guía, el video sigue detrás de la Guía) | Hecho; sin compilar ni probar en TV |
| Episodios: la línea "Aired:" más separada de la descripción, y la descripción con un poco más de espacio entre líneas | Hecho; sin compilar ni probar en TV |
| Estabilidad: Home ya no baja las grabaciones (Catch Up) mientras se ve un canal o una película, ni en ráfaga (un canal a la vez, unos segundos después de abrir Home); cada lista de grabaciones se guarda 5 minutos y la usan Home y el reproductor; el reproductor en vivo ya no se redibuja entero cada 20 segundos (solo cada minuto) y el reloj del DVR corre cada segundo solo cuando estás atrás del vivo o moviendo la línea de tiempo; las grabaciones del canal se piden 2 segundos después de salir los controles | Hecho; sin compilar ni probar en TV |
| Fluidez: el reproductor (películas, series y canales) ya no se redibuja entero dos veces por segundo (solo mira si es en vivo, no la posición); la medición de memoria (que lee todo el mapa de memoria cada 10 s y frena los demás hilos) queda solo en la app de prueba; las filas en vivo de Home se calculan fuera del hilo de la pantalla, solo mientras Home se ve (no mientras ves un canal o una película) y paran de buscar cuando la fila se llena | Hecho; sin compilar ni probar en TV |
| Now Playing: la barra de arriba es negra, sin el video del juego detrás (solo se oye), con el logo a la izquierda y el nombre en el medio (blanco al subir); al bajar por Home la barra se va hacia arriba y la página sube con ella, y vuelve al regresar al principio de Home | Hecho; sin compilar ni probar en TV |
| Now Playing: el juego (o la película) se ve solo dentro de la barra de arriba, oscurecido detrás del logo y el nombre; debajo de la barra se ve Home normal, sin el video (antes el video se salía de la barra y tapaba la parte de arriba de Home) | Hecho; sin compilar ni probar en TV |
| Now Playing: al volver arriba en Home (Back), la barra con el canal vuelve a salir; antes, al regresar la barra la página se corría un poquito y eso la volvía a esconder. Ahora se esconde solo cuando Home baja más de 96 dp | Hecho; sin compilar ni probar en TV |
| Subtítulos: al salir de la película (sigue en Now Playing), navegar la app y volver a ella, los subtítulos del addon siguen saliendo; antes la pantalla nueva no tenía la marca del subtítulo y se saltaba cada línea | Hecho; sin compilar ni probar en TV |
| Now Playing solo si está corriendo: si la película, la serie o el canal está en pausa al salir con Back, se cierra normal (sin barra arriba) y queda en Continue Watching; si está corriendo, sigue arriba como antes | Hecho; sin compilar ni probar en TV |
| Now Playing: dejar presionado OK sobre el nombre en la barra (cuando está blanco) cierra lo que corre detrás y la barra se va; la película o serie queda en Continue Watching donde iba; OK normal la sigue abriendo | Hecho; sin compilar ni probar en TV |
| Reproductor en vivo, pestaña Episodes: escoger un episodio lo pone a correr enseguida (Auto Stream, como cualquier episodio), sin pasar por su página; la página abre solo si no se puede ubicar la serie | Hecho; sin compilar ni probar en TV |
| Reproductor de series: los episodios salen en una fila abajo, como en Live TV (temporadas arriba, tarjetas con foto, "Playing" en el que está corriendo, barrita de lo visto), en vez del panel grande al lado; escoger uno lo pone enseguida. Los botones e íconos del reproductor no cambiaron | Hecho; sin compilar ni probar en TV |
| Episodios en la fila de abajo (series y Live TV): debajo del nombre dice "Aired: fecha" (en español "Estrenado: fecha"), un poquito separado | Hecho; sin compilar ni probar en TV |
| Stats del juego en vivo: el panel abre con el foco en las pestañas de arriba (Scores, Stats) y Izquierda/Derecha las cambia enseguida, también desde una tarjeta; Key plays sigue escondido | Hecho; sin compilar ni probar en TV |
| Guía del IPTV: se actualiza sola cada hora (antes cada 3) y, cada 10 minutos, la app le pregunta al proveedor solo por sus canales de eventos (PPV, peleas, juegos de las ligas); si aparece uno nuevo, la guía se vuelve a leer enseguida. Nunca mientras se ve un video: espera a que pare | Hecho; sin compilar ni probar en TV |
| Recaps solo oficiales: en las ligas con canal propio, el video tiene que ser de ese canal (su handle y su nombre); en las demás, solo canales con el nombre exacto de una liga, cadena o equipo oficial (nunca "NBA Central", "Lakers Nation" ni canales de fans); el recap completo (full/extended highlights, 4–25 min) va antes que un clip corto | Hecho; sin compilar ni probar en TV |
| Watch Recap más rápido: el recap de un juego terminado se busca solo apenas abre la página del juego (con los nombres completos de los equipos); al darle Watch Recap sale enseguida si ya se encontró, o espera solo lo que falte | Hecho; sin compilar ni probar en TV |
| Live TV: mientras se ve un canal o un video, la app no le pregunta nada al proveedor del IPTV (ni los canales de eventos): solo el stream usa su servidor | Hecho; sin compilar ni probar en TV |
| Live TV: si TMDB no contesta (red, TMDB ocupado), el reproductor ya no dice "Not on TMDB" ni pierde la pestaña Episodes: sigue en "Looking up" y vuelve a preguntar (2 s, 6 s, 15 s, 40 s); si nunca contesta, no dice nada | Hecho; sin compilar ni probar en TV |
| Películas y series con número de TMDB (las filas de TMDB de Movies & TV): a los servidores que solo aceptan IMDb (Torrentio, AIO Stream…) y a los de subtítulos se les pregunta con su número de IMDb; antes se las saltaban y solo contestaban los de último recurso (Blue Ruin: 2 fuentes en 720p) | Hecho; sin compilar ni probar en TV |
| Now Playing: la barra de arriba ya no se esconde al bajar en Home; está siempre en todas las páginas y cada página completa debajo, sin moverse (al esconderse, Home se quedaba corrido, con el hero cortado y sin poder subir) | Hecho; sin compilar ni probar en TV |
| Now Playing (como YouTube TV): en Home y Movies & TV la barra de arriba se va al bajar del banner y vuelve al subir otra vez al banner; al volver, la página regresa completa hasta arriba (banner entero) y se puede subir a la barra. Decide dónde está el foco, no cuánto bajó la página, así que no se vuelve a quedar escondida ni cortada. En las demás páginas la barra sigue fija arriba | Hecho; sin compilar ni probar en TV |
| Now Playing: desde lo más alto de cualquier página, Arriba llega a la barra, también donde la página misma no dejaba subir (los botones de una serie o película, como Resume en black-ish). Arriba se mueve en la página como siempre y solo cuando ya no hay nada más arriba va a la barra | Hecho; sin compilar ni probar en TV |
| Películas y episodios: si la imagen se queda pegada mientras sigue corriendo (el sonido y el tiempo siguen), se arregla sola en unos 3 segundos: primero vuelve a arrancar la imagen desde donde va (sin saltarse nada) y, si se vuelve a pegar, rehace el decodificador de la imagen. Pasaba al volver al player desde la barra de Now Playing y al darle para atrás o para el frente. Hasta 3 veces seguidas; no aplica a canales en vivo (tienen su propio vigilante), al motor MPV ni con tunneling | Hecho; sin compilar ni probar en TV |
| Recaps de YouTube: se veían a tirones (la imagen se adelantaba y volvía). Ahora se escoge la imagen que una caja de TV pone suave, como la app de YouTube: máximo 1080p, primero 60 fps y H.264, después VP9, y AV1 solo si no hay otra cosa desde 720p (antes se cogía la más grande, 1440p o 4K, en cualquier formato). Además el recap a pantalla completa se dibuja directo a la pantalla (SurfaceView, como el player de películas) en vez de pasar por el dibujo de la app (TextureView). Los trailers dentro de las páginas siguen igual, también con máximo 1080p | Hecho; sin compilar ni probar en TV |
| Now Playing: al dejar OK pegado en la barra para cerrar lo que suena, al soltar ya no se oprime el banner (hero) de abajo. El resto de ese mismo OK (mientras sigue pegado y al soltarlo) no le llega a la página; el próximo OK funciona normal | Hecho; sin compilar ni probar en TV |
| Sports más rápido: la primera vez que se abre enseña enseguida los juegos que ya cargó la pantalla "Creating Your Experience" (antes decía Loading mientras volvía a cargar todas las ligas) y después carga los suyos por detrás. Si se vuelve a abrir antes de 2 minutos con los mismos equipos, ya no recarga todas las ligas al entrar (se actualiza solo mientras hay juegos). Los Sports Talk encontrados se guardan 6 horas (antes eran 10 búsquedas en TMDB cada vez que se abría) | Hecho; sin compilar ni probar en TV |
| Cambiar de página más rápido: la transición de una página a otra dura 200 ms en vez de 350 ms (es el mismo desvanecido, solo que más rápido, y la caja de TV pasa menos tiempo dibujando dos páginas a la vez) | Hecho; sin compilar ni probar en TV |
| Página de una serie: se puede ver cualquier temporada mientras algo se reproduce. Mientras el episodio seguía en la barra de Now Playing, cada vez que se guardaba su progreso (cada pocos segundos) la página volvía a su temporada y no dejaba ver las otras (ej. Doc, Season 2). Ahora solo cambia de temporada sola cuando cambia el próximo episodio (se terminó uno), y si la persona escoge una temporada, la página ya no la devuelve a la del episodio que se vio | Hecho; sin compilar ni probar en TV |
| Live TV, botón CC (como YouTube TV): al darle OK se ponen los subtítulos de una vez (los del canal en inglés primero, si no el primero que tenga) y otro OK los quita; la fila de abajo sigue enseñando cuál está puesto y Edit style. Un canal sin subtítulos: OK baja a la fila como antes | Hecho; sin compilar ni probar en TV |
| Live TV, More to Watch con deportes: si lo que se ve es un juego, un evento o un canal deportivo, primero salen los canales con juegos y deportes en ese momento (los de la misma liga primero, por ejemplo otro juego de NFL, NFL RedZone o NFL Network; después los del mismo deporte; después los otros eventos en vivo), luego películas y series de ese deporte de TMDB (ej. tenis: películas y series de tenis) y después lo de siempre. Escoger un canal lo pone ahí mismo, como en Networks. Con lo que no es deporte sigue igual | Hecho; sin compilar ni probar en TV |
| Player de películas y series: dejar OK pegado en el botón CC sincroniza otra vez los subtítulos que están en pantalla (como apagarlos y volver a ponerlos, sin entrar al menú): busca de nuevo su desfase con el sonido de la película, sin la espera inicial. Los subtítulos que vienen dentro del archivo se vuelven a poner tal cual | Hecho; sin compilar ni probar en TV |
| VOD del IPTV (Xtream Codes) como última opción de todas: si ninguna fuente (AIO Stream, Torrentio, LatinoDebrid, Addon LATAM, plugins ni las de último recurso) tiene la película o el episodio y el IPTV sí, lo pone de ahí. No se ve en la app. La lista de películas y series del IPTV se guarda una vez al día en un archivo pequeño (solo nombres e ids, sin usuario ni clave), leída mientras baja; se busca por el id de TMDB/IMDb cuando el IPTV lo trae y si no por el nombre en inglés y el año; los episodios se piden solo de la serie encontrada. Solo versiones en inglés (las marcadas ES, LAT, Latino, etc. se dejan fuera). Sale con el nombre de la app, nunca el del IPTV | Hecho; sin compilar ni probar en TV |
| Subtítulos que no sincronizan (hechos para otra versión del episodio, ej. black-ish): la app compara hasta 20 archivos del mismo idioma de todas las fuentes de subtítulos con las voces del episodio y pone el que sí cuadra. Si el que está puesto no sincroniza, vuelve a probar los otros con lo que ya escuchó y cambia al que sincroniza (antes lo dejaba como estaba). Con OK pegado en CC los compara todos otra vez | Hecho; sin compilar ni probar en TV |
| Aviso "The app closed because of an error" sin detalle (CRASH Java, importance 300): era el proceso aparte que escucha el sonido para sincronizar subtítulos (":speech"), que está separado justamente para que si falla la app siga. Ya no se enseña como si la app se hubiera cerrado (solo cuenta el proceso principal), y el error de ese proceso ahora se guarda con su detalle para los reportes de bugs | Hecho; sin compilar ni probar en TV |
| Más detalle en los errores: si falla la parte aparte de los subtítulos (o la de las fotos de la línea de tiempo), al abrir la app sale una vez "A part of the app had an error (the app kept working)" con su error completo: qué estaba haciendo (ej. leyendo el sonido desde X s), cuánta memoria usaba y dónde falló. Los avisos del sistema ahora dicen también qué parte se cerró (process). Todo se guarda también para los reportes de bugs | Hecho; sin compilar ni probar en TV |
| Todas las cajitas (Shield, Mi Box, TCL): la parte aparte que lee el sonido para sincronizar subtítulos y la que saca las fotos de la línea de tiempo ya no se caen con un error grave (por ejemplo, quedarse sin memoria con un archivo 4K grande): ese intento se salta, la siguiente vez se vuelve a abrir el archivo, y el error se guarda con su detalle para el aviso y los reportes | Hecho; sin compilar ni probar en TV |
| IPTV 4K: en una caja con poca memoria (Mi Box) el colchón de un canal en vivo ahora se limita a 48 MB (unos 15 s de un canal 4K, los 30-60 s completos de uno HD) en vez de forzar 30 s, que en 4K son 55-95 MB, casi toda la memoria de la app. Las cajas con memoria (Shield) siguen igual | Hecho; sin compilar ni probar en TV |
| IPTV y sus conexiones (No IP Lock, pero con límite de conexiones): una película o episodio del catálogo del IPTV (la última opción) ahora cuenta como IPTV en el límite de la cuenta (2 a la vez), también en la barra de Now Playing, y la sincronización de subtítulos ya no abre una segunda conexión para leer su sonido (usa el sonido que suena). Las fotos de la línea de tiempo ya no la abrían | Hecho; sin compilar ni probar en TV |
| Live TV: en Quality, un canal que el proveedor tiene en varias calidades (4K, 1080p...) las muestra todas, de mayor a menor, como YouTube TV; Auto se queda con la versión de la Guía y cambia sola si falla; se puede escoger una más alta o más baja a mano | Hecho; sin compilar ni probar en TV |
| Live TV: el buffer de los canales vuelve a ser como antes (se quitó el límite de 48 MB en cajitas pequeñas que vino en la actualización tras la cual todos los canales se quedaban cargando); el catálogo de películas y series del IPTV no se descarga mientras algo se está viendo | Hecho; sin compilar ni probar en TV |
| Live TV: cuando el servidor del IPTV manda el video a cuentagotas (las estadísticas del dueño: 0.4-1.2 Mbps, ~25 s parado, y la conexión nueva trajo 41 s de golpe), la app abre una conexión nueva a los 5 s en vez de 25 s; y si ve que el video se está acabando mientras todavía se ve, reconecta antes de que se pare (una vez por minuto como máximo) | Hecho; sin compilar ni probar en TV |
| Live TV: el episodio que está dando se enlaza con TMDB aunque la guía ponga los números dentro del nombre ("S07 E27 Search Committee") o use otra numeración que TMDB (The Office: 27 episodios en la temporada 7 contra 26); si TMDB tiene el episodio en partes, escoge la más cercana al número de la guía (E27 → 26, Search Committee (2)) | Hecho; sin compilar ni probar en TV |
| Live TV Guía (como YouTube TV): los programas ya no tienen la hora dentro (sigue en el panel de la derecha) y la cuadrícula es una sola pieza, con los programas y canales separados por una línea fina (2 dp) en vez de cajas redondeadas separadas; colores, logos, alto de las filas, encabezado y panel derecho iguales | Hecho; sin compilar ni probar en TV |
| Live TV Guía: el logo (o programa) seleccionado se ve completo con su borde blanco; la fila de abajo y los programas de al lado ya no lo tapan (se dibuja encima) | Hecho; sin compilar ni probar en TV |
| Live TV: un programa cuyo nombre en la guía es otro nombre del título en TMDB ("The Expendables 4" es "Expend4bles") se enlaza: si ninguno se llama exactamente así, se revisan los otros nombres de los primeros resultados de TMDB | Hecho; sin compilar ni probar en TV |
| Live TV: el panel de un programa (Watch Live / Watch From Beginning) vuelve a ocupar toda la pantalla, por encima del mini player (que se queda igual, debajo), en la Guía y en la página del canal | Hecho; sin compilar ni probar en TV |
| Aviso de error del proceso ayudante (:speech, Shield después de instalar 1.9): su registro de errores empieza en cuanto arranca ese proceso (attachBaseContext), para que la próxima vez diga el error exacto; y un cierre suyo justo al instalar una versión nueva (2 min antes a 1 min después) no se enseña, porque lo cerró la actualización | Hecho; sin compilar ni probar en TV |
| Películas: los tiempos de créditos (Skip Credits / Skip to Post-Credits) se usan solo si cuadran con el largo del archivo; si son de otra versión (Gladiator extendida 2:50:56 mostraba el botón a 2:28:51, los créditos de la versión de cines) no salen, ni el botón ni las recomendaciones del final antes de tiempo | Hecho; sin compilar ni probar en TV |
| Aviso de error: cuando la app se cierra por falta de memoria (OutOfMemoryError sin detalle, cajita en Roma), el aviso añade las notas de la sesión: en qué pantalla estaba, qué se veía y cómo estaba la memoria, para saber qué la llenó | Hecho; sin compilar ni probar en TV |
| Aviso de error: si la cajita se apagó o se reinició con la app abierta (arrancó de nuevo después de las últimas notas de la app), ya no sale "The app closed because of an error", porque la app no se cerró (Mi Box en Roma, 25 nov) | Hecho; sin compilar ni probar en TV |
| Aviso de error: salir de la app o que la cajita se duerma (se apaga con la TV) se anota al instante y no en cola, para que no quede como "en pantalla" si la cajita se duerme antes; con la pantalla apagada cuenta como fuera de la app. Ya no sale "The app closed because of an error" al volver a encender (Mi Box en Roma, 25 nov, 14:22) | Hecho; sin compilar ni probar en TV |
| Deportes, resumen de un juego: si el canal de la liga no tiene el resumen (Champions: TUDN), se busca en YouTube, solo canales oficiales (cadenas, el canal del equipo: Real Madrid); el fútbol también en inglés al final; y un club conocido por sus letras ("PSV Eindhoven" → "PSV") se reconoce en el título (Real Madrid 5-1 PSV, 24 nov) | Hecho; sin compilar ni probar en TV |
| Player en vivo, panel de Scores (como YouTube TV): OK en otro juego que se está jugando lo pone en el canal que lo da, a pantalla completa (como desde Sports); si ningún canal lo da, lo dice. El juego que ya se ve y los que no están en vivo no hacen nada | Hecho; sin compilar ni probar en TV |
| More to Watch en un juego: primero los canales con los otros juegos de la misma liga que se están jugando (los otros partidos de la Champions, como en Sports), luego los canales de deportes, luego películas y series del deporte. Se reconoce "UCL"/"UEL" y un canal de evento con nombre de juego ("UCL: Lille vs. Bayern") | Hecho; sin compilar ni probar en TV |
| Discover: solo títulos cuyo idioma original es inglés (de EE. UU., Reino Unido o cualquier país) y los de España en español (unos pocos en cada tanda, repartidos entre los de inglés); nada de otras películas internacionales. Los menús y la página quedan iguales; aplica a películas y series | Hecho; sin compilar ni probar en TV |
| Live TV, juego de La Liga o Champions: la opción de idioma (Español) sale solo si el IPTV tiene la transmisión en español (se busca 5 s después de empezar el juego, con la guía ya cargada); antes salía siempre y si no había, no cambiaba. (El cambio de empezar en la mejor versión hasta 1080p se quitó a pedido del dueño: los canales empiezan como antes.) | Hecho; sin compilar ni probar en TV |
| Siguiente episodio automático: si en el tiempo de espera (10 s) no aparece una fuente que sirva (desde lejos las fuentes tardan más, y la primera en contestar puede no tener ninguna buena), sigue buscando hasta que contesten todas (hasta 30 s más) y empieza en cuanto llega una buena; la lista de Sources sale solo si ninguna sirve (NCIS S18E6 desde Italia) | Hecho; sin compilar ni probar en TV |
| Página nueva "What to Watch?" en el menú (después de Movies & TV; en Light entre Search y Library; no sale en perfiles Kids): inicio con la ruleta y 6 estados de ánimo rápidos, página "Tune Your Roulette" (ánimo, hasta 2 géneros, formato Quick Movie / Movie / TV Shows sin horas, idioma inglés / español / ambos) y resultado con fondo, % de coincidencia, logo, datos, Play Now, Spin Again y + My List, con confeti. Solo películas y series en inglés o en español (España y Latinoamérica), que no estén vistas, empezadas ni en la librería; Quick Movie = menos de 1 h 30 min, Movie = 1 h 30 min o más. No cambia nada más de la app | Hecho; sin compilar ni probar en TV |
| What to Watch?: el resultado usa el backdrop de TMDB y el logo de TMDB igual que el resto de la app (logo en inglés primero, después en español; si no hay logo, el nombre); nuevo estado de ánimo "💎 Hidden Gems" (películas y series poco conocidas pero bien calificadas: pocas votaciones en TMDB, sin documentales ni reality); la fila de imágenes de abajo trae títulos distintos cada vez y cambia sola cada 8 segundos; la ruleta no repite títulos ya mostrados mientras la app está abierta | Hecho; sin compilar ni probar en TV |
| What to Watch?: la ruleta busca en todo el catálogo de TMDB, no solo en las más populares: cualquier página (hasta la 500), en un orden al azar (popularidad, mejor calificadas, más votadas, más nuevas, taquilla) y la mitad de las veces dentro de una década al azar; nunca repite un título ya mostrado, ni siquiera después de cerrar la app (recuerda los últimos 3,000; solo si los filtros no dejan nada más vuelve a uno ya visto); la fila de abajo saca títulos de hasta 20 páginas distintas; el giro dura 1.2 s | Hecho; sin compilar ni probar en TV |
| Live TV: cuando un canal se traba y la app cambia sola a la otra versión del mismo canal, ya no sale la pantalla de carga con el logo: se queda la última imagen congelada (mismo tamaño y zoom) con la ruedita pequeña de siempre hasta que la otra versión enseña su imagen; si tarda más de 10 s, vuelve la pantalla normal de carga. No cambia cuándo cambia de versión, cuánto video guarda, cómo conecta ni la reconexión normal; solo ExoPlayer (con mpv y al escoger la calidad a mano queda igual) | Hecho; sin compilar ni probar en TV |
| Deportes: al darle a un juego de NFL, NBA, MLB o NHL (solo esas cuatro ligas; los demás deportes quedan como antes) el canal sale en este orden: 1) un canal nacional de EE. UU. que lo esté dando; 2) un canal local de EE. UU. (primero los de las ciudades de los dos equipos, p. ej. "CO | Denver ABC KMGH"; también cuando su guía dice solo "NFL Football" a la hora del juego, o la estación que ESPN nombra); 3) los canales de equipos del playlist (NFL Teams, NBA Teams...); 4) los canales con el nombre del juego (Game Pass, eventos); 5) solo si no hay nada en EE. UU., otro país (Canadá, Reino Unido). Los canales de apuestas y de comentarios (Sports Grid, VSIN) y los programas sobre el juego ("Gameday", "Countdown", apuestas) ya no cuentan como el juego. More to Watch, viendo esas cuatro ligas, tampoco pone canales de otro país si hay de EE. UU. | Hecho; sin compilar ni probar en TV |
| Deportes: el mismo orden de EE. UU. de NFL, NBA, MLB y NHL ahora también vale para la NCAA: fútbol americano universitario, baloncesto universitario (hombres y mujeres) y béisbol universitario. Para todas esas ligas el juego sale siempre en inglés: nunca un canal en español, aunque sea de EE. UU. (Univision, UniMás, Telemundo, Galavisión, TUDN, Universo, ESPN Deportes, Fox Deportes, Estrella, Azteca, "Latino", "en Español", ni los de Puerto Rico); antes un canal en español marcado como de EE. UU. pasaba como si fuera en inglés (p. ej. Florida en Florida State, que daba ABC, abrió "CA | San Francisco Univision 14 KDTV"). More to Watch, viendo esas ligas, tampoco pone canales en español si hay de EE. UU. en inglés. Los demás deportes (Liga MX, fútbol, etc.) quedan como antes | Hecho; sin compilar ni probar en TV |
| Deportes: al darle a un juego en vivo, si la guía del proveedor no nombra el juego, la app busca enseguida el canal de la cadena que ESPN dice que lo da (FS1, ABC...), en vez de esperar hasta 12 s a que termine de cargar o de recargarse la guía; solo espera cuando tampoco está ese canal. Si la guía ya está cargada y no lo tiene, no la revisa dos veces. No cambia cómo carga el canal ni la guía (solo la búsqueda del juego) | Hecho; sin compilar ni probar en TV |
| Cierre solo al abrir la app (Mi Box, 28-nov, "system exit" en Home a los 12 s; guía de 13 h: 8,804 canales y 134,396 programas; Java ~172 de 224 MB): (1) una guía vieja que se va a recargar guarda solo lo que dan ahora y en las próximas 4 h (al leerla del TV y al empezar una recarga), así nunca hay dos guías completas en memoria; en la prueba aparte quedaron 26,412 de 132,060 programas; (2) al abrir la app, la guía vieja se recarga un minuto después (no a la vez que Home) y no si ya hay un canal o video puesto (se recarga cuando no se vea nada); (3) abrir un juego ya no recarga la guía vieja. No cambia cómo conecta ni carga un canal. Si el proveedor falla en la recarga, la guía queda con las próximas 4 h hasta la siguiente | Hecho; sin compilar ni probar en TV |
| Sentry RCTV-TV-2 (Mi Box, 1.9.0-beta, 28-nov 22:56 UTC): el cierre al abrir fue un fallo nativo (SIGSEGV) dentro del decodificador de imágenes de Android 9 (SkCodec::getPixels en libhwui), mientras Home cargaba fotos; no fue memoria (TV con 678 MB libres). Sentry no dice qué foto: ahora cada foto que empieza a decodificarse deja una nota en Sentry (de dónde viene: TMDB, ESPN, servidor de logos, logo de la app por nombre u "otro sitio"; tipo, tamaño pedido y decodificador; nunca la dirección), así el próximo cierre dice cuál fue. Sin arreglo de la causa todavía (no se sabe la foto). RCTV-TV-1 ("Key ... was already used", 17-nov) ya estaba arreglado en News | Hecho; sin compilar ni probar en TV (la nota se probó aparte: ninguna dirección pasa) |
| Sentry recibe todos los errores que la app enseña al abrir: cierre con error, cierre del sistema sin error (memoria o fallo nativo en Android 9-10, que antes nunca llegaba), lo que Android 11+ dice del cierre (ANR, memoria, nativo) y los errores de la parte aparte (subtítulos/fotos de la línea de tiempo, como aviso). Cada uno sale como "Closed on the TV: …" agrupado por tipo y pantalla (no un issue por vez), con el reporte completo adjunto (report.txt), limpiado como los bug reports (ninguna dirección pasa de su sitio, ni usuario, clave o token; probado). Un cierre con error de Java que Sentry ya captó sale también así (dos entradas). Además: Sentry guarda 150 notas en vez de 50 y cada cierre trae las fotos que se estaban decodificando en ese momento (images_decoding). Solo si "enviar errores" está prendido en la TV (viene prendido) | Hecho; sin compilar ni probar en TV (probado aparte con piezas de prueba) |
| Cierre en la Mi Box viendo el tráiler en la página de una película (28-nov 19:26, "system exit" en detail a los 34 s; TV con 875 MB libres, Java 75 de 224, nativo 41): Sentry no recibió nada (Android cerró la app sin error que atrapar), así que no se sabe la causa. Ahora las notas de la sesión dicen el tráiler que se está viendo en cualquier pantalla (tamaño, tipo de video, fps, si va en la página o a pantalla completa; nunca la dirección), y con el cambio de Sentry ese reporte llega allá completo. Sin arreglo de la causa todavía | Hecho; sin compilar ni probar en TV |
| Página de película/serie: los logos de las casas productoras arriba del nombre salían como cajas blancas en algunos títulos (p. ej. Best Pancakes in the County): TMDB guarda algunos logos con fondo sólido y al pintarlos de blanco quedaba un rectángulo. Ahora cada logo se revisa antes de mostrarse (no se ve hasta revisarlo); si no tiene transparencia alrededor, sale el nombre de la compañía en letras pequeñas, como las que no tienen logo. Los logos normales siguen igual | Hecho; sin compilar ni probar en TV |
| Tráilers que se paran y siguen (jalones) en la Mi Box: (1) el tráiler a pantalla completa (botón de YouTube en la página) ahora se dibuja directo a la pantalla como el player de películas y los resúmenes de juegos (antes pasaba por el dibujo de la app); (2) en TVs de 2 GB o menos (Mi Box), un tráiler de más de 30 cuadros por segundo (60 fps) se toma a 720p60 en vez de 1080p60; los de 24/30 fps siguen en 1080p. En la Shield no cambia nada. El tráiler de fondo de la página sigue igual (con su fundido). Probado aparte: 60 fps en Mi Box → 720p60, 24 fps → 1080p24 | Hecho; sin compilar ni probar en TV |
| "Cambio sin pausa" (Ajustes › Reproducción, apagado al empezar): cuando un canal en vivo (su propio stream, no HLS; con ExoPlayer) deja de recibir video más tiempo que sus pausas normales (aprende primero cómo llega su video; 3 s, o hasta 9 s si el servidor manda en pedazos) y todavía tiene video guardado, abre otra conexión por detrás y la llena en memoria (12 MB en TVs de 2 GB, 24 MB en las demás); cuando lo guardado está por acabarse (o ya se paró, o se llenó la memoria) cambia a ella con la última imagen quieta en pantalla (sin logo): brinca un poquito, no se para. Con 1 conexión de IPTV en la cuenta (o si no se sabe) cierra la trabada antes de abrir la nueva (nunca dos a la vez); con 2 o más la deja, y si vuelve sola primero se queda con ella. Si la nueva falla o no está lista en 15 s, la reconexión de siempre. Un canal que se traba 3 veces en 5 min se va a su otra versión. También para "running dry". Lo guardado sigue igual que hoy. Cada parada queda en Sentry como "Live channel stop: …" (canal, por qué, cuánto había guardado, cuánto se quedó la imagen quieta; nunca la dirección), máx. 1 por canal por minuto y 30 por hora. Website: conexiones de IPTV por cuenta (1-10, todas en 2 como antes) con supabase-iptv-connections.sql; la TV lo lee de limits.iptv. Apagado: nada de esto se usa (solo las notas de Sentry). Probado aparte: tubería en memoria, conexión nueva, registro y una simulación (parada real, servidor en pedazos de 6 s sin falsas alarmas, pausa, 2 conexiones que vuelven solas, conexión nueva rechazada, apagado, otra versión) | Hecho; sin compilar ni probar en TV |
| "Cambio sin pausa" nunca usa dos conexiones (regla del dueño), en ninguna cuenta: siempre cierra la conexión trabada y después abre la nueva detrás de lo guardado. Se quitó lo de dejar la trabada abierta con 2 o más conexiones y lo de quedarse con ella si volvía sola. El número de conexiones de la página es solo cuántas TVs pueden ver TV en vivo a la vez (y sale en las notas de Sentry). Simulación repetida (cuenta de 2 conexiones: cierra la trabada primero). Sin saber: si el proveedor tarda en soltar la conexión cerrada, la nueva puede tardar un poco más | Hecho; sin compilar ni probar en TV |
| Recordar la mejor versión de cada canal (pedido del dueño): un canal que el proveedor tiene más de una vez abre la versión que menos se ha parado en esa TV. Cada versión guarda cuánto se vio y cuántas veces se paró (reconexión o cambio sin pausa; la misma parada contada una vez), y eso se va olvidando a la mitad cada 3 días. La de la Guía se queda hasta que se para 2 veces o más y otra conocida se para claramente menos (la mitad o menos, y al menos 1 por hora menos); si la de la Guía se para mucho (2+ por hora) y hay una sin probar, prueba esa. Nunca abre primero una versión West ni una copia FAST (sus programas van a otras horas); siguen siendo a donde se cambia si falla, como antes. Se guarda en la TV con una huella de cada dirección, nunca la dirección. "Auto" en Calidad usa la misma. Sentry: cada parada dice qué versión era ("2 of 3"). Probado aparte (sin datos, una parada sola, muchas paradas, versión buena, versiones parecidas, West, parada repetida, olvido a los 10 días, guardado sin direcciones, reinicio) y simulación de cambio sin pausa repetida | Hecho; sin compilar ni probar en TV |
| Mejor versión de cada canal: nunca baja la calidad (regla del dueño). Solo abre otra versión si se sabe la calidad de las dos y la otra es igual o mejor; si no se sabe, se queda con la de la Guía. La calidad sale de cómo se vio en esa TV (lo que dice el video; se guarda) o, si no se ha visto, de lo que dice el nombre del proveedor ("FHD", "4K", "HD", "SD"; leído antes de que la Guía les ponga el nombre del canal). Lo mismo para probar una sin probar. Solo para la versión con que abre el canal (y "Auto"); el cambio a otra versión cuando un canal falla sigue igual que antes. Probado aparte (720 que se ve perfecto nunca reemplaza a 1080, nombre que dice 1080 pero se ve en 720, calidad desconocida, 4K, reinicio) | Hecho; sin compilar ni probar en TV |
| Cuando una versión falla, baja de calidad solo un rato (el dueño eligió la opción 1): el cambio a otra versión del mismo canal (reconexión y "Cambio sin pausa" cuando se traba seguido) prueba primero las de la misma calidad o mejor que la versión con que abrió el canal, después las de calidad desconocida y por último una de menos calidad; salta las que fallaron en los últimos 3 min (si fallaron todas, la de siempre). En una de menos calidad, después de 3 min viéndose bien, vuelve a la buena (la imagen se queda quieta mientras arranca, como al cambiar de versión); una buena que falló espera 5 min, el doble por cada parada reciente (hasta 80 min), para no probar una caída una y otra vez. Nunca vuelve a una West (salvo que sea con la que abrió). Si se elige una calidad a mano, esa es la que se mantiene. Si no se sabe la calidad, el orden de antes. Probado aparte (1080 antes que 720, West antes que 720, vuelta a los 6 min, espera más larga si sigue fallando, calidad desconocida, desconocida antes que menor, elegida a mano) y simulación de cambio sin pausa repetida | Hecho; sin compilar ni probar en TV |
| El proveedor actualiza su lista (cambia, quita o renombra versiones): la app la lee otra vez cada hora (y al abrir, y cuando el proveedor añade eventos), solo cuando no se está viendo nada, y vuelve a armar las versiones de cada canal por sus nombres. Lo aprendido de cada versión se guarda por su dirección: si una versión desaparece, no se usa más (nunca se vuelve a una que ya no está en la lista; si se quitó la versión con que abrió el canal, la buena es la primera de la lista nueva); si el nombre de una versión ahora dice otra calidad, es otro stream y se borra lo aprendido de ella; una versión nueva empieza sin datos. Probado aparte (versión quitada, calidad renombrada) | Hecho; sin compilar ni probar en TV |
| Lista de canales al día como YouTube TV (el dueño aprobó las 4): (1) al salir de un canal (el reproductor cerrado, no arriba en el banner) o al volver la app a la pantalla, si la lista tiene más de 1 hora se lee otra vez a los pocos segundos, no hasta 10 min después; nunca mientras hay un reproductor abierto, en pausa o en el banner. (2) Al abrir la app con la lista de más de 1 hora, se lee otra vez detrás de "Creating Your Experience" después de que Home y lo demás terminan (nunca a la vez, por el cierre que pasó una vez); se esperan los canales hasta 20 s (si el proveedor tarda, abre con lo guardado y sigue por detrás); los programas llegan después; la barra sigue moviéndose. (3) Cuando todas las versiones de un canal fallan (sin imagen después de los intentos, o "no encontrado"/red al acabarse los intentos), se lee la lista en ese momento (hasta 30 s, cargando), se busca el canal por su nombre y, si sus versiones cambiaron, se abre con las nuevas; si no cambiaron o ya no está, el error de siempre; una vez por canal cada 10 min. (4) Ajustes › About: "Update Your Experience" / "Actualizar tu experiencia" (primera fila), la misma actualización de la pregunta diaria | Hecho; sin compilar ni probar en TV |
| Juegos: si el canal no sirve, otro canal que tenga el juego (pedido del dueño: Cavaliers vs Heat salió en ABC Miami y no conectaba). Al abrir un juego, la app guarda todos los canales que lo tienen en su orden (el escogido primero; luego nacional, las estaciones de la cadena en las ciudades de los dos equipos, la de casa primero, otras locales, los canales de los equipos, los canales del juego de la lista "NBA 01: …", y el canal principal de ABC/CBS/FOX/NBC al final), sin repetir versiones del mismo canal, máximo 8; nunca en español para sus ligas. En el reproductor, pasa al siguiente sin salir del juego cuando: no da imagen después de probar cada versión (8 s cada vez), se acabaron los intentos o "no encontrado", o se para 3 veces en 5 min (paradas que se ven). Cuando ya no quedan, lo de siempre (leer la lista, después el error). El canal que funcionó bien 1 min después de que falló el primero se abre primero si vuelves a entrar al juego en las próximas 4 horas. Si cambias de canal a mano a uno que no es del juego, se deja el juego. Sentry: "game moved to another channel" con de cuál a cuál. Probado aparte (orden de cambio, se queda con el juego, paradas, cambio a mano, el que funcionó primero, grabación) | Hecho; sin compilar ni probar en TV |
| Película equivocada: al poner "The Beast" salía "Heart of the Beast" (las dos de 2026). Causa: la regla de películas aceptaba un título que contiene el pedido (o está dentro de él) si el año era el mismo. Ahora (pedido del dueño: "esto no puede volver a pasar") una película solo se pone sola con su propio título, palabra por palabra, con artículos ("Beast" no es "The Beast"); se aceptan solo palabras de versión después del título (Extended Cut, Director's Cut, IMAX Edition, 25th Anniversary Edition), "Part One" de la primera parte (Dune Part One para Dune de 2021, nunca Part Two) y cualquiera de los dos nombres de un "AKA". Un título dentro de otro ("Heart of the Beast", "The Beast Within", "Batman The Dark Knight", "The Dark Knight Rises") nunca se pone solo, sea del año que sea. Otro nombre del todo solo vale con el mismo año exacto y si es de otro idioma: de un servidor en español (lo busca por el id y lo nombra en español: "La bestia", "Batman" para The Batman, "Frozen: Una aventura congelada"; nunca "Heart of the Beast" ni "The Beast Within" aunque vengan de ahí), o un nombre sin ninguna palabra del título ("La Bête", "Gisaengchung"); "Beasts" o "Beauty and the Beast" no. Lo mismo al cambiar a audio en español. Las películas del IPTV (último recurso): solo con el mismo nombre exacto (con "The"), aunque el IPTV diga el id de la película (sus ids muchas veces son de otra de nombre parecido); el mismo año, o un año de diferencia solo si también trae el id; sin año, solo con el id; el índice de películas del IPTV se vuelve a armar una vez por el cambio. "Reusar el último enlace" (si está activado) no vuelve a poner un archivo de otra película. Pruebas: las 78 pruebas que ya había del Smart Scraper/Auto Stream (10 archivos; compiladas aparte con kotlinc y stubs de JUnit, no la app completa) pasan, una cambiada a propósito ("Batman The Dark Knight" ya no se pone solo para The Dark Knight), más 4 nuevas en MovieTitleTest; la regla del IPTV probada aparte con sus funciones copiadas tal cual (13 casos) | Hecho; sin compilar ni probar en TV |
| Cloud DVR en la app (pedido del dueño): "Add to Library" de un partido, un noticiero o un evento le pide al grabador del VPS (por el website) que lo grabe para la cuenta. Solo deportes, noticias y eventos: películas y series siguen por TMDB como antes; con el DVR encendido, un partido o un noticiero de la Guía va a Events (y se graba) en vez de como serie de TMDB. Desde la Guía se manda el canal, su EPG y la hora de inicio y fin del programa; desde la página de un juego o Sports, las cadenas que dice ESPN y los equipos (el grabador lo busca en la guía de Jellyfin por los equipos si hace falta); golf solo desde la Guía. Quitarlo de la Library (desde cualquier pantalla) retira el pedido de ese perfil. Las grabaciones son de la cuenta: cada perfil ve en Events las que se están grabando o ya se grabaron, aunque las haya agregado otro perfil (solo se quitan desde el perfil que las agregó, o se borran solas a los 4 días). La tarjeta dice "● REC" en rojo mientras graba, "Recorded" / "Grabado" al terminar, "Will record" / "Se grabará" antes y "Not recorded" / "No se grabó" si no se pudo. Al darle a una que graba o ya grabó, se reproduce desde el principio (también mientras sigue grabando) desde Cloudflare R2: no usa conexión de IPTV; cuenta como "vod" en el límite de la cuenta, como una película. Dónde se quedó cada perfil se guarda solo en el TV, por perfil, y no sale en Continue Watching. Pruebas: las reglas (noticias, tipos, ids de ESPN, cadenas, lo que se puede grabar, lo que se manda, la lista y la dirección de reproducción) y el flujo del DVR contra un website falso (pide al empezar, Guía, página de un juego, golf no, quitar, cuenta sin DVR, reproducir, progreso por perfil) compilados aparte con kotlinc y stubs, no la app completa; DvrRulesTest nuevo | Hecho; sin compilar ni probar en TV |
| Cloud DVR como YouTube TV (pedido del dueño): "Add to Library" de un noticiero o de un programa de la Guía (que no es película ni serie de TMDB) ahora graba esa vez y también las próximas en ese canal, como YouTube TV, aunque las TVs estén apagadas (lo hace el VPS con la guía de Jellyfin). Diferencia con YouTube TV: nunca las repeticiones (el noticiero de las 5 PM se graba, el mismo a las 10 PM no, el de mañana sí); la app manda lo que su guía dice de esa vez (nombre del episodio, temporada y número, día en que salió primero, nuevo, en vivo) para que una repetición de ese mismo episodio no se grabe después. Un programa que ya terminó también se puede agregar: quedan pedidas las próximas. Un juego sigue siendo solo ese juego. En el panel de un programa (Guía y página del canal), si se está grabando o ya se grabó: "Start from beginning" / "Ver desde el principio" (la grabación desde el principio) y "Watch Live" primero; las películas y series de TMDB siguen como antes. El reproductor ahora deja ir para atrás y para adelante en una grabación que sigue grabando (antes la trataba como en vivo y no dejaba), la reproduce siempre en ExoPlayer y a velocidad 1x exacta. Pruebas: las reglas nuevas (lo que se manda de una serie, qué grabación tiene un programa de la guía) y el flujo contra un website falso, compilados aparte con kotlinc y stubs, no la app completa; DvrRulesTest con 2 pruebas más | Hecho; sin compilar ni probar en TV |
| Sentry RCTV-TV-3 (TCL Smart TV, Android 11 de 32 bits, 2 GB, app 1.1.0-beta 2003, 6-dic 05:42 UTC, después de 6½ horas abierta): la app se cerró al pasar al segundo reproductor (libmpv): "dlopen failed: couldn't reserve 5283840 bytes of address space for libmpv.so". Una app de 32 bits tiene poco espacio de memoria y después de horas ya no cabía la librería; crear la pantalla de mpv la cargaba y el error cerraba la app. Ahora (MpvNative) se comprueba que libmpv carga antes de usarla, en cada camino: al empezar, al cambiar solo cuando ExoPlayer no puede, al cambiar a mano y en la misma pantalla. Si no carga, se queda en ExoPlayer con un aviso ("El segundo reproductor no puede abrir ahora en este TV…") y el botón de cambiar a mpv no sale; la app no se cierra. En un TV de 32 bits libmpv además se carga temprano (12 segundos después del primer video, en segundo plano) mientras todavía hay espacio. Probado aparte con kotlinc: una librería que falla con ese mismo error da "no disponible" y no vuelve a fallar. RCTV-TV-2 (Mi Box, 2-dic, 1.9.0-beta): otra vez el decodificador de fotos de Android 9; esa versión todavía no tiene las notas de qué foto era (están en el zip pendiente) | Hecho; sin compilar ni probar en TV |
| Episodios en dos partes (pedido del dueño, SEAL Team S3 E11 "Siege Protocol"): un archivo con las dos partes juntas (6.1 GB, no va con la lista de episodios) ya no sale en Sources ni lo escoge Auto Stream mientras haya uno con el episodio solo (3.3 GB); si es lo único que hay, sale (mejor que nada). Se sabe por el nombre del archivo (S03E11-E12, S03E11E12, S03E11-12, aunque el addon diga que es el 11) o porque dice las dos partes (Part 1 & 2, Parts 1-2, Pt 1+2, Partes 1 y 2); las mitades de una caricatura contadas como un episodio no cuentan. Además un archivo "Seal Team - 3x11 - Siege Protocol 1" ahora se lee como "Seal Team" (antes su título era el nombre entero y Auto Stream lo dejaba fuera). Zip aparte RCTV-dos-partes solo con este cambio, hecho sobre dev; también está en esta rama. Pruebas: BothPartsEpisodeTest; las del scraper pasan aparte con kotlinc (84 sobre dev, 88 en esta rama) | Hecho; sin compilar ni probar en TV |
| Error al compilar en GitHub (RCTV Beta 1.10, 6-dic): `runtimeMinutesOf` estaba dos veces en el mismo paquete del reproductor (`PlayerRuntimeControllerAutoStream.kt` y `SkipIntroVisibilityRules.kt`, este agregado con el arreglo de los créditos de las películas). Queda solo una (la de Auto Stream) y la usan las tres partes | Hecho; sin compilar ni probar en TV |
| Juego con gente hablando (6-dic: Kings at Nuggets abrió Altitude Sports, cuya guía decía el juego pero pasaba un programa de los Broncos; el juego estaba en NBA TV Canada). La app no puede ver la imagen: botón **No es el juego** en el reproductor, al lado de Networks, solo en un juego abierto desde Sports con otro canal que lo tiene. Un clic: pasa al próximo canal del juego (como cuando uno no conecta), no vuelve a ese en ese juego, y el que luego se ve bien abre primero si se abre el juego otra vez (4 horas). La lista del juego ahora incluye al final los canales de otro país (Canadá) en vez de dejarlos fuera; el primero sigue siendo el de EE. UU. Hasta 10 canales | Hecho; sin compilar ni probar en TV |
| What to Watch?: en el resultado de la ruleta, botón **Details** (Detalles) antes de My List: abre la página de la película o la serie (sin reproducir). Los cuatro botones pueden pasar del ancho del texto de arriba; caben en la tarjeta | Hecho; sin compilar ni probar en TV |
| Live TV: el texto del reproductor casi no se veía (comparado con YouTube TV): sombra de abajo más oscura donde está el texto; letra más grande y más gruesa (lo que da: 28 en ExtraBold; canal y hora 14-15; Networks / More to Watch 15 en Bold; las tarjetas de canales, Catch Up y Episodes: nombre 14 en Bold, lo demás 12 en Medium, menos transparente) y una sombra suave detrás del texto sobre el video. Misma letra de la app. Los títulos de la guía ya no muestran las etiquetas en letras pequeñitas ("FOX and Friends ᴸᶦᵛᵉ", "ᴺᵉʷ"), que salían en otra letra; LIVE ya se ve | Hecho; sin compilar ni probar en TV |
| Live TV, el texto (6-dic, segundo intento): al dueño no le gustó la letra más grande. Vuelve todo como estaba antes (mismos tamaños y colores, sin sombra); solo que todo el texto va en **bold** (el programa en ExtraBold) y la sombra de abajo un poco más oscura debajo del texto de las tarjetas (0.78 → 0.92), igual arriba para que se vea el canal. Lo de quitar las etiquetas en letras pequeñitas de la guía (ᴸᶦᵛᵉ, ᴺᵉʷ) se queda | Hecho; sin compilar ni probar en TV |
| Live TV: vuelven las etiquetas "Live" y "New" de la guía en los títulos (el dueño las quiere); se deshace solo eso | Hecho; sin compilar ni probar en TV |
| Stats del juego (game center): al abrirlo ya está en **Scores** sin dar OK (el reproductor ya no le quita el foco al esconder sus controles; el panel lo pide otra vez hasta tenerlo). Derecha: Stats; izquierda: Scores; izquierda desde Scores (o desde una tarjeta de Scores): el **video**, que se marca con un borde blanco. En el video: OK vuelve al juego en pantalla completa; derecha, otra vez al panel en su pestaña. Back desde donde sea: cierra el panel, como antes | Hecho; sin compilar ni probar en TV |
| Sentry RCTV-TV-7/8 (Shield): el ayudante (":speech", sonido para los subtítulos y las fotitos de la línea de tiempo) no llegaba a arrancar: al crearse la app en ese proceso, Hilt construía los servicios de la app y uno arrancaba el cliente de Supabase, cuyos settings solo existen en el proceso de la app ("Failed to create default settings for SettingsSessionManager"). Ahora esos servicios se inyectan con dagger.Lazy y la app los construye en onCreate solo en su propio proceso (en el mismo orden); el ayudante no construye nada de eso | Hecho; sin compilar ni probar en TV |
| "Creating Your Experience": aviso pequeño debajo de la barra (el corto que aprobó el dueño): los canales en vivo a veces pueden hacer buffering o detenerse, algunos títulos pueden no estar disponibles y los subtítulos no siempre se sincronizan perfecto. También sale en "Updating Your Experience". En inglés, es y es-419 | Hecho; sin compilar ni probar en TV |
| "Customize your experience": **Skip for now** cuenta solo en la cajita donde se le dio (ya no va a la cuenta), así que el dueño del perfil lo ve la primera vez que lo abre en su cajita. **Finish** sigue contando en todas las cajitas de la cuenta. Lo que ya estaba marcado en la cuenta antes de este cambio (como el skip de ayer en el perfil del tío) se queda marcado | Hecho; sin compilar ni probar en TV |
| Menú con la flecha izquierda (pedido del dueño: "eso es un error grande"): (1) cuando el menú sale, **siempre** se queda con el foco: lo pide varias veces hasta tenerlo (antes lo pedía una sola vez y a veces el menú salía sin dejar seleccionar; solo Back sacaba de ahí); si una tecla llega a la página con el menú abierto, el foco se va al menú; si de verdad no lo consigue, el menú se cierra en vez de quedarse abierto sin foco. (2) Izquierda en la barra de **Now Playing** (el canal arriba) abre el menú (antes se iba a la página). (3) Izquierda en el **logo de un canal** de la Guía abre el menú (antes podía saltar a los filtros de arriba). (4) Izquierda en el primer botón del **banner de Sports** (los scores) abre el menú; los juegos se siguen cambiando con derecha (da la vuelta) y solos. (5) También en las páginas de servicios (Disney+, listas See All) la izquierda en el borde abre el menú. Solo con el menú moderno (el que viene por defecto) | Hecho; sin compilar ni probar en TV |
| Menú y el reproductor completo (pedido del dueño): con un canal, película o episodio en pantalla completa, la izquierda es del reproductor y el menú **nunca** sale. Ya era así; ahora queda asegurado aunque una página de debajo (Disney+, See All) cuente como página con menú | Hecho; sin compilar ni probar en TV |
| Subtítulos más rápidos en sincronizar (pedido del dueño: Black-ish tardaba mucho): (1) se leen 3 pedazos del archivo primero (antes 5; los otros 6 solo si con 3 no queda claro); (2) a la vez, el sonido que el player va tocando compite: lo que dé la sincronización primero gana (antes esperaba a que terminara de leer el archivo), y se intenta desde los 45 s oídos, cada 15 s (antes 60 s y 20 s), siempre con la misma seguridad del alineador; (3) al buscar la mejor versión del subtítulo para ese episodio, los archivos del idioma se bajan de 6 en 6 (antes uno por uno, hasta 15 s cada uno). La seguridad para aceptar una sincronización no cambió | Hecho; sin compilar ni probar en TV |
| Juegos en la cuenta de Julio (pedido del dueño: "dice Finding the game y no hace nada", sin los dos logos): (1) al escoger un juego en vivo, los **dos logos de los equipos salen enseguida**, en pantalla completa, mientras se busca su canal (antes no salía nada hasta encontrarlo, solo el aviso), y el player abre sobre esa misma imagen; mientras tanto **Back deja de buscar** y las demás teclas esperan, para que un botón apretado mientras buscaba no cierre el juego apenas abre (en su TV el canal del juego abrió y se cerró en menos de un segundo). (2) En un TV nuevo, mientras la guía carga sus programas por primera vez, se espera hasta 45 s (antes 12 s y abría la página del juego); en total nunca más de 60 s. (3) Si no aparece, o el canal del juego se cierra en menos de 5 s, se anota en Sentry el estado de la guía (cuántos canales y programas, si cargaba, qué tan vieja, qué cadenas dio ESPN; nunca direcciones ni el proveedor), para ver la causa exacta en su TV. Cómo abre y carga el canal (IPTV) no cambió | Hecho; sin compilar ni probar en TV |
| Juegos en la cuenta de Julio, segunda parte (el dueño: "duró viendo todo el día y tampoco lo pudo ver"; en su cuenta, recién activada, sí): el proveedor le pone nombre a sus canales de eventos para los juegos de cada día, y un TV que siempre tiene algo puesto (o arriba en Now Playing) nunca vuelve a leer su lista de canales, así que los juegos de hoy no estaban en ella. Ahora, si el juego no aparece y la lista tiene más de una hora, lo que suena detrás se para (el juego va a tomar su lugar; nunca dos conexiones), la lista se lee de nuevo ahí mismo (con los logos de los equipos en pantalla; Back cancela) y se busca el juego otra vez. Nunca dentro del player abierto. La búsqueda completa nunca pasa de 90 s. La nota de Sentry dice si se leyó la lista de nuevo y hace cuánto se había leído. Cómo abre y carga el canal (IPTV) no cambió | Hecho; sin compilar ni probar en TV |
| Juegos de Sports, tercera parte (el dueño: "que salga los dos logos y que busque el juego en el canal que es", en cualquier cuenta; "no cambien más nada"): si la lista de canales del TV todavía viene llegando, el juego se busca en cuanto llegan los canales (los canales con el nombre del juego o de su cadena no necesitan los programas), en vez de esperar a que lleguen también los programas; y los logos nunca se quedan en pantalla si la búsqueda se para antes de empezar. Solo Sports; nada más cambió | Hecho; sin compilar ni probar en TV |
| Versiones del juego en Quality (pedido del dueño: "versión 1, versión 2, versión 3, versión 4… para que la gente manualmente pueda coger la versión… que siga bregando automáticamente"; sin el nombre del canal al lado): un juego abierto desde Sports enseña en Quality **Auto** y **Versión 1, Versión 2…**, una por cada canal que tiene el juego (nacional, los del estado de cada equipo, NBA 1, NBA 2, League Pass… hasta 10), en el orden en que la app los prueba (Versión 1 = la que abrió sola). Auto dice cuál está puesta ("Auto (Versión 2)"). Escoger una la pone sin salir del juego; si esa falla, sigue sola con la próxima que no haya fallado, como antes. Las copias 4K/1080 de cada canal siguen automáticas. Un canal abierto desde la Guía tiene la Quality de siempre. Solo Sports/juegos | Hecho; sin compilar ni probar en TV |
| Skip Intro profesional (pedido del dueño: "que no corte nunca el programa… solamente que se vaya el intro"; "si el intro es corto, como Doc, no lo skipees"): (1) el salto cae **exacto** donde termina el intro (antes caía en el próximo keyframe, que podía estar varios segundos dentro del episodio y cortarlo), medio segundo antes del final para no cortar nada; también con mpv. (2) Un intro de **menos de 15 s** (una tarjeta con el nombre, como Doc) ya no tiene Skip Intro ni salto automático; Young Sheldon (18-19 s) y NCIS (~30 s) sí. (3) Los tiempos del intro son de alguna versión del episodio y el archivo puede ser otra: con un subtítulo externo puesto y sincronizado, si hay líneas habladas dentro de esos tiempos de un solo lado, el Skip sale después de la última línea del cold open, o el salto cae antes de la primera línea del acto uno; nunca se salta nada que se dice. Si hay líneas por todo el intro (la letra del tema, una narración), se dejan los tiempos como vienen. El recap solo recibe el salto exacto. Los créditos finales no cambiaron. Pruebas unitarias añadidas | Hecho; sin compilar ni probar en TV |
| Perfil correcto al activar un TV (el dueño: "me sale siempre el Profile 1, nunca el profile que él tiene creado… y después cambia"): la primera consulta a la cuenta después del código (plan, perfiles, servicios) corría dentro de la página del código, y esa página se cierra en cuanto la app sigue, así que la respuesta se botaba (el servidor sí contestaba a los 2 s) y los perfiles llegaban minutos después, en la próxima consulta; mientras, a los 20 s la app seguía con "Profile 1". Ahora esa primera respuesta siempre se guarda: "Who's watching?" sale con los perfiles de la cuenta (Julio, Raul, Glissette…) desde el principio, y "Creating Your Experience" carga el perfil escogido | Hecho; sin compilar ni probar en TV |
| Menú: bajar nunca se sale del menú (el dueño: "le doy para abajo y no se selecciona nada, tengo que darle back"): arriba y abajo en el menú ahora van de opción en opción por su nombre (del perfil a Search, de Search a Home… hasta Settings, que se queda ahí), en vez de buscar "lo que hay abajo", que a veces caía en la página detrás del menú y no se veía nada escogido. Y si aun así la página se quedara con el foco, el próximo botón lo devuelve al menú (eso ya estaba en dev) | Hecho; sin compilar ni probar en TV |
| "Watch From Beginning" también desde la línea blanca (el dueño: "en la línea blanca con el puntito blanco, si yo le doy para atrás… me salga Watch from Beginning, igual que si está en pantalla completa"): con los controles abiertos y la línea blanca escogida, Izquierda ahora hace lo mismo que Izquierda en pantalla completa: los controles se van y sale "Watch From Beginning" en el medio. Solo en los canales donde pantalla completa ya lo ofrece; en un canal con grabación la línea sigue moviéndose para atrás como antes. Se deshizo el cambio anterior de Networks (no lo pidió; cambiar de canal ya estaba bien) | Hecho; sin compilar ni probar en TV |
| Subtítulos que no salían solos (el dueño: NCIS en el Shield, perfil Glissette, "no me pusieron los subtítulos automáticamente… tuve que buscarlo manualmente en Open Subtitles"; reporte RC-62UQED): la app encontró 123 subtítulos, pero al ir a ponerlos el video no había arrancado (seguía desde el 2:19) y esperó; el registro del Shield borró lo que pasó después. Ahora: (1) cuando el video arranca, si todavía no hay subtítulo puesto, se busca otra vez el de inglés (unas pocas veces, nunca si se apagaron o se escogieron a mano); (2) si el subtítulo que la app puso no baja o no trae líneas, pone el próximo del mismo idioma (hasta 4); uno escogido a mano se deja; (3) cada paso de los subtítulos (cuántos encontró, cuál puso y cómo, sus líneas, qué falló, la sincronización) queda en la lista del reporte, que el TV no borra. Nada más de los subtítulos cambia | Hecho; sin compilar ni probar en TV |
| TV de 32 bits (el TCL; también la Mi Box): la app se cerró en Disney+ (1.14, 11-dic 1:13 pm, Sentry RCTV-TV-A) usando 2,708 MB de los ~3,000 MB de espacio que el TV le da a una app de 32 bits, con 384 MB libres en el TV (no fue falta de memoria del TV). Ahora, solo en TVs de 32 bits: (1) la app mira ese espacio cada segundo y, al llegar a 2,300 MB, suelta las fotos guardadas para después y los datos de deportes guardados (lo mismo que hace cuando el TV pide memoria) y libera lo que ya no se usa; lo repite solo si sube 64 MB más o 45 s después; la guía y Live TV no se tocan; (2) desde 1,800 MB, el reporte de cierre dice qué ocupa ese espacio por tipo (Java, memoria nativa, gráficos, librerías, hilos, sin nombre…), leído cada 20 s, y cuántas veces se liberó y cuánto. El otro error del TCL (9-dic, el ayudante de subtítulos) era de la 1.1 y la 1.14 ya lo arregla. Probado aparte con kotlinc (lectura del mapa de memoria y la regla: todo pasa) y con prueba JUnit nueva; no es una compilación de la app | Hecho; sin compilar ni probar en TV |
| Skip Intro en Young Sheldon (el dueño: "me sale skip intro llegando ya al intro, y cuando le doy… me corta"; "como está en Nuvio"): los tiempos de IntroDB para Young Sheldon son de otra versión del episodio, unos 6 s más tarde que su archivo (T3E9: IntroDB 111–128 s; TheIntroDB 104.8–121.1 s; SkipDB 105.8–121.2 s; igual en T3E8 y T3E10), por eso el botón salía con el intro ya empezado y el salto caía 6 s dentro del episodio. Ahora el intro se pide a tres fuentes: TheIntroDB (la que usa Nuvio), SkipDB (que ajusta los tiempos al largo del archivo, que ahora se le manda) e IntroDB, y gana lo que coinciden (a 3 s o menos): el comienzo del medio (o el más temprano) y siempre el final más temprano, para que el salto nunca caiga dentro del episodio. Una fuente sola se usa como está. El botón Skip Intro sale 3 s antes de que empiece el intro (el salto automático, si está puesto, espera a que empiece). Un intro de menos de 10 s (era 15) es una tarjeta de título y no lleva botón. Resumen y créditos siguen como antes. TheIntroDB y SkipDB (ODbL) quedan en Licencias y atribuciones. Probado aparte con kotlinc (escogida y botón: todo pasa) y pruebas JUnit nuevas; no es una compilación de la app | Hecho; sin compilar ni probar en TV |
| Watch DVR en los juegos grabados (el dueño: "va a decir Watch Recap… o va a decir Watch DVR… el DVR, que es el juego completo"): en la página del juego, al lado de WATCH RECAP sale **WATCH DVR** cuando la cuenta tiene ese juego grabado (o grabándose: entonces sale también mientras el juego está en vivo). Al darle, pregunta **Play** (sigue donde ese perfil lo dejó; la primera vez, desde el principio) o **Start from beginning**. Se ve desde la nube de la cuenta (R2): no usa una conexión del IPTV. Las tarjetas de un juego terminado y grabado lo dicen: en el equipo, "RECAP · DVR"; en el Schedule de la liga y en las tarjetas de juegos (Games de la liga, Sports, Search), una marquita roja **DVR**. Las grabaciones duran 4 días, así que después de eso vuelve a salir solo Recap. Un juego en vivo sigue abriendo en vivo desde su tarjeta, como antes. Nada del IPTV ni de cómo cargan los canales cambió | Hecho; sin compilar ni probar en TV |
| DVR en la guía y en la Library (el dueño: "cuando el juego está grabándose y está en el guide… te pregunta watch live o start from beginning"; "en la librería… otra cosita que es DVR… on now… DVR completed"): (1) en la **Guía** y en la **página de un canal**, darle a lo que está en vivo y se está grabando (un juego, The Five, cualquier noticia o programa que pusiste a grabar) ya no pone el canal directo: pregunta **Watch Live** o **Start from beginning** (la grabación, desde la nube). Lo que no se está grabando sigue igual que antes. (2) En la **Library**, el menú **Type** tiene **DVR** (solo en cuentas con Cloud DVR): arriba **ON NOW** (lo que se está grabando ahora, con un puntito rojo; al darle: Watch Live o Start from beginning) y abajo **DVR COMPLETED** (lo ya grabado; al darle: Play, que sigue donde lo dejaste, o Start from beginning). Son las grabaciones de la cuenta: todos los perfiles las ven; duran 4 días. Watch Live desde la Library pone el canal de la guía donde se está grabando (un juego que el perfil guardó, como siempre se abren los juegos en vivo). La ventanita de dos opciones es la misma de Watch DVR en la página del juego. No se tocó cómo cargan los canales ni el IPTV. Pendiente de probar: que la guía reconozca como "grabándose" un juego puesto a grabar desde Sports cuando su canal en la guía tiene otro nombre | Hecho; sin compilar ni probar en TV |
| Grabaciones enlazadas en toda la app (el dueño: "que todo esté linkeado… si yo estoy grabando un juego de los Saints, que en el guide, en el home, en los sports, en la library, en los teams, en la liga, todo sepa… No puede haber errores"): **un solo enlazador** (DvrLinks) decide qué grabación es cada juego o programa, venga de donde venga: (1) un juego es su grabación por el mismo id, el mismo juego de ESPN, o (puesto desde la Guía sin juego de ESPN) por sus dos equipos a su hora; (2) un programa de la Guía es su grabación por su id de la Guía, el mismo canal a la misma hora (por el canal de la guía, cualquiera de sus nombres o el canal que de verdad grabó, y "la misma hora" sin confundir el pregame ni el programa de después), o (un juego) sus equipos a la hora del juego en cualquier canal que lo dé. 12 pruebas del enlazador pasan. **Servidor:** la lista de grabaciones de las TVs ahora trae los otros nombres del canal, el canal de la guía, el canal que grabó, el juego de ESPN y los equipos (`supabase-dvr-recordings.sql`, ya aplicado en Supabase). **Dónde se ve:** marca roja **● REC** mientras se graba y **DVR** ya grabado en: la Guía (cada programa), la página de un canal, Home (Live Now, las filas en vivo, Favorite Networks), Sports (tarjetas y banner), el equipo, la liga (Live, Schedule, juego de la semana, Games), y la Library (Events y DVR). **Opciones:** un juego en vivo que se está grabando pregunta **Watch Live** o **Start from beginning** al abrirlo desde Sports, el equipo, la liga, Home o un banner; un canal de Home cuyo programa se está grabando también; la Guía y la página del canal ya lo hacían; en la Library (Events) igual que en DVR. **Sin grabar dos veces:** si el mismo juego (o noticia) ya está grabándose o por grabarse para la cuenta, desde otra pantalla u otro perfil, el pedido nuevo se une a esa grabación (un solo uso del IPTV); al quitarlo de la Library se quita también de esa. La lista de grabaciones se pide sola cada minuto mientras algo se graba (cada 5 si no) para que todas las pantallas estén al día. No se tocó cómo cargan los canales ni el IPTV | Hecho; sin compilar ni probar en TV |
| Ninguna TV apagada sigue contando como viendo (el dueño: a Julio le salió "Too many people are watching" abajo porque la TV de arriba, apagada, seguía contada; "eso no puede volver a pasar… con más nadie"): **la causa:** al irse la app de pantalla (TV o cajita apagada, dormida, Home), lo que le dice a la cuenta "este TV está viendo" seguía avisando cada minuto, y el canal detrás de la Guía y el reproductor solo se pausaban (la conexión del IPTV seguía abierta). **Ahora:** (1) en cuanto la app sale de pantalla, deja de avisar y suelta ya todo lo que este TV tiene con la cuenta (TV en vivo y películas); el servidor tiene una acción nueva (`stop_device`, función `playback` ya desplegada) que termina todo lo abierto de ese TV; al volver a pantalla lo pide otra vez (si ya no hay espacio, dice "Too many people are watching" como siempre). (2) El canal detrás de la Guía y el reproductor **se paran** (no se pausan) cuando algo es del IPTV (canal, catch-up, película del IPTV): la conexión con el proveedor se cierra; al volver, el canal vuelve en vivo. Películas, series y grabaciones del Cloud DVR no usan el IPTV: se quedan en pausa como antes. (3) Si la cajita o la TV se apagan o se duermen, la app **se cierra**. Al abrirla otra vez vuelve al canal que estaba (como antes); si ese programa se estaba grabando en el Cloud DVR, abre la grabación **desde el minuto en que se salió** (10 segundos antes). (4) Si la cajita se apaga de golpe (se va la luz), no puede avisar: el servidor la deja de contar a los 2 minutos y medio, como antes. Pendiente de decidir: si la cajita se queda prendida con la TV apagada (sin HDMI-CEC), la app no se entera; se propuso un "Are you still watching?" tras varias horas sin tocar el control | Hecho; sin compilar ni probar en TV |
| Watch Live va para atrás a la grabación y vuelve al vivo (el dueño: "si está en vivo y yo le doy a Watch Live… para atrás, para grabado… para adelante, para live"): en el reproductor de TV en vivo, si lo que está dando ese canal ahora lo está grabando el Cloud DVR de la cuenta (lo haya pedido cualquier pantalla o perfil), la barra funciona como un DVR: ir para atrás entra a esa grabación en el minuto escogido (hasta su primer segundo, 5 minutos antes del programa), pausar el vivo y seguir sigue desde donde se pausó, y para adelante (o **Go Live**) vuelve al canal en vivo; llegar al final de lo grabado (la grabación va unos segundos detrás del vivo) cuenta como vivo. Los canales con catch-up del proveedor siguen igual para todo lo que no está en una grabación de la cuenta. La grabación se ve en ExoPlayer (como en el reproductor de grabaciones); al volver al vivo, el canal vuelve a su reproductor de siempre. La carga de los canales en vivo no cambió. Arreglo de paso: al volver a abrir la app en una grabación, el minuto ahora cuenta los 5 minutos que el grabador empieza antes (antes quedaba 5 minutos atrás); la lista de grabaciones ahora lee cuándo empezó de verdad cada una (`started_at`, que el website ya mandaba). Prueba nueva en `DvrRulesTest` (11 de 11 pasan en un arnés aparte con kotlinc y org.json, no es un build de Android) | Hecho; sin compilar ni probar en TV |
| ★ PRIORITY en las grabaciones del Cloud DVR (el dueño: "se graban 2 versiones… si el main falló, va para la segunda… y no se nota"; máximo 2 a la vez): al lado de "Add to Library" (la página del juego, el panel del programa en la Guía y en la página del canal, el banner de Sports, el banner de la liga y el menú de mantener OK en un juego) sale **★ Prioritize** (o **★ Priority on**) mientras el evento no ha terminado y la cuenta graba; si no estaba en la Library, lo añade primero. Si ya hay 2 con prioridad a esa hora, sale en el medio de la pantalla "Record … with priority?" con las 2 que la tienen (escoger una se la quita a esa y se la da a esta) y "No thanks (record it normally)". Las grabaciones con prioridad llevan la marca dorada **★ PRIORITY** al lado de ● REC / DVR en todos lados. El grabador (`recorder`, en RCTV Control) graba una segunda versión con otra conexión (otra versión del canal o, en un juego, otro canal que lo da); solo la principal sube a R2; si la principal se para, se congela o se daña, el respaldo sigue desde el mismo momento (se alinean por el sonido) y lo que no se usó nunca se sube. Website: columna `priority`, `dvr_set_priority`, `dvr_list` manda `priority`, `dvr_mark` cuenta 2 conexiones por una con prioridad (`supabase-dvr-priority.sql`, aplicado); la función `dvr` tiene la acción `priority` (versión 2, desplegada). Pruebas: las 37 del grabador y su prueba de punta a punta (con un caso de prioridad: el respaldo siguió sin perder ni repetir nada) pasan aquí; `DvrRulesTest` 11 de 11 en el arnés aparte (no es un build de Android) | Hecho; sin compilar ni probar en TV |
| "Are you still watching?" a las 4 horas (el dueño: la TV se apaga y la cajita se queda prendida, y la app no se entera): si este TV está contando como viendo (TV en vivo o película) y nadie toca un botón del control en 4 horas, sale "Are you still watching?" con la cuenta regresiva; cualquier botón dice que sí; sin respuesta en 60 segundos, todo se para, se sueltan las conexiones y la app se cierra (igual que cuando se apaga la cajita) | Hecho; sin compilar ni probar en TV |
| Guía de Schedules Direct solo en la cuenta Master (el dueño: "en mi cuenta master, mía nada más"; lo que no está en Schedule Direct sigue con el EPG del IPTV): el VPS de la Master hace cada día una guía pequeña con los canales de su tabla (por su nombre en el IPTV, los West 3 horas después, con temporada, episodio, nombre del episodio y fecha en que salió) y la sube privada a su R2; la página web solo le da permiso de leerla a la cuenta Master. En la TV, cada canal de la tabla que tiene programas ahora usa esa guía; los demás siguen con la del IPTV (y los de Puerto Rico sin ella, con la de San Juan). Si no se puede leer, se queda la última leída y luego la del IPTV: nunca deja la guía vacía. Otras cuentas: nada cambia | Hecho; sin compilar ni probar en TV (la lógica nueva probada aparte) |
| Categoría "Puerto Rico" para todas las cuentas (el dueño): primera en el menú de la Guía, con los 21 canales de Puerto Rico (los 10 que ya salían y los 11 que estaban escondidos); salen de Entertainment, News & Info, Latino y Sports y no van a ningún otro lado. La Guía completa sigue empezando con ABC, NBC, FOX, CBS y CW (Puerto Rico va después de las demás). En el Home no se añadió fila de Puerto Rico. "Telemundo 2" toma la guía de Punto 2 (2.2), como dijo el dueño. La guía guardada en la TV se vuelve a leer una vez | Hecho; sin compilar ni probar en TV |
| Cloud DVR: lo que se está grabando se ve desde el principio en el player de TV en vivo (el dueño: "si se está grabando el juego no me deja verlo desde el principio… quiero el mismo player del canal en vivo, para atrás o para adelante hasta llegar live"). "Start from beginning" de algo que se está grabando (Guía, página del canal, Library, Home, Sports, página del juego) abre su canal en el player de TV en vivo en el principio de la grabación: para atrás y para adelante por la grabación y para adelante hasta live (también en un canal de juego que no sale en la Guía). En el player de TV en vivo, un canal sin catch-up del IPTV pero que la cuenta está grabando ahora ofrece "Watch From Beginning" (antes no salía). Una grabación que todavía no tiene video (el grabador buscando el canal) no se ofrece hasta que lo tenga. Lo ya grabado (terminado) sigue en el player de grabaciones | Hecho; sin compilar ni probar en TV (reglas de grabación probadas aparte) |
| TV en vivo: un canal con DVR (catch-up del IPTV o grabación de la cuenta) que se trababa o se reconectaba se tomaba como "pausado": al volver, el player se iba para atrás a la grabación (o al catch-up), y al acabar volvía a live en otra versión, una y otra vez (el dueño: "versión 1, 2, 3, 1, 2, 3… no puedo ver un juego así", en los juegos de NBA grabados). Ahora solo una pausa de la persona sigue desde donde pausó; una grabación que no se puede ver vuelve a live una sola vez, diciéndolo, en vez de error o de intentarlo una y otra vez | Hecho; sin compilar ni probar en TV |
| Un show ya grabado se pone solo (el dueño: "cuando le damos a un show que ya está grabado sale solo, no tienes que poner nada"): en la Library (DVR COMPLETED, y sus tarjetas en las otras pestañas) una grabación terminada ya no pregunta "Play / Start from beginning": se pone enseguida, desde donde ese perfil la dejó o desde el principio si nunca la vio. Lo que se está grabando sigue preguntando "Watch Live / Start from beginning" | Hecho; sin compilar ni probar en TV |
| Home como YouTube TV (el dueño, con una foto de YouTube TV: "necesito que haga esto en los canales y programas grabados o en vivo del home"): un canal del Home (Live Now, las filas de categorías, Favorite Networks, el banner) cuyo programa se puede ver desde el principio (se está grabando en Cloud DVR, o el proveedor lo guarda: catch-up) abre un panel a la derecha, sin tapar el Home: "How would you like to begin watching?" con "Join live" (en vivo) y "Start from beginning" (la grabación, o el catch-up desde el principio del programa). Lo mismo un programa de la fila Catch Up que todavía está en el aire; uno que ya terminó se pone desde el principio como antes. Un programa que empezó hace menos de un minuto, o sin grabación ni catch-up, se pone en vivo sin preguntar. Solo el Home (lo pedido); Library, Sports y la Guía siguen como estaban | Hecho; sin compilar ni probar en TV |
| TV shows se graban, series no (el dueño: "NCIS es una serie… Jimmy Fallon es un TV show… Family Feud es un TV show… Below Deck es una serie… The Five es un TV show"): con Cloud DVR, Add to Library de un TV show (noticias, talk shows y late night, game shows, documentales como los de American Heroes Channel) lo graba cada vez que sale por primera vez, nunca las repeticiones (las reglas de la plataforma), aunque TMDB lo tenga como serie: desde la Guía, los detalles del programa y la pestaña Library del player. Se sabe por las categorías de la guía (Schedules Direct: Talk, News, Game show, Documentary...), si no por los géneros de TMDB (Talk, News, Documentary sin Drama/Crime/Reality...), si no por unos nombres conocidos (Family Feud, Jeopardy, Tonight Show, Jimmy Kimmel, The Five...). Las series (Sitcom, Drama, Crime drama, Reality, Soap...) y las películas siguen exactamente igual: a la Library por TMDB, sin grabar | Hecho; probado aparte con los ejemplos del dueño (14 pruebas de reglas); sin compilar ni probar en TV |
| DVR como YouTube TV (pedido del dueño): un equipo en la Library (My Teams, Add to Library de la página del equipo; todos los que ya estaban, por pedido del dueño) se manda a la página por perfil y por TV, y el servidor que graba sigue su calendario en ESPN: graba todos sus juegos de los próximos 8 días en el canal que sea, uno solo por juego aunque también se agregue a mano, lo mueve si cambia la hora, lo cancela si lo posponen (y vuelve con la fecha nueva), nunca vuelve uno que un perfil quitó. Una liga = sus equipos en My Teams (pedido del dueño). Programas: la regla aprende su serie de Schedules Direct y la encuentra por ella, por su nombre o por su nombre sin "- Repeat"/"Special Edition"; el programID dice las repeticiones; un cambio de hora mueve la grabación. El botón se llama exactamente "Add to Library". Página: supabase-dvr-engine.sql (ya puesto, probado con reglas de prueba y deshecho), dvr y dvr-server publicados. Auditoría y licencia de Schedules Direct: rctv-control/DVR-ENGINE.es.md (los datos de Schedules Direct solo para Master; para otras cuentas hace falta licencia comercial) | Hecho; TV: probado aparte (13 pruebas de reglas); grabador: 81 pruebas y la grabación completa; sin compilar ni probar en TV ni con la guía real del VPS |
| Revisar el canal antes de ponerlo (el dueño: "¿cómo tú no puedes saber antes?… si un canal está malo y el otro canal está bueno"): antes de que un canal en vivo empiece (el que el proveedor tiene más de una vez, o un juego abierto desde Deportes con otros canales), la TV lee la versión que iba a abrir un momento (hasta 3 s esperando los primeros datos y 2 s leyendo) y mira el reloj del propio video (MPEG-TS): ¿llega por lo menos tan rápido como se ve? Si sí, se pone enseguida (si el servidor manda varios segundos de una vez, ni espera los 2 s). Si llega lento o no llega nada, lee igual las otras versiones del canal (nunca de menos calidad, nunca West ni copia FAST, ninguna que se trabó en los últimos minutos aquí o en otra TV) y después los otros canales del juego, una a la vez, y pone la primera buena (si ninguna, la más rápida; si ninguna llega, la de siempre). En total nunca más de 8 s. Nunca dos conexiones: el canal de antes se para primero y cada lectura se cierra antes de abrir la próxima o el player. HLS y otros formatos no se pueden leer así: se ponen como siempre. Una versión que no llega, o llega a menos de la mitad, cuenta como trabada. Cuando pone otra, queda en Sentry como "Live channel stop: checked before playing: another version" (qué se probó, nunca la dirección) | Hecho; reglas y reloj probados aparte (8 pruebas también en la app); la lectura por la red, sin compilar ni probar en TV |
| Que todas las TVs aprendan juntas (pedido del dueño): lo que cada TV aprende de cada versión (cuántas veces se trabó, cuánto se vio bien) va a la página con las llamadas que la TV ya hace mientras ve (inicio y latido cada minuto: ninguna llamada nueva) y vuelve lo que vieron las otras TVs de la cuenta y el servidor que graba (VPS). Cada TV suma lo de las otras a lo suyo para escoger la versión, y no abre una que otra TV vio trabarse hace menos de 3 minutos. Una versión se conoce por una huella de su número de stream, nunca por su dirección (lleva el usuario y la contraseña del IPTV); el VPS hace la misma huella. Se olvida a la mitad cada 3 días, como en la TV. Página: tabla live_version_health (supabase-live-versions.sql, ya puesta), playback y dvr-server con lo nuevo | Hecho; probado aparte (huella igual a la del VPS, envío una vez y otra vez si no llegó, escoger lo que vieron las otras TVs, nunca menos calidad); sin compilar ni probar en TV |
| Live TV abre en la Guía (con logos y perfiles de canal) apenas cargan los canales; los programas dicen "Cargando la guía…" mientras llegan; en la página Channels, dejar OK presionado abre el perfil del canal | Hecho; sin probar en TV |

### "Customize your experience"

- Networks: la página no salía porque al abrir la app el IPTV de la cuenta tardaba más de 1.5 s en llegar y la página se quitaba. Ahora espera hasta 30 s cuando la cuenta tiene IPTV en el website (5 s si no). "Creating Your Experience" espera lo mismo (hasta 15 s).
- En todas las páginas, derecha en la última tarjeta de una fila va a Continue (antes bajaba a la próxima fila).
- Sin probar en TV; chequeo con stubs sin errores (no es un build).

- Sale la primera vez que un perfil abre en la TV, solo con plan Full y no en perfiles Kids.
  También sale una vez en los perfiles que ya existían. "Skip for now" no guarda nada y no vuelve a salir.
- Ligas → "My Sports"; equipos → "My Teams" (y Biblioteca); canales → lista Custom de la Guía
  (Top Channels en Home); series → Biblioteca.
- Solo se guarda lo que se cambia ahí: lo que el perfil ya tenía se queda.
- Al terminar sale "Creating Your Experience".

### Skip Ads (grabaciones terminadas)

- Solo en grabaciones **terminadas**: nunca en vivo ni mientras se graba.
- El VPS (grabador 1.8.0) busca los cortes con Comskip cuando la grabación termina. La app los
  recibe con la lista de grabaciones (`ad_breaks`).
- **Settings › Playback › Skip Ads:**
  - **Manual** (viene así): sale el botón "Skip Ad" en cada corte.
  - **Automatic**: el corte se brinca solo y sale "Ad skipped · Go back" unos segundos.
  - Se guarda en esa TV.
- Si vuelves atrás o rebobinas a un corte, no se vuelve a brincar solo.
- Pruebas: `SkipAdsRulesTest` y `DvrRulesTest` pasan (19) en un arnés aparte con stubs, que no es
  el build de Android. Falta build y probarlo en la TV.

### DVR de la cuenta, por show

- **Todos los perfiles** ven en **Library › DVR** todo lo que graba la cuenta, sin importar quién lo
  añadió. En la Library de cada perfil solo queda lo que añadió ese perfil.
- **DVR COMPLETED** muestra un cuadro por show o equipo (The Five, Miami Heat…) con cuántos hay
  grabados. Al abrirlo salen sus grabaciones, la más nueva primero, y Back vuelve al cuadro.
  - Lo que se añadió suelto (un juego, un especial) sale solo y se reproduce directo.
- **Home › Recently Recorded:** lo más nuevo de cada show, en todos los perfiles menos Kids. Se
  reproduce directo desde donde lo dejó ese perfil.
- **Quitar:** solo el perfil que lo puso puede quitarlo, desde su propia Library. Los demás no lo
  tienen en su Library, así que no pueden.
- La base dice de qué show o equipo es cada grabación (`supabase-dvr-shows.sql`, aplicado).
- Pruebas: `DvrShowsTest` y `DvrRulesTest` pasan (22 junto con Skip Ads) en un arnés aparte con
  stubs, que no es el build de Android. Falta build y probarlo en la TV.

### Fotos de los shows como YouTube TV

- **TMDB primero:** para todo lo que TMDB tiene, sea show, serie o película. Sale la foto con el
  título encima, o la foto con el logo del título.
- **Cuando TMDB no tiene foto,** sale la de la guía:
  - En la Master es la de Schedules Direct, con el título (grabador 1.9.0, `dvr-art`).
  - En las demás cuentas es la de su guía del IPTV.
- Aplica en la guía, los detalles, el player en vivo, y en Home: tarjetas en vivo, Catch Up y
  Recently Recorded.
- Hay una sola búsqueda en TMDB por título (`ProgramArtProvider`), la misma para la guía y para Home.
- Falta build y probarlo en la TV.

### Resume from last watch

- **En vivo, grabándose, y este perfil ya lo vio:** Watch Live · Resume from last watch · Start
  from beginning.
- **En vivo y no lo ha visto:** Watch Live · Start from beginning, como antes. "Join live" ahora
  dice **Watch Live**.
- **En vivo sin nada desde el principio:** entra directo.
- **Grabación terminada:**
  - Si la vio: Resume from last watch · Start from beginning.
  - Si no la vio: empieza sola desde el principio.
- **Películas y episodios en Continue Watching:** Resume from last watch · Start from beginning.
  El próximo episodio (sin empezar) entra directo.
- **Cuándo cuenta como "visto":**
  - Más de 1 minuto del show.
  - Si quedó en los últimos 2 minutos (o a menos de 2 minutos del vivo), cuenta como no visto.
  - Es por perfil, guardado en la TV.
- El player en vivo ahora guarda por dónde va el perfil en la grabación de la cuenta cada 10
  segundos, en vivo o yendo para atrás. Empieza después de 1 minuto viéndolo.
- Aplica en:
  - Home: tarjetas en vivo, Recently Recorded y Continue Watching.
  - Library › DVR.
  - Guía y página del canal: los botones van Watch Live, Resume, Start.
  - Sports en vivo y la página del juego.
  - El aviso del player al abrir un canal.
  - Continue Watching de las páginas de estudios y canales.
- El catch-up del proveedor (no grabado) sigue igual, porque no guarda posición.
- La página del título mantiene su propio botón Resume.
- En la página del juego, Watch DVR ahora pregunta solo si el perfil ya lo vio; si no, empieza
  desde el principio.
- Pruebas: `DvrResumeTest` (6) pasa con `DvrShowsTest` y `DvrRulesTest`: 24 en el arnés aparte,
  que no es el build de Android. Falta build y probarlo en la TV.

### Juegos: VPN, nombre del juego y stats desde cualquier lugar

- **VPN:** con VPN, ESPN no le contesta a la TV y por eso no salían los jugadores.
  - Ahora, si ESPN no contesta, la app pide el resumen completo del juego a la función nueva del
    website, `espn-game`. Esa función lo lee de ESPN desde un servidor en EE. UU.
  - Sin VPN todo sigue igual que antes: la función solo se usa cuando ESPN falla.
  - Si ESPN rechazó la TV, la app pregunta directo al website por 5 minutos.
  - Aplica en el panel de stats del player y en la página del juego.
  - `espn-game` está publicada (v1) y verificada igual al archivo. No se pudo probar en vivo desde
    aquí.
- **Nombre del juego en el player, como YouTube TV:**
  - NFL, NBA, MLB, NHL y college: "Visitante at Local". Fútbol: "Local vs Visitante". Una pelea o
    una carrera: su propio nombre.
  - Debajo salen la liga y el canal.
  - Sale igual en todas las versiones y canales del juego, en Now Playing y en el aviso de "Watch
    From Beginning".
- **Stats desde cualquier lugar:**
  - Desde Sports, Home, Library y Scores el juego ya venía dicho.
  - Desde la guía, los canales de Home, la página del canal o una grabación, el player ahora busca
    el juego del canal con la misma búsqueda que usa Sports: el programa de la guía, el canal del
    equipo, el canal con el nombre del juego, o la cadena que dice ESPN si hay un solo juego en ella.
  - En un canal de deportes lo busca a los 3 segundos. En los demás, cuando salen los controles.
  - Al cambiar a otro canal del mismo juego, el nombre y los stats se quedan.
- No se tocó cómo cargan ni cómo cambian los canales.
- Pruebas: `LiveGameTitleTest` (3) pasa en el arnés aparte, que no es el build de Android. La
  búsqueda del juego no se pudo probar en el arnés. Falta build y probarlo en la TV, con y sin VPN.

### Aviso de juegos: 10, 5 y 2 minutos antes (16 de diciembre)

- **Qué juegos:**
  - Los de los equipos de la Library del perfil (My Teams), en todas sus competencias.
  - También los juegos guardados en la Library.
- **Cuándo sale:** arriba, encima de todo, incluso del player, a los 10, 5 y 2 minutos antes.
  - A los 10 y 5 minutos solo avisa ("Atlanta Falcons at New Orleans Saints · NFL · Begins in 5
    minutes"). Se quita solo a los 10 segundos y no toma el control remoto.
  - A los 2 minutos sale **Watch**, ya seleccionado, y una **X**.
  - Watch abre el juego como Sports, en el canal que lo tiene (el pregame), sin preguntar por la
    grabación.
  - Back o la X lo cierran. Si no se toca, se quita 1 minuto después de que empieza el juego.
  - Un OK que se estaba apretando justo cuando sale no abre el juego.
- **De dónde salen las horas:**
  - Del calendario de cada equipo en ESPN, leído cada hora.
  - Otra vez 20 minutos antes de cada juego, por si la hora cambió o lo pospusieron.
  - Los juegos sin hora fija ("TBA" o "TBD"), pospuestos o cancelados no avisan.
- **Cuándo no sale:**
  - Si ya está viendo ese juego.
  - Si la app abre tarde, sale solo el aviso que toca en ese momento.
  - Sale uno a la vez, el juego más cercano primero.
- Pruebas: `GameReminderRulesTest` (5) pasa en el arnés aparte, que no es el build de Android. El
  aviso y la búsqueda no se pudieron probar ahí. Falta build y probarlo en la TV.

### Episodes de un show en el player y la pausa de una grabación (17 de diciembre, noche, para la próxima Beta)

- El dueño (fotos, Special Report grabado): en Episodes salía "Season 1 · E1 Episode 1, Aired January
  26, 1998" (lo que TMDB tiene). Quiere, como YouTube TV, los episodios grabados (Dec 14, 15, 16) y
  después los que vienen (17, 18, 19…), en cualquier TV show (news, talk, game show). Y en la pausa de
  una grabación, el logo del programa, no el del canal.
- Episodes (`LiveTvPlayerOverlay`): un TV show (la regla de la Guía, `DvrRules.isTvShow`, o que la
  cuenta tenga grabaciones de él) ya no usa los episodios de TMDB. `liveShowEpisodes`: sus grabaciones
  (las de su regla o su nombre), de la más vieja a la más nueva, y después sus próximas emisiones en
  este canal en la Guía (hasta 8): "On Now", la hora, y "Will record" si se va a grabar. La que suena
  dice "Playing". Escoger una grabada la pone aquí mismo, desde donde la dejó el perfil
  (`cloudRecordingStart`, `LiveDvrHandoff.pin`); la que está en vivo va a Live. Las series de TMDB
  siguen igual.
- Pausa (`PlayerScreen`): con una grabación en pausa, el nombre y el logo del show (TMDB), o su nombre
  si no hay logo, y su descripción; antes salía el logo del canal. El reloj sigue.
- Sin compilar ni probar en TV (revisión de sintaxis con kotlinc: sin errores).

### Shows añadidos a la Library desde cualquier lado se graban (17 de diciembre, noche, para la próxima Beta)

- El dueño: "añadí Jesse Watters y no se grabó nada… cualquier cosa que sea un talk show, un news show,
  deportes, que yo añada a la librería, automáticamente se graba lo nuevo, como YouTube TV".
- Causa: Jesse Watters Primetime está en la Library como serie de TMDB (añadida desde su página, no
  desde la Guía). Solo el Add to Library de la Guía grababa los TV shows. En la Library de ADMIN hay
  otros igual: The Five, Meet the Press, El Chiringuito de Jugones, Jugando Pelota Dura, Beat Bobby
  Flay, In Touch with Dr. Charles Stanley.
- Arreglo: `DvrLibraryShows` (empieza con la app): mira la Library del perfil; una serie que por sus
  géneros puede ser un TV show (Talk, News, Game Show...) se busca en la Guía por su nombre; si la Guía
  dice que es un TV show (la misma regla de la Guía, `DvrRules.isTvShow`), su próxima emisión (una
  nueva primero) va a Events como desde la Guía (`LiveEventLibrary.addProgram`): se graba y sigue el
  show (solo lo nuevo). Una serie de verdad (drama, comedia, reality) y las películas no se graban.
  Cada show una vez por perfil; si no está en la Guía todavía, se busca cuando la Guía cambie.
- Sin compilar ni probar en TV (revisión de sintaxis con kotlinc: sin errores).

### DVR: grabaciones directo, equipos y fotos (17 de diciembre, noche, para la próxima Beta)

- El dueño (1.18 Beta, fotos): en Library › DVR › Special Report, la grabación a veces abría Fox News
  en vivo. Quiere que toda grabación abra la grabación, rápido, en el mismo player de Live TV; que los
  equipos de My Teams graben sus juegos (76ers no grababa); y fotos de Schedules Direct en el DVR.
- Grabaciones (app): antes la ruta abría el canal en vivo y el player cambiaba a la grabación cuando
  la Guía tenía el canal, dentro de un minuto (`LiveDvrHandoff`, 60 s). Con la Guía tardando (la app
  cerrada por memoria en la Mi Box), se quedaba en vivo.
  - Nuevo `dvrOpenRoute`: pide la lista de la grabación antes de abrir, y el player arranca con ella
    como grabación (`LiveDvrHandoff.open`/`takeOpening`, `startWithCloudRecording`), en su canal en el
    player de Live TV, desde donde se quedó. No abre el canal en vivo antes ni espera la Guía.
  - Lo usan Library (DVR y eventos), Home (Catch Up y seguir viendo), Live TV y Sports. Si el canal no
    está en la Guía, sigue el player de grabaciones como antes.
- Equipos (Supabase, ya publicado): ESPN no le contesta al VPS ni a las funciones de Supabase; a la
  base de datos sí. `supabase-dvr-teams.sql`: cada 5 minutos (pg_cron + pg_net) la base de datos pide
  el calendario de 3 equipos (cada equipo cada 6 horas) y programa los juegos de los próximos 8 días con
  `dvr_schedule_game` (la misma del VPS: un juego es una sola grabación). Probado: 18 juegos nuevos
  (76ers: 21 y 23 de diciembre; Lakers, Heat, Pelicans, Alabama, Texas). MLB no tiene juegos ahora.
  - Primero se probó con una función (`dvr-teams`); ESPN no le contesta. Quedó publicada sin uso (sin
    llave, contesta 401): se puede borrar.
- Fotos: en R2 no hay ninguna foto de Schedules Direct de esos shows (dvr-art da NoSuchKey para FOX and
  Friends, Faulkner Focus, Special Report, Outnumbered, America's Newsroom, Bloomberg y Última
  palabra). El trabajo del VPS que las baja (`rctv-artwork.timer`) no las ha bajado: hay que correrlo
  en el VPS y ver qué dice.
  - `dvr_list` dice además `sd_image` (Master: el link dvr-art de la serie de la regla).
    `supabase-dvr-pictures.sql`, ya publicado.
  - App: la foto de una grabación: la suya, la de Schedules Direct de la Guía por el nombre del show,
    la de su serie (`sd_image`), y TMDB. La que no carga pasa a la siguiente (`DvrPictureFailures`).
    Antes TMDB ponía la foto de otra serie con el mismo nombre (Outnumbered, la comedia inglesa).
- Sin compilar ni probar en TV (revisión de sintaxis con kotlinc: sin errores).

### El Señor de los Cielos puso "El Genio de los Deseos" (17 de diciembre, cuenta ADMIN, para la próxima Beta)

- El dueño (fotos): S1 E1 de El Señor de los Cielos puso un archivo "El Genio De Los Deseos · S1 E1"
  (984 MB, Multi); en la lista también "El Senor De La Casa · S1 E1". Otro show con el mismo número
  de episodio.
- Causa en la app: en una serie, un título que no es el del show pasaba si la temporada y el
  episodio eran los pedidos (solo se rechazaba si el episodio no estaba claro). Las películas ya
  tenían la regla "solo su título".
- Arreglo: `TitleMatcher.anotherSpanishShow` + `SmartScoreEngine`: si el show tiene nombre en
  español (dos o más palabritas españolas: "el", "de", "los"...) y el archivo trae otro nombre en
  español, es otro show: se queda en la lista para escoger a mano, nunca se pone solo. Un nombre en
  otro idioma ("Lord of the Skies") sigue valiendo, y un show con nombre en inglés no cambia.
- Pruebas nuevas en `AutoStreamSeriesIdentityTest` (2); sin compilar (no hay compilador aquí).
- Addons de ADMIN (del panel, sin links): AIOStreams x4, Torrentio RD/PM/TB, Latinobrid TB y PM,
  Addon Latam y Multi Bridge (nuevo, solo en ADMIN). Multi Bridge saca links de 9 páginas web (sin
  debrid): por la regla del dueño la app nunca pone sola un link de una página, solo se escoge a mano
  en Sources. Por eso no fue él el que puso el episodio equivocado (además sus links no traen tamaño).
  No se pudo probar qué trae cada addon: sus links llevan las llaves de la cuenta y no se usan.
- Después el dueño pidió: "ese nuevo de Multi Bridge que sea solo español y LATAM como los otros de
  latino", y que sus links se puedan poner solos.
  - `MultiBridge` (nuevo): reconoce el addon por su id (`org.multibridge.stremio.cf`) o su nombre, y
    deja solo los links que dicen Latino ("Latino", "LAT", "LATAM", "es-419" o la bandera de México).
    Castellano, VOSE y los que no dicen el idioma no se quedan. Se aplica al pedir los links
    (`StreamRepositoryImpl.getStreamsFromAddon` y los links dentro de la ficha).
  - `LatamAdapter` también lee Multi Bridge: es uno de los servidores en español (como Addon LATAM),
    así que sus links se pueden poner solos y van en el mismo lugar que Addon LATAM.
  - No se vio cómo escribe Multi Bridge sus links (su link está en Vault). Si después de la
    actualización no sale nada de Multi Bridge, es que escribe el idioma de otra forma: hace falta
    una foto de sus links.
  - Pruebas: `MultiBridgeTest` (3); sin compilar.

### Revisión de Sentry del 17 y 18 de diciembre (para la próxima Beta)

- Cuenta de Julio ("Living Room TV", Mi Box): solo cortes de canal (RCTV-TV-4), 6 desde el 17:
  Pickleball TV (5) y Cooking Channel (1). La señal del proveedor llegaba más lenta que el video
  ("running dry"); la app reconectó sola cada vez. No se tocó la carga de canales (regla del dueño).
- Esa Mi Box está en 1.18.0-beta: estaba en 1.16 Beta, no corrió la 1.17 (salió de noche) y saltó
  directo a la 1.18 Beta. La regla "todas a Stable una vez" solo corría al abrir una versión Stable.
  - Arreglo: `UpdateChannel.resolve` pone en Stable una vez a toda TV que todavía no pasó por esa
    regla, aunque esté en una Beta; escoger el canal a mano (Settings › About) también cuenta como
    hecho y se respeta después. Esa Mi Box todavía recibe la próxima Beta (la versión que tiene ahora
    decide eso); al abrirla pasa a Stable y se queda en la 1.18 hasta que salga la 1.18 Stable.
  - Si la Mi Box del dueño tampoco corrió la 1.17, con la próxima Beta pasa a Stable una vez: se
    vuelve a poner Beta a mano y ya se queda.
  - Pruebas: `UpdateChannelTest` cambiado (4 pruebas); sin compilar (no hay compilador aquí).
- Cuenta Alice (Fire TV Stick 4K, 1.17, RCTV-TV-Z): en Detalles salió solo "Tt43349237" y "reinstall
  the addon". El título (IMDb tt43349237) no tiene detalles en el addon (título nuevo). El mensaje
  llevaba "ID: tt…" al final y la pantalla de error leyó lo de antes de los dos puntos como el nombre
  de un addon.
  - Arreglo: el mensaje ya no lleva el ID: sale "No se pudieron cargar los detalles de este título."
  - Y si ningún addon tiene el título, se busca en TMDB por su ID de IMDb (5 s máximo), como ya se
    hacía con los títulos de TMDB. Si TMDB lo tiene, abre Detalles con eso. No probado con ese título.
- Los demás de ayer y hoy ya estaban vistos o son de versiones viejas: Realtek y memoria en los TCL
  (RCTV-TV-V/T/W/5/R, 1.16, arreglados en la 1.17); Mi Box cerrada después de 2.8 horas en el player
  (RCTV-TV-S, 1.16, una vez, memoria bien); Shield cerrada en Home (RCTV-TV-6, 1.17, una vez, memoria
  bien, abrió de nuevo en 27 s, sin error de la app); cortes de canal del dueño anoche en la 1.18
  (Fox News y NBA TV, reconectó sola).

### Cierres en los TV TCL (16 de diciembre, cuenta de Arleen y la sala del dueño)

- Sentry, TV nuevo de Arleen ("TV TV", TCL Android 12, 1.8 GB): 6:09 PM la app se cerró
  (RCTV-TV-V/T): el driver de gráficos del TV (chip Realtek, `rtk_video_decompress_plane`) falló
  dibujando un video en un TextureView. El dueño aclaró: ella salió de la película (no la terminó)
  y en su TV la mini pantalla de arriba (Now Playing) nunca mostró imagen, solo negro. La barra usa
  un TextureView: es lo que falló.
- Cortes de canal en ese TV: Wapa América (2, pasó a la otra versión), Wapa Deportes (1). Son de la
  señal del proveedor; la app reconectó sola.
- La sala del dueño (TCL Android 11, 2 GB): 7:11 PM la app se cerró (abort, RCTV-TV-W/5) con la
  guía en 172,582 programas y el espacio de memoria del proceso (32 bits) casi lleno. Pasó 4 veces
  desde el 7 de diciembre en ese TV.
- Arreglos (escogidos por el dueño):
  - `DeviceClass`: si el TV decodifica video con el chip Realtek, la barra Now Playing no dibuja el
    video (sigue el sonido, la barra queda con el logo y el título). Las cajitas no cambian.
  - `LiveTvGuideWindow`: en un TV (no cajita) con unos 3 GB o menos, la guía guarda 12 horas
    adelante en vez de 36 (`LiveTvGuideLoader` y `AccountGuide`, y lo que se guarda en el TV).
    Mi Box, Shield, onn, Chromecast y Fire TV siguen igual.
- Trailers en esos TV (el dueño dijo que sí): en los TV con el chip Realtek, las páginas se quedan
  con la foto en vez del trailer: Home (el banner grande, el video de colección y las tarjetas),
  la página de detalles (el trailer solo después de unos segundos) y la recomendación al final de
  una película (como con trailers apagados). El botón **Trailer** de detalles sigue poniendo el
  trailer en pantalla completa, ahora directo a la pantalla (SurfaceView), como los recaps de
  Sports (que ya iban así). `TrailerPlayer` no dibuja un trailer dentro de una página en esos TV.
  Las cajitas y los otros TV no cambian.
- Pruebas: `DeviceClassTest` (2) pasa en el arnés aparte, que no es el build de Android.

### El DVR como YouTube TV: tarjetas y página de cada show (17 de diciembre, para la 1.18)

- El dueño (fotos de YouTube TV): las tarjetas del DVR con la foto y debajo una línea y el nombre
  grande; al entrar a un show, su página: el canal y cuántos hay, el nombre (o el logo del show si TMDB
  lo tiene), "New episode / Thu, Dec 17 · 7:00 PM" a la derecha, ✓ y la campana, y la fila de episodios
  grabados. Sus respuestas: foto del show por ahora (la del episodio después), ✓ y campana, sin meses.
- Library › DVR (`LibraryDvr.kt`): `DvrYtvCard`: la foto (TMDB primero, si no la de la grabación; sin
  foto, el logo del canal), el logo del canal pequeño abajo a la izquierda, "● REC" si se está grabando;
  debajo "Recorded 3 hours ago" (o "New 3 hours ago · 2 recorded" en un show) y el nombre en 19.
  Los juegos siguen con los escudos. Arreglado: la foto de un show ya no usa el logo del canal como foto.
- `DvrShowPage` (pantalla completa, Back vuelve al DVR en su tarjeta): episodios con la foto del show,
  cuánto dura ("1:01:00"), "VISTO"/barra roja de lo visto, "FOX News Channel · Recorded 3 hours ago" y
  "Dec 16 · Jesse Watters Primetime". Un episodio se escoge como antes: sin ver, toca directo; visto o
  grabándose, el panel del Guide.
- ✓: está en la Library del perfil que lo agregó; oprimirlo pregunta y deja de grabar los próximos
  (lo grabado se queda sus 4 días), como quitarlo de la Library. Otro perfil: avisa que solo el que lo
  agregó puede. Para eso Supabase `dvr_list` dice ahora `rule_origin` (publicado por mí;
  rctv-control `supabase-dvr-rule-origin.sql`).
- Campana (`DvrShowBells`, por perfil en esa TV): el próximo episodio nuevo se avisa arriba a los 10, 5
  y 2 minutos, como los juegos (`GameReminders`, "dvrshow:"); Watch abre su canal en vivo.
- Fotos (el dueño: "coje los backdrops de Schedules Direct"): en el DVR, la página del show y Recently
  Recorded va primero la foto de la grabación (en el Master, la de Schedules Direct con el título del
  show, como YouTube TV; nunca el logo del canal), y si no tiene, la de TMDB (`rememberDvrPicture`).
- Sin compilar ni probar en TV (revisado que no hay errores de sintaxis).

### Escoger cómo empezar un show o una grabación: el panel del Guide (17 de diciembre, para la 1.18)

- El dueño (foto del panel del Guide con *Red One*): "en cada grabación que haya sea lo mismo que en
  cualquier canal del guide… que salga la foto de arriba tranquila, bien bonita, con el nombre, resume
  from last watch o start from beginning… en grabación, en shows… en el home. Las películas se quedan
  como están". No le gustó el panel chiquito de la derecha ("se vio mal").
- Nuevo `ShowChoicePanel` (en `LiveTvProgramDetailsPanel.kt`): el mismo panel del Guide (40% a la
  derecha, lo de atrás oscurecido): la foto arriba (TMDB primero, si no la de la guía, con el nombre),
  la línea de episodio/categoría, "canal · Today, 7:00 PM", la descripción de la guía, y los botones
  con el mismo estilo: Watch Live, Resume from last watch, Start from beginning.
- Dónde: Home (un canal en vivo que se está grabando o que el proveedor graba, Recently Recorded con
  "Resume", Catch Up que sigue en el aire) y Library › DVR (grabándose o ya vista).
- Decisiones del dueño: en Home, un canal sin nada que escoger toca directo (como ahora); en el player,
  Networks cambia de canal directo. Lo que no se ha visto y ya terminó sigue tocando directo.
- No cambian: las películas y episodios (Continue Watching), las páginas de Sports y el player.
- Sin compilar ni probar en TV.

### 1.17: las grabaciones terminadas abrían el canal en vivo; fotos en el DVR (17 de diciembre, para la 1.18)

- El dueño (fotos, TV con la 1.17): al escoger *Special Report* en Recently Recorded sale el logo de
  FOX News y después FOX News en vivo, no la grabación. Pasa con todas las grabaciones terminadas.
- Causa (error mío en la 1.17): el player solo deja ir atrás a un canal que el proveedor graba o
  cuyo programa de ahora la cuenta está grabando (`dvrChannel`). Una grabación terminada no está en
  el aire ahora, así que el canal no la tomaba (`LiveDvrHandoff.take` nunca corría) y se quedaba en vivo.
- Arreglo: `LiveDvrHandoff.hasPendingRecording(channelId)`: mientras hay una grabación escogida
  esperando para ese canal, el canal puede ir atrás y la toma. Lo demás del player no cambia.
- Lo que sigue igual: el player abre el canal y enseguida pasa a la grabación, así que mientras
  carga sale el logo del canal (la pantalla de carga de Live TV).
- DVR (Library › DVR): cada grabación y cada show tienen su foto (la misma de Recently Recorded:
  TMDB primero, si no la de la grabación) con el logo del canal arriba, el nombre y debajo la fecha
  ("Wed, Dec 16, 7:00 PM") o "2 recorded", más grande (14 en vez de 12). "Recorded" (o "● REC")
  arriba a la derecha. Sin foto, el logo del canal en el medio. Los juegos siguen con los escudos.
- Sin compilar ni probar en TV.

### Los mensajes del website salen en cualquier pantalla (16 de diciembre, para la 1.18)

- El dueño: "quiero que salga en medio de todos sin tener que irse de la app… no importa si están
  viendo cualquier cosa". Antes, un anuncio de RCTV Control solo se buscaba al abrir o volver a la
  app, y solo salía en el Home.
- `MainActivity.watchForAnnouncements`: mientras la app está en pantalla, busca mensajes nuevos cada
  2 minutos (`ANNOUNCEMENTS_CHECK_MS`; `RctvPublicFiles.refresh` no pide más de una vez por minuto).
- El mensaje sale en el medio de cualquier pantalla, también encima de una película o un canal
  (es una ventana aparte, por encima del video). No sale sobre "Creating Your Experience".
- Sigue saliendo una vez por TV (OK lo cierra). Uno con fecha de inicio se mira otra vez en cada
  cambio de pantalla y cada vez que llega el archivo.
- Sin compilar ni probar en TV. No va en la 1.17 (ya publicada a las 9:12 PM desde 005e4c08c).

### Todas las grabaciones en el mismo player de Live TV (16 de diciembre)

- El dueño: "quiero que todo sea el mismo player… como YouTube TV". Antes, una grabación terminada
  (DVR, Library, Recently Recorded, Sports, el Guide) abría el player de las grabaciones; solo la que
  se estaba grabando abría en el player de Live TV.
- Ahora `dvrLiveRoute` acepta cualquier grabación que se pueda ver (grabándose o terminada): abre su
  canal en el player de Live TV, en el minuto donde el perfil la dejó (o desde el principio), con
  Networks, More to Watch, la línea de tiempo y Go Live. La línea de tiempo es la del programa.
- Al terminar una grabación vieja sigue a la próxima grabación de ese canal si hay, si no, al canal
  en vivo (lo que ya hacía con las que se estaban grabando).
- El nombre de una grabación de hace días sale de la grabación misma (la guía solo guarda 2 horas
  de lo que ya pasó): `LiveTvPlayerViewModel.programAt`.
- Skip Ad también en el player de Live TV: el player sabe qué grabación de la cuenta toca
  (`LiveDvrStart.recordingId` → `liveCloudRecordingId`) y usa sus anuncios; al volver a vivo se quitan.
- Library (eventos): también abre en el player de Live TV.
- Catch Up del proveedor: ya tocaba en el mismo player; si la guía todavía está cargando, ahora espera
  y toca ahí mismo en vez de abrir el otro player.
- El otro player queda solo si el canal de la grabación no está en el Guide.
- Igual que con las que se estaban grabando: el player abre el canal y enseguida pasa a la grabación,
  y para la cuenta cuenta como Live TV (una conexión IPTV) mientras está abierto.
- Sin compilar ni probar en TV.

### El nombre del programa grande en Live TV y en las grabaciones (16 de diciembre)

- **Deshecho el 17 de diciembre (para la 1.18).** El dueño, con la 1.17 en el TV: "No me gusta…
  se nota raro… como estaba antes el nombre… no ponerlo tan grande". El nombre vuelve a 22 en Live
  TV y al tamaño de antes en las grabaciones terminadas. Lo de abajo queda solo como historia.

- El dueño (foto de YouTube TV, "The Five"): en Live TV y en las grabaciones sale el nombre en letras,
  grande, nunca un logo. Las películas y las series siguen con su logo.
- Live TV (`LiveTvPlayerOverlay`, también un juego y lo que se graba): de 22 a 40 (`LIVE_TITLE_SIZE`).
- Grabaciones terminadas de Cloud DVR y Catch Up (`PlayerControlsOverlay`): de 24 a 40, igual que
  Live TV. Lo demás que usa ese player no cambia.
- Sin compilar ni probar en TV.

### La barra Now Playing salía negra en la Mi Box y el Shield (16 de diciembre)

- El dueño: desde hace poco, al salir de un programa con Back, la barra de arriba ya no se ve ni se
  oye (negra) en la Mi Box, su cajita y el Shield Pro.
- Causa (1.16, el cambio "que no consuma la conexión"): al salir de la pantalla del player, Android
  le avisa "ON_STOP" a esa pantalla, y el player soltaba el canal de IPTV aunque se había dejado
  tocando en la barra. Ya lo hacía bien con la pausa ("ON_PAUSE"), no con este.
- Arreglo (`PlayerScreen`): no lo suelta si se dejó tocando con Back. Si la app se va al fondo
  (botón Home, TV apagado), `MainActivity.onStop` sigue soltando lo que toca detrás, así que la
  conexión se sigue cerrando igual.
- En los TV con el chip Realtek la barra sigue sin video (sonido, logo y título), como se decidió.
- Sin compilar ni probar en la cajita.

### Fotos en las tarjetas de canales del player en vivo (16 de diciembre)

- El dueño (foto del Shield): las tarjetas de Networks solo enseñaban el logo del canal. Ahora
  enseñan la foto del programa que está en vivo, como YouTube TV y como las tarjetas en vivo de
  Home (`rememberProgramPicture`: la de TMDB con el título del show primero; si no, la de la guía),
  oscurecida, con el logo chiquito arriba, LIVE y la barra de progreso. Si no hay foto, sigue el
  logo grande. Lo mismo en los canales de More to Watch (la misma tarjeta).

### Cada error de la pantalla va a Sentry y al email del dueño (16 de diciembre)

- Pedido del dueño: "cuando salga un error en la pantalla, ese mismo error me lo manden ... yo no voy
  a estar diciendo a todo el mundo, mira, tomen foto". Escogió que vaya en la 1.17 y que se quite el
  switch para apagar el envío de errores.
- **Sentry (hecho, ya funciona):** alerta nueva "RCTV: every error from the TVs by email": cada
  evento del proyecto rctv-tv manda un email a raulfilmspr@gmail.com (sin esperar entre uno y otro).
  La alerta vieja de "high priority" sigue, así que esos pueden llegar dos veces.
- **App:**
  - `ScreenErrors` manda a Sentry cada error que se ve, con las mismas palabras (limpias de
    direcciones y llaves), dónde salió (toast, pantalla de error, player…) y la pantalla de la app.
    El mismo error en la misma pantalla va como mucho una vez por minuto, y como mucho 60 por hora
    por TV. `ScreenErrorRules` decide qué palabras son un error (inglés y español).
  - Dónde: todos los toasts de la app (70, por `RctvToast`; solo los que son error), la pantalla de
    error común (`ErrorState`: Home, detalles, búsqueda, colecciones, páginas de TMDB), el error del
    player (películas, series, grabaciones), la guía en vivo, la lista de versiones ("No streams
    found"), Sports, el recap, el trailer, las listas de la Library, el sync de subtítulos, la página
    de un actor y la activación (solo el mensaje, nunca el código).
  - `SentryWho`: cada reporte (errores, cortes de canal, cierres, bug reports) lleva la cuenta, el
    nombre del TV y el perfil, como los tiene el website (tags `account`, `tv`, `profile`).
  - El switch de Settings para apagar el envío de errores se quitó; si una TV lo había apagado,
    vuelve a mandar.
- No cubre (no son errores de la app): el PIN mal escrito ni otros mensajes de escribir mal.
- Pruebas: `ScreenErrorRulesTest` (4) pasa en el arnés aparte, que no es el build de Android. Falta
  build y verlo en la TV.

### Fotos de la barra en las grabaciones (16 de diciembre)

- Pedido del dueño: "si hay un programa que está grabado, me vas a poner el thumbnail como el Seekr
  que tenemos en las películas". Escogió que salga **también mientras graba** y que vaya en la 1.17.
- **Grabador 1.10.0 (rctv-control, `recorder/rctv_recorder/pictures.py`):**
  - Mientras graba, saca una foto de 320x180 cada 10 segundos de la grabación (de cada pedazo que
    sube), en un hilo aparte y con prioridad baja. El ciclo de la grabación nunca espera por las fotos.
  - Las guarda en R2 al lado de la grabación: hojas de 30 fotos (`pics/0000.jpg`…, 5 minutos cada
    una) y `pics/index.json`. La hoja que se está llenando sube como mucho una vez por minuto. Se
    borran con la grabación.
  - Primera versión: hacía las fotos dentro del ciclo de la grabación y la prueba completa falló en
    ★ PRIORITY (el cambio al respaldo se atrasaba). Se pasó a un hilo aparte y la prueba completa
    pasa entera (3 veces). Pruebas nuevas: 5 de reglas y 2 en la prueba completa.
- **`dvr-play` (publicada, versión 4):** con `&pictures=1` y el mismo permiso de la grabación,
  contesta la lista con la dirección firmada de cada hoja. Lo publicado es igual a lo de aquí.
- **App:**
  - Player de TV en vivo: al mover la barra por una grabación de la cuenta (grabando o terminada),
    sale la foto de ese momento sobre el punto, con la hora (como en las películas).
  - Player de grabaciones (lo terminado): la ventana que antes salía solo con el tiempo ahora trae la
    foto.
  - Solo se lee el pedazo de la hoja que hace falta; se guardan pocas hojas y fotos (unos 4 MB como
    mucho) y se sueltan al cerrar el player.
  - Archivos: `data/dvr/DvrPictures.kt` (reglas), `core/player/DvrPictureLoader.kt`,
    `SeekPreviewFrames.showRecording`, `LiveTvPlayerViewModel.cloudPictureAt`, la barra de
    `LiveTvPlayerOverlay`.
- Las grabaciones hechas antes del grabador 1.10.0 no tienen fotos (sale solo la hora). Cerca de lo
  en vivo puede no haber foto todavía (hasta un minuto o dos).
- Pruebas: `DvrPicturesTest` (5 pruebas, 21 revisiones) pasa en el arnés aparte, que no es el build de Android. El cargador
  compila contra piezas de mentira de Android. Falta build, instalar el grabador 1.10.0 y verlo en
  la TV.

### Tennis 2 Channel y logos de Tele 11 y WAPA (16 de diciembre)

- El segundo Tennis Channel del IPTV ("USA: Tennis Channel 2") ahora se llama **Tennis 2 Channel**
  y tiene su propio logo (T2 Live Tennis, el que mandó el dueño), en vez del logo del Tennis Channel.
- El nombre interno con el que se encuentran sus versiones no cambió ("Tennis Channel 2"); solo el
  nombre que se ve (cuarta columna de `live-guide-curated.json`). La guía y las versiones del canal
  no se tocaron.
- El logo va en `channel-logos-us.zip` como `tennis-2-channel.webp`. El paquete subió a la versión 2
  para que se vuelva a abrir.
- **Tele 11 (TeleOnce PR, Puerto Rico):** ahora usa el logo "tele11" que mandó el dueño, en vez del
  "11" del proveedor.
  - Va en una tarjeta blanca, porque el texto morado no se lee sobre el azul de la guía.
  - Va en el paquete como `teleonce-pr.webp`.
  - La lista de canales ahora puede darle a un canal su propio logo: es la quinta columna de
    `live-guide-curated.json`. Ese logo gana sobre el del proveedor y sobre el que se busca por nombre.
- **WAPA (WAPA PR):** ahora usa el logo blanco "wapa" con la bandera, el que mandó el dueño, sin
  el texto "es Puerto Rico" y con el fondo negro quitado. Así se ve sobre el azul. Va en el paquete
  como `wapa-pr.webp`.
- Falta build y verlo en la TV.

### Stable y Beta (16 de diciembre)

- El Release ahora tiene **Channel: Stable o Beta**.
  - **Stable** sale como "RCTV 1.17" y llega a todas las TVs.
  - **Beta** sale como "RCTV Beta 1.18" (pre-release) y llega solo a las TVs que estén en Beta.
- La primera versión Stable que abre cada TV la pone en Stable, una sola vez.
- Después de eso, la TV que se cambie a mano a Beta (Settings › About › Update channel) se queda en
  Beta, aunque salgan otras Stable.
- Plan del dueño: la 1.17 sale Stable para todos. Después, las nuevas salen Beta, las prueba él en
  su Mi Box y luego saca la Stable.
- Pruebas: `UpdateChannelTest` (3) y `VersionUtilsTest` pasan en el arnés aparte (10). El Release
  también corre las pruebas del updater antes de compilar.

### Grabaciones: el show desde el primer momento, nunca el nombre del canal (18 de diciembre)

- Pedido del dueño (probando la 1.19): al poner algo grabado salía primero el canal, después el
  episodio y después "Fox News Channel". Quiere el show y el episodio de inmediato, sin el nombre
  del canal.
- `LiveDvrHandoff.showing`: la grabación abierta (DVR, Home, Sports, Guía) o escogida en Episodios.
- Pantalla de carga: el logo del show (TMDB), y si no hay, su nombre. Ya no sale el logo ni el
  nombre del canal.
- Barra del player: el nombre del show y su episodio aunque la Guía no haya cargado. Nunca muestra
  lo que está en vivo ahora mientras pasa una grabación. El nombre del canal ya no sale debajo
  (tampoco en juegos grabados); el logo pequeño del canal se queda como siempre.
- Pausa: el show de la grabación aunque la Guía no haya cargado.
- Una grabación sigue siendo grabación si la Guía recarga y el canal no se encuentra un momento
  (antes se volvía "en vivo").
- No se tocó cómo cargan los canales ni el IPTV.
- Solo se revisó la sintaxis con kotlinc; no compilado ni probado en un TV.

### Botón DVR en las series (18 de diciembre)

- Pedido del dueño: "un botón al lado de Add to Library que ponga DVR, y si le doy ahí, pues esa
  serie se graba". Las series de TMDB (dramas, comedias) no se grababan al añadirlas a la librería.
- En la página de una serie, al lado de Add to Library: botón DVR (icono "DVR"; rojo cuando está
  puesto). Solo en series y solo en cuentas con DVR.
- Al ponerlo: `DvrLibraryShows.toggleDvr` guarda la serie (por perfil). Se busca en la guía por su
  nombre; la próxima vez que sale (una nueva primero) va a los Eventos de la librería como desde la
  Guía (`LiveEventLibrary.addProgram`): se graba y se sigue el show en ese canal, solo episodios
  nuevos, nunca repeticiones. Si no está en la guía todavía, se vuelve a buscar cada vez que la guía
  cambia.
- Al quitarlo: se borra ese evento de la librería y con él su regla de grabación.
- Sin cambios en Supabase ni en el grabador.
- Límite: se busca por el nombre de la serie en la app; si la guía la llama distinto, no la
  encuentra.
- Solo se revisó la sintaxis con kotlinc; no compilado ni probado en un TV.

### Series sin links que antes tenían (Carnival Eats, 18 de diciembre)

- Pedido del dueño: Carnival Eats (Cooking Channel) no tenía links; antes sí.
- Verificado desde el servidor (solo listas de links, sin poner ni bajar nada): AIOStreams trae 3 links
  del S1E1 y 1 del S5E3, todos "⏳ Waiting" (TorBox/Premiumize todavía tienen que bajarlos, no se
  pueden poner al instante). Torrentio, Latinobrid, Addon Latam y Multi Bridge: nada (Addon Latam solo
  su "Reportar un problema").
- Causa en la app: cualquier link, aunque no se pudiera poner, paraba las fuentes de último recurso
  de la app (PlayIMDb y las otras) y el catálogo del IPTV. Con solo links "⏳" o el "Reportar un
  problema", no quedaba nada que poner.
- Arreglo (`StreamRepositoryImpl.playsNow`): solo un link que se puede poner ya (no "⏳"/"download",
  no una entrada sin video) para las fuentes de último recurso y el catálogo del IPTV.
- No se tocaron los canales en vivo ni el IPTV en vivo.
- Solo se revisó la sintaxis con kotlinc; no compilado ni probado en un TV. No se pudo verificar desde
  aquí si las fuentes de último recurso tienen Carnival Eats.

### DVR: un solo reproductor, control completo y apertura directa (22 de diciembre)

Pedido del dueño (documento "RCTV Cloud DVR – Master Critical Playback Fix"): las tres cosas como un
solo paquete. Decisión del dueño: al llegar al final de lo grabado, pasa solo al canal en vivo en el
mismo reproductor de Live TV.

Causas encontradas (auditoría del código):
1. Reproductor de películas: `dvrPlayRoute`, el Home (seguir viendo) y Sports caían al "reproductor de
   grabaciones" (`dvrPlayerRoute`, contentType "dvr", pantalla de películas/series) cuando la guía no
   tenía el canal de la grabación o todavía no había cargado (`dvrOpenRoute` devolvía null).
2. Control mientras graba: sin canal de la guía (guía cargando o canal que no está) el reproductor no
   tenía `dvrChannel`, así que no había línea de tiempo: ni atrás ni adelante.
3. Canal primero: quedaba `dvrLiveRoute` (abría el canal en vivo y luego pasaba a la grabación).

Arreglo:
- `recordingChannel(recording)`: cuando la guía no tiene el canal (o no ha cargado), la grabación
  usa su propio canal como información (nombre y logo, sin dirección: no se abre nada del IPTV).
  `dvrOpenRoute` ya no devuelve null por eso; solo si la grabación no se puede ver o no hay playlist.
- Se eliminaron `dvrPlayerRoute` y `dvrLiveRoute`. `dvrPlayRoute`, el Home y Sports siempre abren el
  reproductor de Live TV directo a la grabación (piden la playlist dos veces antes de rendirse).
- `LiveDvrHandoff.openedChannel` + `LiveTvPlayerViewModel.channelFor`: el canal de la grabación abierta
  se mantiene mientras la grabación suena (no se cambia por otro cuando carga la guía).
- `dvrChannel`: la grabación de la cuenta tiene su control (atrás, adelante, pausa, empezar de nuevo)
  también mientras la guía carga.
- Go Live: va al canal de la guía (por id o por nombre). Si no hay canal en vivo (canal que no está en
  la guía), va a lo último grabado y sigue según entra más.
- El canal propio de una grabación no entra en los canales recientes ni se queda sonando detrás.
- Grabación y reproducción ya estaban separadas: graba el VPS; pausar, salir o adelantar en el TV no
  toca la grabación. La playlist del grabador es HLS tipo EVENT (crece y se puede adelantar/atrasar);
  lleva ENDLIST al terminar.
- Películas, series y canales en vivo: sin cambios.

Pruebas (T01–T20 del documento): ninguna ejecutada en un dispositivo; solo se revisó la sintaxis con
kotlinc. Todas quedan pendientes de probar en un TV.

### Deportes: el juego escogido es el que se ve y el que se graba (22 de diciembre)

Pedido del dueño (documento "Global Sports Event Mismatch & DVR Recording Integrity").

Casos reales encontrados:
- La grabación "Chicago Bears at Buffalo Bills" (19 dic, CBS) se grabó de "USA: Sports Grid", un
  canal de apuestas que tenía en su guía un programa con los dos equipos. El grabador aceptaba
  cualquier programa con los nombres de los equipos; la app ya tenía reglas para eso y el grabador no.
- En la cuenta de Arleen (20 dic), el juego abrió primero en el canal del proveedor "NFL: Pittsburgh
  Steelers", que no tenía el juego; con "Not the game" pasó a "NFL: Baltimore Ravens". Esa cuenta no
  tiene la guía de Schedules Direct, así que ningún canal confirmado por la guía tenía el juego y el
  canal del equipo (sin confirmar) iba primero.

Arreglo:
- App (`SportsGameChannels.teamChannelAiring`): el canal de un equipo cuya guía dice que tiene otra
  cosa (un programa sobre el juego, otro deporte, otro partido que no nombra a ninguno de los dos
  equipos) ya no se toma como el juego. Si su guía nombra a un equipo o no dice nada, sigue como antes.
- Grabador 1.10.2 (`channels.showing_game`): las mismas reglas de la app (canales que solo hablan de
  juegos como SportsGrid y VSiN; programas sobre el juego: pregame, betting, odds, preview, etc.); los
  dos equipos tienen que estar (por nombre, apodo o ciudad); ya no basta un equipo con "vs" (eso era
  otro partido); un programa de otro deporte no cuenta. `game_channels` tampoco toma canales "que no
  son el juego".
- Orden de canales sin cambios: primero el canal nacional/local confirmado por la guía, después los
  canales de los equipos.
- Límite: la app y el grabador no pueden ver la imagen; si un canal de equipo no tiene guía y pone
  otra cosa, sigue el botón "Not the game".
- Grabador: 100 pruebas pasan. App: solo revisión de sintaxis con kotlinc; no compilado ni probado
  en un TV.

### Grabador 1.10.3: los juegos solo del canal que tiene ese juego (22 de diciembre)

Pedido del dueño (documento "Motor inteligente de identificación y grabación de eventos deportivos").

Causa raíz (datos de Supabase): los tres juegos del domingo 20 (Saints–Buccaneers, Bengals–Panthers,
Falcons–Commanders) tenían como canal "Fox" (de ESPN, sin estación) y los tres se grabaron de "Es: Fox"
(el FOX de España). El grabador buscaba "Fox" por nombre; al no haber un "Fox" de EE. UU. con ese
nombre exacto, aceptaba el de otro país, y nunca verificaba que el canal tuviera el juego.

Arreglo (`job._game_candidates`, `channels.market_stations`, `team_markets`, `game_channel_groups`):
un juego solo se graba de un canal con una razón de que lo tiene, buscando en toda la lista del IPTV:
guía que nombra a los dos equipos a la hora del juego > cadena nacional > canal con el nombre del juego
> estación de su cadena en la ciudad de un equipo > canal de un equipo. Nunca una cadena de TV abierta
por su nombre solo, ni un canal de otro país (para las ligas de EE. UU.; salvo Canadá y el Reino
Unido), ni canales que solo hablan de juegos, programas sobre el juego, otro deporte u otro partido.
Si ninguno lo tiene, no se graba (nota "No channel with this event could be recorded"). Cada grabación
deja en el registro los canales encontrados y la razón.

Pruebas del grabador: 109 pasan, incluidas las de NFL (FOX regional, guía, cadena nacional), NBA
(paquete del juego), NHL (otro deporte), fútbol (otro partido), canal que falla y ningún canal. Sin
probar con la lista real del IPTV ni un juego real.

### Películas y series: lo que ya está en la nube de Real-Debrid, TorBox o Premiumize (22 de diciembre)

Pedido del dueño (documento "Movies & Series playback, debrid providers, addon resolution & cloud
library"; ejemplo: Treehouse Masters S1E1 sin links, aunque añadió la temporada 1 a su Real-Debrid).

Verificado desde el servidor (solo listas de links): AIOStreams y Torrentio responden. Treehouse
Masters S1E1 tiene 6 links en AIOStreams y 1 en Torrentio RD, todos sin estar listos ("⏳ Waiting",
"[RD download]"). Los servicios funcionan; esos archivos no están listos en ellos.

Causa: la app no miraba la nube de la cuenta para buscar un título. Lo que el dueño añade a mano a su
Real-Debrid solo sale si es el mismo torrent que trae un servidor. Real-Debrid ni siquiera tenía
lectura de su nube en la app (TorBox y Premiumize sí, solo para el botón Cloud de la librería).

Arreglo:
- `CloudTitleMatcher` (nuevo): qué archivo de la nube es la película o el episodio: el título al
  principio del nombre ("Lost in Space" nunca es "Lost"), S01E01, 1x01, "Season 1 Episode 1",
  S01.E01, o el "E01"/"01 - …" de un paquete de temporada (temporada por la carpeta o el torrent,
  también rangos S01-S03); el año de una película (±1); solo videos (nunca sample, trailer, extras
  ni subtítulos).
- `CloudTitleSources` (nuevo): busca en las tres nubes a la vez (cada una con su límite de 8 s; una
  que falla no para las otras), lee la lista de cada nube otra vez si tiene más de 90 s (lo recién
  añadido sale sin reiniciar), y saca la dirección para ver solo del mejor archivo de cada una
  (TorBox: su enlace de descarga; Premiumize: el enlace del archivo; Real-Debrid: `torrents` +
  `torrents/info` + `unrestrict/link`). Sale con el nombre de la app (nunca el del servicio) y como
  listo ("⚡"), así que el Auto Stream lo puede escoger.
- `RealDebridApi.listTorrents` (nuevo), `TmdbService.titleNames` (nombres y año del título).
- `StreamRepositoryImpl`: la búsqueda en la nube va en paralelo con los servidores; solo si la cuenta
  tiene algún servicio de debrid.
- PlayIMDb (la fuente que el dueño llama "IMDb TV") ya va dentro de la app como última opción; desde
  el 18 de diciembre también busca cuando los servidores solo traen links que no están listos. No se
  puede verificar desde aquí si tiene un título.

Pruebas: `CloudTitleMatcherTest` (4 pruebas, pasan con JUnit aquí). El resto solo revisado con kotlinc;
no compilado como app ni probado con las nubes reales ni en un TV.

### Skip Ads: los cortes completos y el botón siempre prendido (22 de diciembre)

Pedido del dueño: a veces, después de Skip Ad, siguen saliendo anuncios (shows y juegos); el botón
Skip Ad debe quedarse prendido toda la grabación (no irse como Skip Intro) y saltar los anuncios.

Encontrado (Supabase, últimos 5 días): los cortes de Comskip salen a veces partidos en pedazos con
un minuto del "show" entre ellos (un promo o un anuncio que no vio), p. ej. 4698–4742 s y 4802–4836 s
en un juego de la NBA. Saltando el primero, el resto del corte seguía.

Arreglo:
- App (`SkipAdsRules.intervals`): dos cortes con menos de 75 s entre ellos son uno (sirve también
  para las grabaciones que ya están hechas, sin volver a analizarlas).
- Grabador 1.10.4 (`ads.JOIN` = 75 s; `max_commercialbreak` = 600 como el límite de 10 min).
- Botón siempre prendido (`SkipAdsRules.ANYTIME`, `SkipIntroButton`): en toda grabación terminada,
  aunque no se hayan encontrado cortes; nunca se esconde solo. Al darle: dentro de un corte, al final
  del corte; si un corte empieza en menos de 90 s, al final de ese corte; si no, 30 s adelante (un
  anuncio; otra vez, el siguiente). Cuando los controles no están, el botón tiene el foco: OK salta;
  Arriba o Abajo abren los controles.
- Automático sigue igual: salta cada corte encontrado al empezar, con "Go back".
- Pruebas: grabador 111 pasan (una nueva del corte partido). App: revisión de sintaxis con kotlinc y
  una prueba rápida de SkipAdsRules aquí; no compilado ni probado en un TV.

### Errores de Sentry de la semana (22 dic 2026)

Se revisaron los 25 errores abiertos de los últimos 7 días. Arreglado en la app:
- **"Failed to initialize player"** (RCTV-TV-11, 6 veces, Living Room TV, Mi Box, SHIELD; la última
  al volver del protector de pantalla): un arranque del reproductor que otro arranque reemplazó
  durante su pausa (canal cambiado otra vez, vuelta del protector, el otro motor) fallaba al
  construir con la pieza que el otro ya había quitado. Ahora ese arranque viejo se retira sin error.
  Si vuelve a salir, el reporte dice qué falló (solo el tipo de error).
- **Prueba de velocidad de internet**: el servidor de prueba empezó a rechazar (403) el tamaño que
  pedía la app, en todos los TVs, cada 10 minutos. Sin velocidad medida, la app usaba la adivinanza
  del Wi-Fi (que antes limitaba plays a 720p). Ahora pide tamaños que el servidor sí da (20 MB, si
  no 10 MB; revisado hoy) y, si falla, no repite hasta una hora después.
- **Archivos de la website que no existen** (`streaming_services.json`, `row_layout.json`): la app
  los pedía cada 2 minutos en cada TV (~700 errores al día en el servidor). Ahora, si no están
  publicados, no los pide otra vez hasta 30 minutos después. Lo demás (anuncios, banners) igual.
- **Guía de canales de Puerto Rico (Gracenote)**: rechaza todos los TVs (403) desde mediados de
  diciembre; se pedía 9 veces en cada carga de la guía. Ahora, si rechaza, no se pide por 12 horas
  (los canales de PR siguen con la guía del proveedor, como ya estaban). Reemplazo: pendiente.
- **"This title's details couldn't be loaded"** (RCTV-TV-19): el id de un episodio ("tt…:1:3") se
  busca en TMDB por el de su serie; y el reporte dice qué título falló, para rastrear el próximo.

No son de la app (se dejaron como están):
- Reconexiones de canales en vivo (RCTV-TV-4, 79; RCTV-TV-B, 10): la señal del proveedor se
  detiene y la app reconecta sola (Pickleball TV 38 veces). A&E y Discovery de madrugada (RCTV-TV-17,
  RCTV-TV-16): ninguna versión del canal daba imagen.
- "Game moved to another channel" (RCTV-TV-14): es el aviso de la app al cambiar de canal el juego.
- Código equivocado (RCTV-TV-18), búsqueda por voz sin voz (RCTV-TV-10), juego cerrado a los 4 s
  sin error (RCTV-TV-G, parece Back).
- Link vencido (RCTV-TV-13, Fire TV de Alice en 1.17.0) y "Movie won't play" (RCTV-TV-Y, Arleen en
  1.16.0): versiones viejas.
- Cierres del sistema por memoria y crashes nativos (RCTV-TV-6, 15, 12, S, X, R, K, D, 5, V, T, W):
  la mayoría en versiones viejas (1.16 a 1.18) en TVs que no se han actualizado; el decodificador
  Realtek del TCL (RCTV-TV-V) y el espacio de memoria de 32 bits del TCL (RCTV-TV-K). La Mi Box se
  cerró con la memoria de Java casi llena mientras la guía cargaba (RCTV-TV-6): arreglarlo toca la
  carga de la guía, que no se toca sin permiso del dueño.

No compilado ni probado en un TV: revisión de sintaxis con kotlinc.

### Lo grabado en Continue Watching (22 dic 2026)

Pedido del dueño: en el Continue Watching del Home, además de series y películas, los shows y juegos
grabados que se están viendo; si no se ha visto, no sale. Decisiones del dueño: en todos los TVs de la
cuenta, mezclado por fecha con lo demás, y al darle pregunta primero.
- Sale una grabación que el perfil vio más de 1 minuto del show y no terminó (los últimos 2 minutos
  cuentan como terminado). Se quita sola al terminarla o cuando la grabación se borra (4 días).
- Al darle: Watch Live (si todavía se está grabando y la Guía tiene el canal), Resume from last watch,
  Start from beginning. Opciones (mantener OK): Details (el mismo panel), Start from beginning, Remove.
- En todos los TVs: el punto se guarda en la cuenta (tabla `dvr_progress`, `supabase-dvr-progress.sql`,
  ya aplicada; función `dvr` con `progress` y `progress_save`, ya publicada). La TV manda sus cambios
  30 s después (o al quitarla), y lee los de los otros TVs con la lista de grabaciones (cada 1-5 min) y
  cada vez que el Home sale en pantalla. Lo que el TV tenía antes se sube la primera vez.
- Cada perfil el suyo; no en perfiles Kids; no si Continue Watching está apagado.
- Pruebas: `DvrProgressMergeTest` (5) y una revisión del guardado con preferencias de mentira; sintaxis
  con kotlinc. No compilado ni probado en un TV.

### Panel de opciones igual al del Live Guide (22 dic 2026)

Pedido del dueño (con fotos): el panel azul simple "How would you like to begin watching?" no sale
nunca más; todo panel de opciones al lado es como el del Live Guide (foto grande con el logo arriba,
la info, la descripción y los botones).
- Continue Watching de películas y series, en todas las pantallas: foto del título con su logo;
  episodio y nombre, año (películas) y géneros; cuánto falta; la descripción; Resume from last watch /
  Watch From Beginning.
- Juegos grabados en Sports (página del juego y la lista de juegos): el mismo panel con la foto del
  juego, en vez de la ventana del medio.
- Home: el panel simple que quedaba de reserva también es el del Guide.
- Botones con las palabras del Guide en todos lados: Watch Live, Resume from last watch, Watch From
  Beginning (también en el botón de grabación del panel del Guide).
- Se borraron los dos paneles viejos (BeginWatchingPanel y DvrChoiceDialog): ya nada los usaba.
- No cambia: las opciones de mantener OK y el aviso dentro del reproductor (el dueño no los escogió).
- Sintaxis con kotlinc. No compilado ni probado en un TV.

### Menos llamadas al servidor (22 dic 2026)

El plan gratis de Supabase da 500,000 llamadas a funciones al mes; se estaban usando ~13,600 al día
(~82%). Decisión del dueño: el VPS pregunta cada 30 segundos (no más lento) y los TVs cada 3 minutos.
- Grabador 1.10.5: pregunta por los trabajos cada 30 s (antes 20 s) y esa misma pregunta dice que
  está vivo (con su versión); el latido aparte va cada 10 minutos (antes cada minuto).
- Función `dvr-server`: `jobs` con versión cuenta como latido. Función `dvr`: la lista trae dónde
  dejó cada perfil cada grabación (ya no hay llamada aparte para Continue Watching).
- App: la lista de grabaciones cada 3 minutos mientras hay algo programado o grabando (antes 1), y
  cada vez que el Home sale en pantalla; la Library igual. Los cambios de Continue Watching se mandan
  solo cuando hay.
- Estimado: ~9,500 llamadas al día (~57% del límite). Diferencia que se nota: un show que ya está al
  aire empieza a grabar en máximo 30 s (antes 20 s); en los otros TVs las marcas salen en máximo 3 min.
- Orden para instalar: primero las dos funciones del servidor (las publica Claude), después el
  grabador 1.10.5 en el VPS, y la app en la Beta.

### Skip Ad solo en los anuncios y Networks con canales en las grabaciones (23 dic 2026)

Lo que el dueño vio con el Beta 1.19.2 (fotos de Jesse Watters Primetime y America's Newsroom):
- Skip Ad se quedaba en pantalla todo el programa. Regla del dueño: "solamente cuando está el
  anuncio… no se desaparece… y sigue normal el programa sin el botón". Se quitó el Skip Ad de siempre
  (el del 22 dic): sale solo mientras pasa un corte de anuncios encontrado, se queda todo el corte (no
  se va como Skip Intro) y al terminar el corte se va. Los pedazos de un mismo corte siguen siendo uno.
- Con los controles del reproductor en pantalla (Networks, Episodes…) Skip Ad no sale: "cuando yo pongo
  esas cosas, esto se desaparece". Solo a pantalla completa (`SkipAdsRules.hiddenWithControls`).
  Skip Intro de películas y series no cambia.
- Networks salía vacío al ver una grabación abierta desde Library, Continue Watching de Home o Sports
  (solo Live TV, un canal de Home, News y Sports le daban los canales al reproductor). Ahora el
  reproductor los toma él mismo del Guide cuando no tiene (`LiveTvPlayerViewModel`), nunca encima de
  los que ya tiene; si el Guide no está cargado lo carga (sin leer otra vez uno viejo mientras algo se ve).
- Prueba: `SkipAdsRulesTest` (6, dos nuevas). Sin probar todavía en la TV.

### Subtítulos: la app avisa sola cuando no logran sincronizar (23 dic 2026)

El dueño vio Young Sheldon T3E12 en la Mi Box (1.19.2) con los subtítulos desfasados. Revisado: el
código de los subtítulos y su sincronización no cambió desde 1.17.0; el episodio tiene 11 subtítulos en
inglés (incluidos de BluRay, como sus fuentes). Desde aquí no se ve qué hizo la sincronización en la TV.

- Ahora la app manda sola el mismo reporte de "Subtitles not working" (con las últimas 600 líneas de su
  log, donde la sincronización escribe cada paso), marcado "Auto report" en Sentry, cuando: ningún
  archivo del idioma encaja ("no_match", dice si oyó el sonido del reproductor o no), el subtítulo tiene
  muy pocas líneas, es de otra velocidad de cuadros que no se puede estirar, hubo un error, la persona
  movió el retraso a mano o aguantó OK en CC (`reportSubtitleSync`).
- Una vez por video y máximo 5 al día por TV (`BugReports.submitAutomatic`). No sale en la lista de
  problemas de la persona. Nunca una dirección.
- Lo que se sospecha (sin confirmar): en la Mi Box la sincronización solo oye el sonido que el
  reproductor decodifica; con audio Dolby/DD+ que pasa directo a la TV no hay nada que oír.

### Subtítulos y canales en vivo: lo que dijeron los reportes de la 19.4 (24 dic 2026)

Dueño: "Verifícate los subtítulos, verifícate los canales en vivo y arréglame esos errores".
Reportes RC-KMPK4Y y RC-DN3MYV (Young Sheldon T3E12 y T3E13, Mi Box, 19.4, 2:51 a 2:57 AM):

- **E12:** la app puso unos de AIOStreams (los escogidos antes en ese episodio) que iban ~6 s fuera.
  La Mi Box tardó 2 minutos en encontrar unos de OpenSubtitles que sí cuadraban (+6150 ms): tiene que
  oír ~45 s del reproductor, y OpenSubtitles rechazó 10 archivos ("too many requests") porque se
  pedían 6 a la vez; esos no se compararon. El dueño aguantó OK en CC cerca del final y la app botó
  lo que había oído: el episodio se acabó antes de volver a cuadrar.
- **E13:** la app puso los subtítulos que vienen dentro del video, pero salieron ~6 s fuera (dueño:
  "estaban fuera de tiempo"). **Causa:** el ajuste de +6150 ms de E12 se quedaba puesto al pasar al
  próximo episodio (`subtitleDelayMs` del estado nunca volvía a cero; solo se cargaba el guardado si
  había uno). También al cambiar de subtítulos en el mismo video se quedaba el del archivo anterior.

Arreglos (los tres con el OK del dueño):
1. **El ajuste es de su video:** al empezar otro video (episodio o fuente) se pone el ajuste guardado
   de ese video, o ninguno (`subtitleDelayOwner`, `subtitleDelayOwnerNow()` en
   `preparePlaybackBeforeStart`). Un reintento del mismo video lo deja como está.
2. **Otro subtítulo empieza sin el ajuste que la app puso para el anterior** (`subtitleDelayByApp`,
   `clearAppSubtitleDelay`); el que la persona puso a mano en esta reproducción se respeta. El guardado
   de ese video se borra para que no vuelva.
3. **Lo oído se queda para el mismo video** (`LiveSpeechTap.start(video)`; `stop` ya no lo bota): otro
   subtítulo, o OK en CC, cuadra enseguida con lo ya oído. Otro video empieza de cero. Prueba nueva en
   `LiveSpeechTapTest`.
4. **Otros archivos del idioma: 2 a la vez** (eran 6) y los que no se pudieron bajar se piden otra vez
   después de 3 s (`SIBLINGS_AT_ONCE`, `SIBLINGS_RETRY_PAUSE_MS`).

Queda: en la TV del dueño, T3E13 (esa fuente) puede tener guardado el ajuste malo de +6150 ms de
anoche; con el arreglo 2 se quita solo al cambiar de subtítulo, o con "reset" en el control del ajuste.

**Canales en vivo** (Sentry RCTV-TV-4 y RCTV-TV-B): no es nuevo de la 19.4 (112 veces desde el 7 de
diciembre, todas las versiones y varias TVs). Siempre "no picture on first start": el canal no da imagen
en 15 s (8 s si tiene otra versión) y la app se reconecta sola. Anoche en la Mi Box: A&E (2:50 AM) el
servidor del proveedor rechazó la conexión segura 9 veces en sus dos versiones (SSLHandshakeException;
la app no se salta la conexión segura); Cooking Channel nunca dio imagen en 3 intentos (una sola
versión: caído en el proveedor); Food Network, Bravo, Game Show Network y REELZ una reconexión cada
uno. **Arreglo (OK del dueño):** esos avisos ahora llevan las últimas 300 líneas del log de la TV,
limpias como las de los reportes (`LiveStopNotes`, leído fuera del hilo del reproductor). No cambia cómo
cargan los canales. Sin compilar todavía; la próxima Beta es **19.5** (1.19.5 sería menor que 19.4).

Pruebas: `LiveSpeechTapTest` y `SubtitleAlignerTest` pasan (15/15) en el arnés local de Kotlin (no es una
compilación de Android).

**Grabación que se iba sola al canal en vivo (24 dic, 1:55 PM, dueño con fotos):** Bulls–Heat abierto
desde Home: a la 1:55 la grabación ("Chicago Bulls at Miami Heat", con su barra), a la 1:56 el canal en
vivo "NBA 7: Chicago Bulls vs Miami Heat 7:30 PM ET", sin poder ir atrás ni adelante. Dueño: no hizo
nada, no salió ningún mensaje. Logs de Supabase: la lista de la grabación se pidió a la 1:54 y a la 1:55
y nunca más. Lo único que va al vivo sin mensaje: el aviso de "la grabación se acabó"
(`liveRecordingEnded`) de una grabación de la cuenta ya terminada iba a `dvrPlayAtOrLive(fin + 1 s, true)`
→ sin otra grabación después → `dvrGoLive()`. (El de un error también iba al vivo, con un aviso.)
Causa exacta de que el reproductor diera "se acabó" a los 5 minutos: sin confirmar (no hay log de esa TV).
Arreglo (dueño: "Cuando hay un recording, se queda con el nombre de recording"; al final "se queda al
final"): una grabación de la cuenta ya terminada **nunca se va sola al vivo**: si "se acabó" lejos de su
final, sigue desde donde estaba (máx. 2 veces, log "DVR: the recording ended at…"); en su final, la
próxima parte si hay otra grabación, si no se queda ahí con su nombre y su barra; con un error se abre
otra vez donde estaba (máx. 2) y si no, queda el error en pantalla. Solo "Go Live" va al vivo. Lo que
se está grabando todavía sigue igual (al final de lo grabado, en vivo). Sin compilar todavía.

**Cajita de Key Plays más pequeña (24 dic, dueño con foto de YouTube TV):** "Eso está muy grande y no se
puede ver la pantalla… no tapa tanto la pantalla". Ahora es como la de YouTube TV: "1 of 9 key plays" y
la foto redonda del jugador (o el logo del equipo, o la silueta de una persona), nada más
(`KeyPlaysBadge`). El nombre, la jugada y el marcador siguen en la pestaña Key plays. En su primera foto la
jugada de Okoro (1er cuarto 11:13) salía con el programa de antes del juego: la jugada está colocada antes
de tiempo (pendiente de revisar, igual que en la NFL).

**Botón de stats en las grabaciones de juegos y sin "Exit Key Plays" (24 dic, dueño con fotos):** "todo
el tiempo que está recording o que tenga live o lo que sea en un juego, tiene que tener este simbolito de
los scores, stats y key plays. Y quita el key plays abajo". En una grabación el panel buscaba el juego de
lo que el canal da ahora (no el grabado), así que no salía el botón. Ahora la grabación de un juego que
ESPN conoce le da su juego al panel (`DvrLinks.espnGameOf`: "espn:basketball:nba:401…", `recordingGame`
en PlayerScreen) y sale el botón con Scores, Stats y Key plays. Quitado el botón "Exit Key Plays" de los
controles; para salir de las Key Plays: mover la barra a mano (sigue desde ahí, `dvrScrub`) o Go Live.

**Muchas más Key Plays, sin límite (24 dic, dueño):** "si el juego tiene 40 jugadas, pon 40, pon 50, pon
60, no me pongas 16" (YouTube TV ~48 en la NFL). Grabador 1.11.5: NFL también terceras/cuartas
convertidas, cuartas paradas y avances de 10+ yardas (Patriots–Chiefs 47, eran 17); NBA cada triple,
clavada y tapón (Pistons–Thunder 62, eran 6); universidad 37 (eran 10); béisbol cada hit. Hockey y fútbol
igual (ESPN no da más). Los keyplays.json viejos se rehacen solos. App: la etiqueta "4TH DOWN STOP"
(`keyPlayTag`); las demás nuevas salen solas ("FIRST DOWN", "BIG PLAY", "BLOCK", "HIT").

**Key Plays cortadas (24 dic, dueño):** "cuando llega el touchdown, ya, se quita la jugada... que termine
completo". Lo vio en Patriots–Chiefs (retraso medido ~23 s). Arreglo en el grabador 1.11.4 (rctv-control):
cada jugada sigue bastante más después de la anotación (touchdown 32 s en vez de 18, triples 12 en vez de
6, gol 20 en vez de 10...) y los keyplays.json viejos se rehacen solos. La app no cambia. Sin confirmar si
además el retraso medido se queda corto en la NFL (las jugadas empiezan bastante antes del snap).

### Add to Library en el reproductor: graba enseguida y se puede ir para atrás (23 dic 2026)

El dueño: "le doy a tu library el juego, rápidamente se graba automáticamente. Y automáticamente en el
player donde yo estoy viendo el juego, ¡boom! Ya, puedo ir para atrás… No tenga que salir del player…
Como YouTube TV". Y: "nunca se graban repeticiones"; series y películas como están; un aviso pequeño
abajo a la derecha, "recording" arriba en rojo y "you can go back now" abajo.

- Lo que se pide grabar mientras está en el aire (desde el reproductor o desde cualquier pantalla de
  esta TV) se pregunta cada 15 segundos, no cada 3 minutos, hasta que ya se puede ver (máximo 4
  minutos; `CloudDvr.waitUntilPlayable`). El reproductor ya iba para atrás solo cuando la lista dice
  que lo de ahora se está grabando: ahora se entera en cuanto el grabador empieza (unos 30 a 45
  segundos), sin salir ni abrir otro reproductor.
- El aviso "RECORDING / You can go back now" (`LiveRecordingNotice`): una vez por grabación pedida en
  esta TV, abajo a la derecha, 6 segundos, solo a pantalla completa (si los controles están abiertos,
  espera a que se cierren). También si se pidió desde la Guía y después se vuelve a ese canal.
- El ⊕ del reproductor ahora también para **juegos**: se añade el juego (ESPN), igual que desde la
  Guía, y se graba de ese canal; si ESPN no lo tiene, el programa como juego. Y para lo que TMDB no
  tiene (noticias locales, especiales): el programa, como en la Guía (antes decía "Not on TMDB" sin
  botón). Películas y series: se añaden sin grabarse, como siempre.
- Ir para atrás llega hasta donde empezó la grabación (unos segundos después de darle), no al principio
  del show; los canales con catch-up del proveedor siguen yendo hasta el principio como antes.
- Repeticiones: se le había dicho al dueño que el ⊕ nunca graba repeticiones, pero el servidor sí
  grababa el programa escogido aunque fuera repetición (la regla solo era para los próximos). Ahora
  `dvr_request` le aplica la misma regla (`dvr_airing_is_new`): si lo que está pasando es repetición,
  no se graba y quedan los próximos nuevos. Lo ya pedido de ese mismo programa sigue igual. Aplicado en
  Supabase (migración `dvr_request_no_repeats`, probado antes en una transacción que se deshizo:
  repetición, nuevo, pedido otra vez, sin datos de episodio, juego, quitado y vuelto a pedir) y en
  `supabase-dvr-series.sql` de rctv-control.

### Pestaña Key plays en el player (23 dic 2026, 11 PM)

Dueño (fotos de YouTube TV): Scores, Stats y **Key plays**; arriba "Catch up via key plays" con cuántas
quedan escondidas, debajo las ya vistas, la más nueva arriba, "cada Keyplay sigue subiendo". Respuestas:
siempre escondidas hasta que se vean (sin importar el switch de marcadores); escoger una la pone y
vuelve a donde estaba; solo en juegos grabados.

- `LiveGameCenterPanel`: la pestaña Key plays sale solo con `GameCenterKeyPlays` (un juego que la cuenta
  graba en ese canal). Tarjeta "Catch up via key plays · N hidden key plays" (la llamita) y las jugadas
  vistas: foto del jugador sobre el color de su equipo con el logo, el texto de ESPN, la etiqueta
  (TOUCHDOWN, 3-POINTER…) y "1ST · 14:52".
- `KeyPlaysTabState` / `KeyPlaysSeen` (en `LiveKeyPlays.kt`, prueba
  `theTabHidesWhatWasNotSeenAndListsTheNewestFirst`): una jugada se ve cuando se reproduce en esta TV
  (en vivo, grabado o en el catch up); se recuerda mientras la app está abierta.
- PlayerScreen: cada 30 s pide las jugadas del juego del canal (`cloudKeyPlays`), cada segundo marca la
  que se está viendo. Catch up empieza en la primera escondida; una jugada escogida se pone y al
  terminar vuelve a donde estaba (o a live).
- Depende de que el grabador escriba las jugadas (hoy llegan vacías: el servidor de la app le quita
  las jugadas a ESPN; ver el arreglo del grabador).
- **Estado 24 dic, 1:14 AM:** grabador 1.11.2 instalado (el servidor lo ve). Su log: "Denver Nuggets at
  Los Angeles Lakers: Key Plays: ESPN's plays couldn't be had yet": ESPN sigue bloqueando al VPS
  directo. **Pendiente:** otro camino para las jugadas de ESPN (que el servidor de la app las deje pasar
  cuando las pide el grabador, o un paso por otro servidor). Mientras tanto la app no enseña la llamita
  ni la pestaña (sin jugadas no salen). El Beta 19.4 todavía no se ha corrido.
- **Estado 24 dic, 1:47 AM (arreglo):** grabador 1.11.3 instalado (el servidor lo ve) y `dvr-server` v10
  en Supabase (permiso del dueño): acción `espn_summary`, Supabase le trae el juego a ESPN, deja solo lo
  que leen las Key Plays y lo manda comprimido. Logs de Supabase: el juego en vivo se pide cada 90 s y
  los juegos ya grabados (unos 16) se pidieron a las 1:46 AM, todos con 200. **Confirmado en el log del
  VPS (foto del dueño, 1:49 AM):** Nuggets–Lakers "ESPN's plays came (through the website)" y 16 juegos
  grabados con sus jugadas (NBA, NFL y Real Madrid–Deportivo: el fútbol también), de 3 a 26 cada uno.
  Falta verlo en la TV (la pestaña y el panel nuevo necesitan el Beta 19.4).

### Panel de un juego grabado: el de la derecha, no pantalla completa (23 dic 2026, 10:52 PM)

Dueño (con foto del panel de YouTube TV): "yo no quiero la pantalla completa. Yo quiero lo mismo que
tenemos en la aplicación, que es el tile de la derecha… con la foto… de los equipos… arriba y abajo…
Join Live, Catch Up to Live Through Key Plays, Start from Beginning… Si ya yo empecé a ver el juego…
en vez de decir Join Live, dice Resume from Last Watch".

- `RecordedGameChoicePanel` ahora es el panel de la derecha de la app (`ChoiceSidePanel`, el mismo de
  los shows): arriba la tarjeta del juego (los dos logos en sus colores, cortada en diagonal), debajo
  el nombre del juego y "liga · día · canal", y luego "How would you like to begin watching?" con las
  palabras e íconos de YouTube TV (Join live, la llamita, Start from beginning; Resume from last
  watch). Dentro del player, el mismo panel a la derecha (`RecordedGameSidePanel` /
  `ChoiceSidePanelBody`), sin pantalla completa.
- Orden nuevo para juegos (`DvrResume.gameOptions`, prueba `aRecordedGamesPanelInTheOwnersWords`): en
  vivo, Join live (o Resume from last watch si ya lo empezó, en vez de Join live), la llamita, Start from
  beginning; terminado: Watch Key Plays, Resume (si lo empezó), Start from beginning. Los shows y lo
  que no es juego siguen igual.
- Solo sintaxis revisada y pruebas sueltas; no compilado ni probado en la TV.

### DVR: atrás y adelante en lo que se está grabando, otra vez (23 dic 2026, noche)

Dueño (Beta 19.3, Bulls at Heat en vivo, "Start from beginning"): "no me está dando para adelante ni
me está dando para atrás… lo mismo que antes".

Causa: desde el 22 dic las grabaciones se ven en el player de TV en vivo (tipo "live"), no en el de
grabaciones (tipo "dvr"). La regla que decía "una grabación que sigue grabando no es en vivo" solo
miraba el tipo "dvr". En el player de TV en vivo la lista de una grabación que sigue grabando (HLS
EVENT sin final) se ve "en vivo" para ExoPlayer, quedaba marcada en vivo (y pegada, aunque antes se
estuviera viendo el canal en vivo) y el player rechazaba todo movimiento (`OnSeekTo` y los demás
salen si `isLive`).

Arreglo: `publishPlaybackTimeline` cuenta como grabación también `liveRecordingPlayback` (grabación de
la cuenta o catch-up en el player de TV en vivo): nunca en vivo, y se despega lo pegado; al volver a
en vivo se vuelve a marcar. Regla nueva `LivePlaybackUiPolicy.playerLiveSignal` con su prueba
(`LivePlaybackUiPolicyTest`, 7 de 7 con el arnés local; no es un build de Android). Las grabaciones
terminadas ya se portaban así (ExoPlayer no las ve en vivo). Nada del IPTV en vivo cambió.

### Library: Events solo para lo de una vez; lo grabado en DVR (23 dic 2026)

Dueño: "en Events está todo lo que se está grabando… en YouTube TV, en Events, son solamente los eventos
que hay una sola vez… Jesse Watters… es un show… tiene que estar en DVR… no son eventos, son recordings".
Sus respuestas: un juego suelto se queda en Events; lo programado va en una fila **Scheduled** en DVR
(arriba); Events = boxeo/UFC, juegos sueltos y especiales de una vez (golf, carreras y tenis no aparte).

- `withRecordings`: las grabaciones de la cuenta ya no se añaden a Events (están en DVR). Las cosas que
  el perfil añadió siguen enlazadas a su grabación (● REC / DVR).
- Lo que el perfil añadió desde la Guía y se graba con sus próximos episodios (regla news o event: Jesse
  Watters, Jugando pelota dura, los noticieros) sale de Events: está en DVR como show
  (`DvrShows.showOrigins`). Un especial de una vez se queda si la Guía lo llama así (Special, Awards,
  Parade, Concert…; `DvrShows.isOneTimeSpecial`).
- DVR: fila **Scheduled** arriba (lo que se va a grabar, lo más pronto primero; dice el día y la hora);
  al escogerla dice cuándo y en qué canal se graba. Nada se borra ni se deja de grabar.
- Pruebas: `DvrShowsTest` (`eventsKeepsOneTimeThingsShowsGoToDvr`, `scheduledSoonestFirst`) pasan con el
  arnés local. Solo para cuentas con Cloud DVR (las demás no tienen grabaciones).

### Decisiones del dueño: time-shift y Key Plays (23 dic 2026)

- Se hacen juntos: una sola actualización del grabador para los dos; en la app primero time-shift y
  después Key Plays.
- Time-shift: se puede retroceder hasta **2 horas**. **Una sola conexión**: la TV ve el canal a
  través del VPS (unos segundos más en empezar y unos segundos detrás), nunca 2 conexiones por TV.
  Si las conexiones del VPS están todas grabando, **ganan las grabaciones**: ese canal se ve en vivo
  normal, sin retroceder, hasta que haya una libre.
- Key Plays: el marcador y quién anotó siguen el switch de esconder marcadores de Sports; modo
  **"Ver solo las jugadas"**; **puntitos en la barra** (sin decir qué pasó si el perfil esconde
  marcadores); NBA: lo grande (triples y clavadas que cambian el líder, rachas, final de cada
  cuarto y los últimos 2 minutos).
- Cómo llega el video del time-shift: directo del VPS por HTTPS (OVH VPS-4: tráfico ilimitado, 3 Gbps),
  no por R2 ni Supabase: sin costo y sin llamadas de Supabase mientras se ve.
- En pausa (23 dic, el dueño: "lo hacemos mañana"): lo del grabador está en la rama local
  `timeshift-wip` de rctv-control (servidor, ganan las grabaciones, clock.json; falta el caso del
  clock después de reiniciar el VPS, la website y la app).
- En espera hasta que el dueño diga (23 dic, más tarde: "olvídate del time shift, olvídate de los
  key plays actualmente"). La rama `timeshift-wip` se queda como está.

### Plan: control por voz con el botón del micrófono (para la versión nueva, 23 dic 2026)

El dueño quiere que, dentro de RCTV, el botón del micrófono del control (Mi Box, Shield…) sea de la app
y no de Google, y haga lo que se dice, como el control de DIRECTV Gemini. Era para la versión nueva de
toda la app, pero **el dueño lo prendió para el Beta 1.19.3** (23 dic, 5:28 PM: "activa para esta beta lo
de los keyplays y el micrófono"): `VoiceControl.ENABLED = true`. Sin probar en la TV: no se sabe todavía
si el botón de cada control llega a la app (el log `MIC_KEY:` lo dice). La lista de comandos (en inglés
y español) está en el documento "RCTV — Control por voz"
(https://claude.ai/artifact/EJ9QuyetEWKSjLN2Hf7Adq): canales, deportes, películas y series, grabar,
el reproductor, moverse por la app, reglas y lo que no va a poder hacer.

- Cómo: el botón llega a la app como KEYCODE_SEARCH en muchos controles (se toma en la actividad antes
  que Google); el botón de "Assistant" (KEYCODE_ASSIST) lo coge el sistema; en Fire TV no se puede.
  La voz a texto con el SpeechRecognizer que ya usa Search. Falta probar qué manda cada control.
- **Construido y escondido** (dueño: "construirlo, pero escondido"): `VoiceControl.ENABLED = false`
  en `core/voice/VoiceCommands.kt`. Apagado, el botón sigue siendo de Google y no corre nada nuevo;
  solo el log anota qué tecla manda cada control (`MIC_KEY:` en `MainActivity.dispatchKeyEvent`),
  para saberlo antes de prenderlo (sale en el log de un reporte de problema).
- Las reglas del dueño (23 dic): "go to / play / put on / pon" + canal → el canal; + equipo que está
  jugando → su juego como en Sports (pregunta Start from beginning / Watch live si se graba); + equipo
  que no juega → la página del equipo; + show en vivo (noticias, talk show) → su canal; + película →
  empieza enseguida, sin Details; + serie o show que no está en vivo → su Details. "Record / graba" +
  equipo → todos sus juegos (My Teams); + "el juego de" → solo ese juego; + show → los nuevos (nunca
  repeticiones); "graba esto" → lo que está en el reproductor (como su ⊕); película o serie → a la
  Library sin grabar.
- Piezas: `VoiceCommands` (lo dicho, inglés/español, números "dos"→2), `VoiceMatching` (canal seguro,
  equipo por nombre o apodo y nombres en español como "Medias Rojas", título de TMDB con su número,
  show en vivo), `VoiceController` (escucha y lo hace), `VoiceHost` (abre las pantallas: lo que se
  abre reemplaza al reproductor, nunca dos a la vez; la burbuja de abajo con lo que oyó),
  `LiveProgramLibrary.findSpokenTitle`, `LiveTvPlayerViewModel.recordWhatsOn`. 10 pruebas en
  `VoiceCommandsTest` (con los ejemplos del dueño).
- Sin probar en una TV: compila solo en el build; para probarlo hay que prender el switch en un Beta.
- **24 dic 2026, en la Mi Box el botón sigue abriendo Google** (dueño: "Le doy al micrófono y sigue
  saliendo Google"). Ningún `MIC_KEY:` en los logs: el botón de Google nunca llega a la app (Android TV
  se lo da a Google antes que a cualquier app, y en la TV solo acepta el asistente que viene de fábrica).
  El dueño aprobó probar el truco de las apps que cambian botones ("Perfecto si hazlo"):
  - `core/voice/MicButtonWatcher.kt`: servicio de Accesibilidad "RCTV Mic Button" (se prende una vez en
    Settings → Device Preferences → Accessibility). Solo ve qué ventana se abre (nunca lo que hay en la
    pantalla ni las teclas). Si la voz de Google se abre justo encima de RCTV, pone a RCTV al frente
    (la ventana de Google queda detrás) y le avisa a la app, que escucha. Fuera de RCTV, Google normal.
    Proceso propio (`:mic`) para no cargar la memoria de la app; `NuvioApplication` no arranca nada ahí.
  - `MicWindowRule.kt` (la regla, 8 pruebas en `MicWindowRuleTest`): una presión = una vez; si RCTV no
    vuelve al frente, no lo repite hasta 5 s (nunca en loop); las barras del sistema no cuentan.
  - `VoiceController.onMicFromGoogle`: si Google todavía tiene el micrófono, lo intenta una vez más a
    los 0.7 s.
  - Aviso a Sentry una vez por sesión: "Mic button: RCTV took it from Google" (de qué app era la
    ventana y si RCTV pudo ponerse al frente), o "a voice window opened over RCTV" si fue otra.
  - Riesgos dichos al dueño: puede que Google salga un instante; este tipo de apps ha puesto lentas
    algunas TVs (con Accesibilidad prendida, Compose prepara la info de la pantalla). Si se siente
    lenta, se apaga en Accessibility. Sin probar en la TV.
- **El aviso para prenderlo (24 dic, para la 19.5):** dueño: "que la aplicación me lo diga, yo le doy Go
  to Settings ... y ya". Android no deja que una app prenda su propia Accesibilidad. Escogió: en todas
  las TVs, una vez al día hasta que esté prendido. `MicButtonSetup`: en Home (nunca encima de un
  mensaje del website ni del update diario) sale "Use the remote's mic with RCTV" con **Go to
  Settings** (abre la lista de Accesibilidad de la TV; la pantalla de un servicio solo no la puede
  abrir una app) y **Not now**. Cualquiera de los dos cuenta como preguntado hoy.
- **25 dic 2026, 1:43 AM: el micrófono se apaga** (dueño, después de probarlo en la Beta 19.5 de su Mi
  Box: "Quítame la función del micrófono, porque el micrófono no sirve. No coge las cosas, no se
  escucha"). Sentry dice que RCTV sí le quitó el botón a Google una vez (`katniss`, RCTV al frente),
  pero no escuchó lo que dijo. `VoiceControl.ENABLED = false` (el botón vuelve a ser de Google, sin
  burbuja ni aviso en Home) y el servicio "RCTV Mic Button" sale del manifest (ya no aparece en
  Accesibilidad). El código se queda, apagado, para el rediseño.

### Subtítulos: dos arreglos por los reportes de Sentry (30 dic 2026, `dev` y `redesign`; sin probar en TV)

Dueño (30 dic, 12:51 AM): revisar los errores nuevos de Sentry y arreglar lo que falte.

- RCTV-TV-1R (`too_few_lines`, NCIS en el SHIELD y Lab Rats en el Mi Box): el archivo de AIOStreams
  en inglés traía 1 sola línea, así que no salían subtítulos. Ahora un archivo con menos de 20 líneas
  (o que no se puede leer) da paso al próximo de su idioma (`onAddonSubtitleNotShown`, el mismo de
  "no bajó / sin líneas"): solo si lo puso la app; uno escogido a mano se queda.
- RCTV-TV-1Q (`delay_by_hand`, NCIS en el SHIELD): no era la mamá. Cada reporte salió cuando empezaba
  el próximo episodio, que pone su delay en 0 un momento antes de cambiar el video; el sync del
  episodio anterior lo tomaba como "a mano". Ahora espera 3 s: si el video cambió, no reporta nada.
- Sin cambio: RCTV-TV-1P (`no_match`): con el sonido por passthrough al receptor la app no oye el
  audio para sincronizar (queda el tiempo del archivo). RCTV-TV-1T/1V (SHIELD, ESPN, 30 dic 12:32 AM):
  el proveedor no dejó ver la parte de atrás de ESPN (su catch-up, HTTP 403); la app volvió a en vivo.
  Con el time-shift, ir para atrás va por el VPS (no por el catch-up del proveedor).

### Time-shift en el TV: los canales de ADMIN por el VPS (30 dic 2026, `dev` y `redesign`; sin probar en TV)

Dueño (29 dic 2026, tras las paradas de FOX News en el SHIELD): "todos los canales por el VPS", como
YouTube TV; solo ADMIN (la cuenta con el VPS); 15 conexiones en total, pero "vas a dejar 10 en el VPS y 4
en la app hasta que hagamos el cambio completo en todos los dispositivos". El VPS (grabador 1.14.0,
`rctvdvr.duckdns.org` con Caddy) se instala solo a las 3 AM del 30 dic.

- `LiveTimeShift.kt`: pide un ticket a la website (`dvr` 'timeshift', 12 h; sin VPS que conteste: nada)
  y le pide el canal al VPS (`/ts/start`: sus números del panel en el orden de sus versiones y su
  nombre). Mientras se ve, le avisa cada 45 s (`/ts/keep`); otro canal, una grabación o cerrar el
  player lo suelta (`/ts/stop`). Un canal que el VPS no tiene, no pudo abrir, o con todas sus
  conexiones grabando ("ganan las grabaciones"), o el VPS sin contestar: el canal por sí solo, como
  siempre (un rato sin volver a pedirlo). Nunca se loguean tickets, sesiones ni direcciones.
- Nunca dos conexiones: lo que se ve se para antes de pedirle el canal al VPS (`stopForLiveSwitch`), y
  una sesión que llega después de que el TV se fue a otra cosa se suelta al momento.
- PlayerScreen: abrir un canal (Guía), cambiar de canal (Networks) y Go Live van por el VPS cuando la
  cuenta lo tiene; se ve como una grabación que sigue creciendo (pausa, atrás hasta 2 horas, adelante,
  Go Live), con las horas reales del playlist (`liveWindowStartMs`). Un canal que se está grabando
  sigue abriendo la punta de su grabación (como desde 19.7). Al terminar la grabación del show, lo
  que sigue se abre por el VPS un minuto antes y se pega detrás ("que siga el rolo"). Si falla por el
  VPS: una vez más por el VPS y después el canal por sí solo.
- Prueba: `LiveTimeShiftTest`.

### Adelantar una grabación sin que se acabe de golpe (29 dic 2026, `dev` y `redesign`; sin probar en TV)

Dueño, con su mamá en el SHIELD (19.5) y The Five grabado: "le doy para adelante… hasta el final
completo y se va el episodio". Lo que pasaba: apretado, cada repetición del control brincaba 1 minuto
(unas 20 por segundo: 20 minutos de video por segundo), así que en 3 o 4 segundos llegaba al final; y
al final de una grabación terminada sigue la siguiente grabación del canal (lo dejó así: "El show que
sigue"). Sus respuestas: más despacio y 10 segundos antes del final.

- `DvrScrubRates` (en `PlayerScrubRates.kt`): un toque mueve 10 s; apretado va por el tiempo que se
  aguanta, no por cuántas repeticiones manda el control: ~30 s de video por segundo al principio, 1
  minuto por segundo después de 1 s, 3 minutos por segundo después de 3 s (una hora en ~20 s). Solo
  en las grabaciones (las flechas, y FF/REW del control); las películas siguen igual.
- `dvrScrub` (PlayerScreen): en una grabación terminada de la cuenta, adelantar se queda 10 s antes de
  su final (`DVR_FINISHED_END_MARGIN_MS`); se ven los últimos segundos y al final sigue como siempre.
- Prueba: `DvrScrubRatesTest`.

### Backup IPTV: si un canal falla en el Main, sigue en el Backup (29 dic 2026, `dev` y `redesign`; sin probar en TV)

Dueño: "Tengo el main… y tengo un backup… en cada perfil… main… y abajo backup IPTV… va a ser el mismo
servidor… para todas las cuentas, pero van a cambiar las conexiones por cada perfil". Sus respuestas:
solo si falla el Main; el Main sigue por cuenta; el grabador con sus propias conexiones del Backup;
las TVs a la vez de cada usuario del Backup se ponen en el website.

- Website (rctv-control, `supabase-iptv-backup.sql` + función `iptv-backup`): el servidor del Backup
  una vez en Configuración; en la pestaña IPTV de la cuenta, debajo del Main, el Backup de cada perfil
  (usuario, contraseña, TVs a la vez); en Cloud DVR, el Backup del grabador (usuario, conexiones).
  Todo en el Vault. `device-config` manda `iptv_backup` (solo con Full); `playback` acepta
  `kind:'iptv_backup'` con el `slot` del perfil: el servidor termina el Main de ese TV (nunca dos) y
  cuenta las TVs de ese usuario (`TOO_MANY_BACKUP`).
- App: `RctvServices.iptvBackup` (guardado sellado con lo demás). `tryBackupIptv` entra solo después de
  todo lo del Main (sus versiones, el juego en otro canal, la lista leída otra vez), justo donde antes
  salía "este canal no está funcionando". Busca el mismo canal en la lista del Backup por su nombre
  (`LiveBackupMatch`: sin la etiqueta del país ni la calidad; el de USA y la mejor imagen primero) y lo
  abre con `reconnectLiveTv` (el Main ya está cerrado). Una vez por canal; otro canal vuelve al Main.
  Sin ese canal en el Backup, o sin cupo, sale el aviso como antes. El guard del player sigue la sesión
  del Backup mientras dura (`LiveIptvBackup`).
- La lista del Backup se lee una vez (solo se guardan los canales de la Guía) y sirve 3 horas.
- Sin resolver: no se ha visto la lista del proveedor del Backup (no tengo su acceso): si nombra los
  canales muy distinto, no los va a encontrar (Sentry: "the Main failed: not on the Backup").

### Los plugins del website, solo cuando los servidores no encuentran nada (29 dic 2026, `dev` y `redesign`; sin probar en TV)

Dueño, con la Beta 19.8 en su Mi Box: "puse Carnival Eats y… no había ningún stream, no había ningún
link". Y el orden que quiere: primero los add-ons (AIO Stream, Torrentio, LatinoDebrid, Addon LATAM),
después sus nubes (TorBox, Premiumize, Real-Debrid), "Si no encuentras ninguno de esos add-ons, pues va
a los plugins".

- `StreamRepositoryImpl.fetchStreamsFromAllSources`: los plugins ya no corren junto con los servidores.
  Los servidores y las nubes buscan a la vez, como antes; cuando todos terminan sin un link que se pueda
  ver ya (`playsNow`), se preguntan los plugins del website y sus links salen según llegan. Si algo de
  los servidores o las nubes se puede ver, los plugins ni se preguntan (la búsqueda termina antes).
  El VOD del IPTV sigue de último, igual que antes.
- Quitados los restos del último recurso que venía dentro de la app (`findLastResortStreams`).
- `PluginManager.applyAccountPlugins`: si el website tiene algún plugin prendido, el interruptor
  general de plugins del TV se prende (esa pantalla ya no sale, y si estaba apagado no se buscaba nada).
- Sin resolver: por qué la 19.8 no dio links de Carnival Eats en el Mi Box no se pudo ver desde aquí
  (no hay registro del TV); las dos causas probables (los plugins buscando a la par de los servidores,
  hasta 2 min cada uno, y el interruptor apagado) quedan cubiertas, pero falta probarlo en el TV.

### Plugins solo desde el website (29 dic 2026, `dev` y `redesign`; sin probar en TV)

Pedido del dueño: "quítame ese plugin instalado… yo pongo los plugins en el website" y sus respuestas
(los nuevos apagados; quitar la página del TV; todos los perfiles, Light y Full; las dos versiones).

- Fuera el plugin que venía dentro de la app (el "último recurso": PlayIMDb, VidEasy, VidLink y VidSrc
  de All-in-One-Nuvio): `findLastResortStreams` ya no busca nada.
- El website (rctv-control, `account-plugins` + `supabase-plugins.sql`) guarda los plugins de cada cuenta:
  el link de cada repositorio, los plugins que trae y cuáles están prendidos. `device-config` se los
  manda al TV en `services.plugins` (antes del SQL no manda nada y el TV sigue con los suyos).
- `RctvManagedPlugins` + `PluginManager.applyAccountPlugins`: el TV se queda solo con los repositorios
  del website (los demás se quitan, también si la cuenta no tiene ninguno), en su orden, y solo con los
  plugins prendidos. De una lista de extensiones (CloudStream) solo se bajan los prendidos. Los que un
  repositorio traiga después quedan apagados hasta que se prendan en el website.
- La página del TV (la de los "addon roles") ya no tiene la caja de plugins, y Settings › Plugins no
  sale mientras el website los maneja.

### Rediseño: el player de Live TV y DVR (28 dic 2026, rama `redesign`, sin probar en TV)

Plan del dueño (fotos + "PLAN: PLAYER NUEVO DE LIVE TV") y sus respuestas a las 7 dudas:

- Abre limpio: LIVE (sin logo del canal), el nombre del programa grande (Plus Jakarta Sans), "Canal •
  Next: …", el reloj arriba a la derecha, la barra con la hora de empezar y de terminar (blanca, con
  su bolita), y los botones: Pausa, Grabar / Add to Library, HD, Subtítulos, ⓘ | Go to Live, Networks,
  Not the game, Catch Up, Episodes, More to Watch. Las opciones abren su fila abajo con OK; Back la
  cierra. El ⋮ ya no está: lo suyo se repartió (audio → Subtítulos; tamaño, motor y Stats for Nerds →
  HD; Report a Problem → ⓘ).
- Botón de grabar: el punto en lo que se graba (shows, juegos) si la cuenta tiene Cloud DVR; + en
  series, películas y cuentas sin DVR. Dice "Add to Library", "Recording" (rojo) o "In Library" (✓).
  Show: un toque lo añade y graba. Juego: "Only this game" / "All <equipo> games" (el equipo va a My
  Teams y además se graba este juego). Serie: "Add to Library" / "Add to Library + Record new
  episodes". OK dejado pegado: ★ PRIORITY.
- Rojo: "Stop Recording?" con Keep Recording, Stop Recording (para ya, lo grabado se guarda) y Stop and
  Remove from Library (deja de pedirlo; lo grabado se queda para toda la cuenta hasta sus 4 días).
  Otro perfil: "Only that profile can stop it". Si otro perfil también lo pidió, no se para.
- La ⓘ: la tarjeta de siempre; su Add to Library es el mismo botón de grabar (mismo efecto y mismo
  aspecto) y lleva Report a Problem.
- Go to Live: solo atrasado, en lo que se graba o en canales con Catch Up; nunca en vivo ni en una
  grabación terminada.
- Servidor (rctv-control, NO puesto en vivo todavía): `supabase-dvr-stop.sql` (columna `stop_at`,
  `dvr_stop_now`, `dvr_let_go`, `dvr_unrequest_keep`), acciones `stop` y `stop_remove` en la función
  `dvr` ('remove' sigue igual para la app de ahora) y el grabador 1.12.3 (ve `stop_at` y termina la
  grabación como si el programa se hubiera acabado). Orden para ponerlo: SQL, función, grabador; y
  después la app.
- Probado: `VersionUtilsTest` (19.10 > 19.9). Los TVs no guardan su canal (Stable/Beta) en el servidor.

### De la grabación al vivo sin que se vea cargar (28 dic 2026, Beta 19.7 y `redesign`)

Dueño: viendo grabado un programa que se está grabando, al llegar al vivo "que llegue smoothly... que
no cambie el canal... el nombre del programa arriba no se cambia a Fox News"; "Quiero que siga el
rolo". Escogió lo que le recomendé (como YouTube TV):

- Mientras el show se sigue grabando, llegar al final o darle Go Live se queda en la punta de la
  grabación de la cuenta (`dvrGoLive`: `recordingStillGrowing()`): no carga, no brinca, no usa conexión
  del IPTV y arriba sigue el nombre del show. Ahí sale LIVE (el final de la grabación cuenta como
  ahora en `LiveDvrUi`).
- Dueño después: "Watch Live... la punta de grabación y de ahí para adelante... Está perfecto"; "no
  quiero que brinque para adelante... si está en el 3:42 del tercer quarter... me queda el mismo
  minuto". Abrir un canal (Guía, Home, Sports, Networks del player) cuyo show la cuenta está grabando
  abre esa grabación en su punta (`cloudLiveStart`, máx. 1.5 s buscando; si no, el canal como
  siempre): vivo, atrás, adelante y Go Live son un solo video. "Watch From Beginning" se sigue
  ofreciendo.
- Cuando el show se acaba (su grabación termina), el canal en vivo se pone en cola detrás de la
  grabación en el mismo ExoPlayer (`queueLiveAfterRecording`) apenas termina, si su final está a 55 s
  o menos (lo que el player guarda adelante): se une desde más o menos donde paró la grabación y sigue
  solo (`joinQueuedLive`, `onMediaItemTransition`), sin pantalla de carga y casi sin brincar (unos
  segundos como mucho). Más atrás que eso, se pone en cola a 55 s del final (sin carga; el brinco al
  vivo no se puede evitar). Si el canal juega en el otro reproductor (mpv), el cambio al final es
  como antes.
- Cómo cargan los canales desde la guía no cambió. Sin probar en la TV.

### Los shows de noticias con su foto de Schedules Direct (28 dic 2026, Beta 19.7 y `redesign`)

Dueño: en el panel de la guía The Five y Outnumbered (Fox News) salían con la foto de TMDB de otro
show del mismo nombre; en el DVR se veían bien (Schedules Direct). "todos los talk shows de noticias
que lo coja Schedule Direct... muchas veces estos shows no están en TMDB".

- `ProgramArtProvider`: un show de noticias o político (género de la guía con "News", "Politics" o
  "Public affairs") que trae su foto de Schedules Direct nunca busca en TMDB; sale su foto de
  Schedules Direct, en la guía, Home, los detalles y Search (el mismo proveedor de fotos para todo).
- Los demás shows, series y películas siguen con TMDB primero. Las otras cuentas (sin Schedules
  Direct) siguen igual. Prueba: `ProgramArtNewsTest`. Sin probar en la TV.

### Rediseño: la guía de Live TV y sin logo de RCTV en las páginas (27 dic 2026, rama `redesign`)

- Como su foto: el fondo de la app (con un canal sonando detrás, ese canal se sigue viendo, como
  escogió), "Live TV" en la letra de títulos y la pastilla de vidrio "Live Now ⌄" (el mismo menú de
  siempre; royal al estar encima). La de país (International) y la de 24/7 igual.
- La fila de horas: "Today, Dec 20", las medias horas y la pastilla roja NOW con su línea roja.
- Cada logo y cada programa en su propia tarjeta de vidrio redondeada, un poco separadas; la que
  tiene el foco con borde royal y brillo. Las marcas de catch-up, DVR y LIVE siguen igual.
- El panel de la derecha es una tarjeta: la foto con "NOW LIVE" (lo que está dando ahora), el título,
  hora • género, la barrita de cuánto va (la quiso dejar), el episodio, la descripción y solo el
  nombre del canal (los números del proveedor no son los del canal).
- Dueño: "Sin logo y Todas las otras páginas también sin logo": se quitó el logo de RCTV de la
  pantalla del código, Welcome/personalizar, Search y "There's a problem with this channel". En
  Search la lista sube (ya no deja espacio para el logo).
- Nada de cómo cargan los canales cambió. Sin probar en la TV.

### Key plays que caían en otra jugada (27 dic 2026, Beta 19.7, `redesign` y grabador 1.12.2)

Dueño: "Tienes que arreglar los keyplays por qué sale una jugada y no es la que es". Revisado con el
juego 49ers at Chiefs (CBS de New York): las horas de ESPN de cada jugada y los 20 cortes de anuncios
que encontró el grabador.

- Mientras se grababa, el canal no tenía su atraso medido y el grabador usó 25 s; la imagen llegaba
  unos 48 s atrás (ninguna jugada de ESPN cae dentro de un anuncio solo con unos 47-48 s). Cada key play
  empezaba en el anuncio o la pausa de antes y terminaba justo en el snap (las fotos del dueño).
- Al terminar, el grabador mide el atraso con los anuncios y vuelve a poner los key plays (unos 51 s,
  bastante bien), pero la TV que ya tenía el juego guardaba los primeros "final" para siempre y nunca
  pedía los nuevos: por eso seguía saliendo la jugada equivocada.
- App (`DvrKeyPlays.staleAt`): un juego terminado sin "measured" se pide otra vez cada 2 minutos (hasta
  6 horas después de lo último que escribió el grabador); ya medido, se queda. Prueba:
  `DvrKeyPlaysRefreshTest` (en el compile check).
- Grabador 1.12.2 (`keyplays.remembered_delay`): un canal sin medida reciente usa la medida más nueva
  de cualquier canal (el atraso es del proveedor, y cambia cuando él cambia), no 25 s. Hace falta
  instalarlo en el VPS. Sin probar en la TV.

### Watch Recap, Trailer y Extras con algo detrás (27 dic 2026, Beta 19.6 y `redesign`)

Dueño: "si yo le doy watch recap, como una película, como un canal, cambie al recap. Que no tenga
que yo quitar arriba". Con algo sonando detrás (la barra de Now Playing) el recap se quedaba
cargando, porque su reproductor no paraba el de atrás. Escogió: también Trailer y Extras; en `dev`
(Beta) y en `redesign`.

- `SportsRecapPlayer` (Watch Recap y los videos de YouTube a pantalla completa): al abrir para lo de
  atrás (`PlaybackSession.stopMinimized()`), como una película o un canal.
- Página de película o serie: el botón Trailer y un video escogido en Extras hacen lo mismo. Los
  trailers que salen solos (al estar quieto en la página o en las tarjetas) no paran nada.
- Sin probar en la TV.

### Rediseño: la página de Search (26 dic 2026, rama `redesign`)

- Como su foto: el fondo de la app y el logo de RCTV arriba a la derecha; los botones de Discover y
  voz (vidrio, royal con brillo al estar encima) y la barra "Search movies, series, channels &
  sports" con la lupa.
- Recent Searches: las 4 últimas, cada una en su fila con el reloj y la X para quitarla, y "Clear
  history".
- Popular Searches: Live Sports, Movies, TV Shows, Documentaries, News y Kids & Family. Al estar
  en una, salen abajo sus thumbnails como en el Home: los juegos y canales de deportes en vivo, las
  películas, series y documentales populares de TMDB, y los canales de noticias y de niños que
  están dando algo. Un título abre su página; un juego o canal se pone. Light: solo Movies, TV
  Shows y Documentaries. Un perfil Kids no tiene Popular Searches.
- Abajo, mientras no hay nada escrito: "Press voice button or use on-screen keyboard to search".
- Los resultados al buscar no cambiaron. Sin probar en la TV.

### Rediseño: la página de las series (26 dic 2026, rama `redesign`)

- Igual que la de películas; las pestañas son Episodes, Suggested, Cast & Crew, Extras y Details
  (Ratings salió). Los episodios siguen con el estilo de antes.
- El botón de grabar al lado de Library: "Record Series"; grabando, en rojo "Recording Series"; al
  darle otra vez deja de grabar.
- Sin probar en la TV.

### Rediseño: la página de las películas (26 dic 2026, rama `redesign`)

- Arriba: los dos actores principales en mayúsculas (antes, los logos del estudio), el logo de la
  película, una sola línea (PG-13 • 2024 • géneros • duración • IMDb), sin la fila de ratings ni
  Ultra HD/HDR, y la descripción en 4 líneas con la letra Inter. Sin "Movies / ..." arriba.
- Botones con su estilo: Play (royal) y Trailer; debajo "+ Library", o "✓ Library" si está en la
  Library de RCTV. Si está en la lista de IMDb (aunque también esté en la Library): check amarillo
  y "IMDb", y al darle la quita de la lista de IMDb (con la sesión de IMDb del perfil, como al
  marcar vistas); vuelve a "+ Library" o "✓ Library". Sin sesión, o si IMDb no la quita, sale un
  aviso y no cambia nada. Quitarla de IMDb está sin probar: IMDb no publica cómo se hace.
- El ojito blanco con "Watched" solo si ya se vio (al darle se quita), y DVR en las series como
  estaba.
- Pestañas: Suggested, Cast & Crew (su propia pestaña, el reparto como antes), Extras y Details
  (los estudios y networks); la abierta en blanco con raya royal. Episodes y Ratings de las series
  siguen igual.
- Suggested y los trailers de Extras: cuatro tarjetas 16:9 de lado a lado; a la derecha no se ve
  ninguna cortada y con Right siguen apareciendo.
- Sin probar en la TV.

### Rediseño: el menú (26 dic 2026, rama `redesign`)

- Como su foto: una tarjeta azul medianoche con borde fino, el perfil y la hora arriba, y cada
  opción con su ícono en un círculo azul gris y su nombre (letra Inter).
- El que tiene el foco es una píldora azul royal con el ícono blanco (sin círculo) y el nombre en
  blanco. Solo se marca el del foco, como en la foto.
- La pastillita de arriba a la izquierda (menú cerrado) tiene los mismos colores.
- Mismas opciones, tamaños y movimiento que antes. Sin probar en la TV.

### Rediseño: "There's a problem with this channel." (26 dic 2026, rama `redesign`)

- Un canal en vivo que no funciona (no aparece, no da imagen, no carga) enseña su pantalla: el
  fondo de la app, el logo de RCTV arriba a la derecha, el círculo amarillo con "!", "There's a
  problem with this channel." y el texto debajo. Sin botón: Back sale del player, como antes.
- Sale después de los intentos de siempre (la otra versión del canal, leer otra vez la lista del
  proveedor); los intentos no cambiaron.
- Cambiando de canal en el player a uno que no abre: el que estabas viendo se para, el player queda
  en ese canal y sale la pantalla (antes seguía el de antes con un aviso corto).
- Solo canales en vivo: las grabaciones que no abren siguen con su aviso de antes.
- Sin probar en la TV.

### Rediseño: la página de cada liga (26 dic 2026, rama `redesign`)

- Como sus fotos de la NFL. Arriba a la izquierda el nombre de la liga ("NFL Football") y
  "Add to library" / "Added to library", que la pone o la quita de My Sports (sin "Recorded").
  A la derecha el color de la liga cortado en diagonal con su logo grande (la NFL en rojo), sobre
  el fondo de la app.
- Pestañas en píldora: Schedule, My Recordings, Teams, Standings. Home, Games, News y Highlights
  salieron ("Quítalas"), y con ellas el hero y las filas de canales y replays de la liga.
- Schedule: toda la temporada desde hoy, por día ("Today", "Thursday, Sep 14"). Cada juego es una
  fila: la hora (o LIVE / Final), los dos logos, "Visitante vs Local", el marcador si empezó y el
  canal. Se va cargando de semana en semana mientras bajas (fútbol americano por semanas). Un juego
  en vivo se pone; uno que viene abre su página.
- Al bajar, las pestañas quedan arriba, con el nombre corto de la liga a la derecha y su logo
  clarito detrás.
- My Recordings: "Recorded Games" con las mismas tarjetas de la página del equipo. Salen los juegos
  grabados de esa liga.
- Teams: las tarjetas de su foto del Sports (color del equipo, logo en el medio, estrella si está
  en My Teams). Los suyos van primero y OK abre la página del equipo.
- Standings: las tablas de los stats de los Mets, un grupo al lado del otro (AFC / NFC...).
- Sin probar en la TV.

### Rediseño: la página de cada equipo (25 dic 2026, rama `redesign`)

Dueño, con sus diseños (Mets): "Vas hacerlo igualito menos el background de atrás de la izquierda".

- Arriba: el nombre, "NEXT GAME VS. ..." (amarillo) | "TOMORROW AT 1:00 PM" (celeste), el estadio;
  Record Team, In My Teams y Notify Me; a la derecha el color del equipo cortado en diagonal con su
  logo grande, y el logo de la liga arriba. El fondo de la izquierda es el de toda la app.
- Record Team va con In My Teams (dueño: "Como ahora": My Teams graba sus juegos); sale solo con
  Cloud DVR encendido.
- Pestañas: Live & Upcoming (un juego en vivo se pone; uno más adelante abre su página), My
  Recordings (los juegos grabados del equipo; se ponen como siempre), Roster y Stats. News, Videos y
  History se quitaron (dueño: "Quítalas").
- Roster: Active Roster, Injured List (los que ESPN marca con lesión) y Coaching Staff (ESPN da solo
  el entrenador principal / manager). Cada tarjeta: foto, nombre, APELLIDO • POS (RHP/LHP en los
  pitchers), #número y dos números de la temporada (por deporte y posición).
- Stats, cada deporte con lo suyo (`TeamStatsProfiles`): béisbol Batting / Pitching, NFL Passing /
  Rushing / Receiving / Defense, NBA Players / Shooting, NHL Skaters / Goalies, fútbol Players /
  Goalkeepers; más Team Leaders y Season Stats. A la izquierda la tabla, a la derecha el jugador
  escogido y los líderes de la otra tabla.
  - Los números de cada jugador vienen del API "core" de ESPN, uno por jugador (4 a la vez, máximo
    90), y salen a medida que llegan. La temporada del roster; si no tiene nada todavía, la anterior.
- **Notify Me** (dueño: "avísame en la TV", "15 minutos antes", "Botón Watch now"): por perfil.
  15 minutos antes y cuando empieza sale un aviso abajo, en cualquier pantalla de RCTV; OK es Watch
  now (en vivo se pone en su canal), Back lo cierra, y se quita solo en 15 s. La pantalla de atrás
  no pierde su foco. Solo con RCTV abierta (Android TV no deja salir encima de otras apps).

### Rediseño: pantalla del código, Welcome y personalizar (25 dic 2026, rama `redesign`)

Dueño: "Vamos a rediseñar la app completa", pantalla por pantalla con sus diseños (fondo, botones,
letras y cada pantalla). Se hace en la rama `redesign` (la 19.5 de `dev` no se mezcla).

- Lo de todas las pantallas nuevas (`ui/theme/RctvDesign.kt`): su fondo casi negro con brillo azul,
  azul royal #2563EB con borde fino y brillo en lo que tiene el control, vidrio oscuro, títulos en
  Plus Jakarta Sans (Bold/ExtraBold, licencia OFL en `assets/licenses`) y lo demás en Inter. El logo
  RCTV pequeño y blanco arriba a la derecha (`rctv_logo_white.png`, del logo de siempre).
- **Pantalla del código** (paso 1 de 2; el 2 son los perfiles, diseño pendiente): "First, enter your
  code", la cajita Code, Next, "Remember my code on this device" (marcado) y "Forgot your sign in
  info? Please contact your provider for help". Sin "Admin login" (dueño: "Quítalo").
  - Sin el cotejo, la app pide el código cada vez que se abre (cuando sale de la pantalla, menos con
    un player de afuera). El mismo código abre la cuenta como estaba: se compara con un hash con sal,
    sellado con el Keystore; no se borra nada ni se crea otra TV en la website. Otro código entra
    como siempre (`RctvAccessManager.enter`, `RctvActivation.Unlocked`).
- **Welcome** ("Tell us more about yourself", "Choose Your Favorites") antes de personalizar, para
  cada perfil nuevo (después de los perfiles). Su dibujo es el de su diseño, recortado.
- **Personalizar**, en su orden: canales ("Your RCTV, your way") → ligas → equipos → series, con 4
  puntitos. Arriba a la derecha "N selected" y Skip; Skip cambia a Next cuando se escoge algo y a Done
  en la última. Skip salta solo esa página. Back va a la de antes (de la primera, a Welcome).
  - Canales: los ~100 populares de la app, solo los que tiene la guía del IPTV (cuando la guía
    llega), con las categorías a la izquierda. Sin cajita de buscar.
  - Equipos: círculos con el color y el logo de cada equipo; "0/32 selected" de la liga que se ve.
    "Soccer ▸" abre sus ligas cuando hay varias; NCAA sin flechita.
  - Ligas: como los equipos (círculos con su logo). Series: igual que antes hasta su diseño.
- Pendiente: perfiles (paso 2 del código) y el diseño de Series.

### Grabaciones completas, key plays y Skip Ads (25 dic 2026, después de la Beta 19.5)

Dueño, viendo el juego grabado Patriots–Chiefs en la Beta 19.5: "Si está grabado completo, ya tú no
vas a ver el canal ... vas a ver lo que está grabado. Y se acabó". Escogió: los Networks se quedan
(con ABC también) pero sin "Playing"; Back cierra el player; el tiempo "visto / total".

- `PlayerScreen.finishedRecording`: la grabación que se abrió, ya terminada (`dvrState.cloud`, su
  segmento tiene fin y ya pasó). `LiveDvrUi.recordingStartMs/EndMs` se los pasa al overlay.
- Overlay: sin "Go Live", sin LIVE (el tiempo "1:12:30 / 4:04:44" donde salía "-76:23:45"), el título
  es el de la grabación (el juego, o el show con su episodio; nunca lo que el canal tenía), el timeline
  va del principio al final de la grabación, y en Networks ningún canal sale "Playing" (escoger el
  canal de la grabación pone ese canal en vivo).
- Back: cierra el player del todo (sin la barra de Now Playing), de vuelta a donde se abrió; sigue
  donde se dejó la próxima vez. Si la app va al fondo, al volver se queda en la grabación (antes se
  ponía el canal en vivo).
- Una grabación que todavía está grabando sigue igual (con Go Live).
- El nombre del juego salía al revés ("Kansas City Chiefs at New England Patriots" en vez de "New
  England Patriots at Kansas City Chiefs"): `DvrLinks.espnGameOf` ahora usa primero el título de la
  grabación ("visitante at local"); la lista de equipos no siempre viene con el local primero.
- Key plays: **arriba** los termina (dueño: "si yo le doy para arriba... ya se fueron los key plays") y
  el juego sigue desde ahí.
- Skip Ads tarde: la app pone el botón justo donde el VPS dice que empieza el corte; lo de encontrarlo
  antes va en el recorder (rctv-control).

### IPTV Status en el website (24 dic 2026)

Dueño: "para yo poder saber cómo está la condición del IPTV service sin llamar a ellos ... qué canales
están bien, qué canales no están bien". Escogió: lo que ven las TVs ("si no quiere load o load rápido y
se para rápido, es que no sirve el canal") más un robot a las 4:00 AM de Puerto Rico, y email cuando el
IPTV se caiga y cuando vuelva.

- App (esta parte): `LiveVersionScores.played/stopped` ahora también le cuentan a la web los canales de
  una sola versión (antes solo los de 2 o más). Solo se reportan (`LiveVersionShare`, con el beat de
  playback que ya existe): no cambia cómo la TV escoge la versión ni cómo carga el canal.
- Lo demás está en rctv-control: `supabase-iptv-status.sql`, `dvr-server` (iptv_status, channel_checks),
  función pública `iptv-health` (solo UP/DOWN, para el email de Sentry), recorder 1.12.0
  (`iptvwatch.py`) y la página **IPTV Status** del website.
- Sentry hoy (24 dic): 17 paradas de canales, casi todas "no picture on first start" (el canal abre y
  no manda imagen en 15 s; la app se reconecta sola). Cooking Channel 7 veces. Bravo y FOX no abrieron
  a las 12:46–12:49 PM. Es del proveedor (el dueño dice que lo están arreglando); nada que arreglar en la app.

### Plan: Key Plays como YouTube TV (después del time-shift)

Revisado el 22 dic 2026 con juegos reales en ESPN (Patriots–Chiefs, 76ers–Hornets, Capitals–Leafs,
Aston Villa–Chelsea, Athletics–Rays): cada jugada trae la hora exacta en que pasó (`wallclock`) en
NFL (en `drives`), NBA, NHL, MLB y fútbol (`keyEvents`). La app ya lee el resumen de ESPN (Game
Center) y las grabaciones ya guardan `espn_event_id`, `started_at` y `ad_breaks`.

- Hora de la jugada → punto del video: el grabador guarda, por pedazo, a qué hora del reloj se grabó
  (las grabaciones tienen huecos y cambios de canal; no basta "hora − inicio"). Va en la misma
  actualización del grabador del time-shift, para instalar el VPS una sola vez.
- Atraso del IPTV (la señal llega segundos después de la vida real): se calcula solo en cada
  grabación comparando los comerciales que ya detecta el grabador con los tiempos fuera de ESPN
  (Official Timeout en NFL, Full Timeout en NBA, cambio de entrada en MLB, medio tiempo en fútbol).
  En vivo: el último atraso medido de ese canal (o 30 s).
- Cada jugada empieza unos 8 s antes.
- Jugadas clave por deporte: NFL touchdowns, goles de campo, intercepciones, fumbles, sacks y jugadas
  de 20+ yardas; NHL goles y penalidades; MLB carreras, jonrones y extrabases; fútbol goles,
  tarjetas y penales; NBA según escoja el dueño.
- Pantalla: botón Key Plays en el reproductor (grabación y en vivo con time-shift): lista con logo
  del equipo, jugada, período y reloj; OK salta.
- Preguntas abiertas al dueño: spoilers, modo "ver solo las jugadas", marcas en la barra, NBA.
- **23 dic, mañana (el dueño, sin time-shift):** Key Plays igual que YouTube TV, **solo para juegos
  grabados en el DVR**, sacadas de la misma grabación (ninguna conexión extra). Juego grabado: desde
  la primera jugada. En vivo y grabándose: hasta donde va, **siempre actualizándose**. En el panel de
  cómo empezar se añade **"Catch up with Key Plays"** (el diseño lo manda el dueño): jugada tras
  jugada hasta llegar a en vivo. Si se va a otro canal y vuelve: "Resume from last watch" o "Catch up
  with Key Plays" desde donde se fue. **La jugada completa, nunca cortada** ("si es un touchdown, el
  touchdown completo", no el replay en su lugar). Duran **4 días como la grabación: si se va la
  grabación, se van las jugadas**. Ligas: NFL, NBA, MLB, NHL, Premier League, La Liga, Champions,
  UFC, boxeo, NCAA fútbol y NCAA básquetbol, y cualquier otro juego grabado que ESPN tenga (Liga MX).
  Contestado (23 dic, 9 AM): sin copia aparte (apuntan a la misma grabación), **sin UFC ni boxeo**,
  empezar por el grabador. Pendiente: si al final de la jugada puede verse el principio del replay.
- **Hecho del lado del servidor (23 dic):** grabador **1.11.0** en la rama `keyplays` de rctv-control
  (falta instalarlo en el VPS): `clock.json` (la hora de cada pedazo, también después de reiniciar),
  `keyplays.py` (escoge y coloca las jugadas, cada 30 s mientras graba y al final; `WINDOWS` por tipo de
  jugada para que salgan completas), Skip Ads mide el atraso con los cortes del juego terminado y las
  coloca otra vez; el atraso de cada canal se guarda para su próximo juego. `dvr-play` v5 con
  `&keyplays=1` **ya publicado** (igual byte por byte al repo; 401 sin permiso). 13 pruebas con juegos
  de verdad de ESPN y la prueba completa coloca dos jugadas. Lo que falta: la app (esta noche, con el
  diseño del dueño: panel "Catch up with Key Plays", la lista, la foto del jugador arriba a la derecha,
  puntitos en la barra, el modo de ver solo las jugadas, seguir donde se quedó al volver al juego).
- **Los juegos grabados antes (dueño, 23 dic 4:30 PM: "que de una vez se pongan los key plays"):** al
  instalar 1.11.0, el grabador le hace sus Key Plays a cada juego terminado que todavía está (16 ese
  día: NBA, NFL, fútbol universitario, La Liga; todos con sus cortes encontrados), una vez, cada 5
  minutos con Skip Ads (`dvr-server` v9 `keyplays_todo`, publicado). Su reloj se rehace con la hora en
  que empezó a grabar y el atraso se mide con sus cortes.
- **App, la parte de adentro (23 dic, tarde; todavía no se ve nada):** `data/dvr/DvrKeyPlays.kt` lee
  las jugadas de `dvr-play &keyplays=1` (solo fotos https, sin jugadas raras);
  `core/player/DvrKeyPlaysLoader.kt` las pide con el permiso de la grabación (cada 30 s mientras graba,
  guardadas cuando termina, 404 = todavía no, sin logs); `LiveTvPlayerViewModel.cloudKeyPlays` las pone
  en la hora del canal; `KeyPlaysRun` (en `LiveKeyPlays.kt`) es el "catch up": jugada 1, 2, 3… desde
  donde se quedó, las nuevas entran al final, sin más = en vivo (o el final si el juego terminó), y
  "11 of 38". 6 pruebas (`LiveKeyPlaysTest`) pasan solas con el arnés local (no es un build de Android).
  Falta: lo que se ve (panel, la cajita de arriba con la foto, puntitos, ver solo jugadas) con el
  diseño del dueño esta noche.
- **Decisiones del dueño (23 dic, 4:51 PM):**
  1. Final de cada jugada: **dejar unos segundos de más** (la jugada nunca se corta, aunque a veces se
     vean 2–3 s del principio de la repetición). Se afina `WINDOWS` después de ver juegos reales.
  2. Juego que ya no está en vivo: el panel dice, en este orden, **"Watch Key Plays"**, **"Resume from
     last watch"** y **"Start from Beginning"** (sin "Join live" ni "Catch up to live"). "Resume" sale
     solo si ya lo había empezado a ver.
- **Más decisiones (23 dic, 4:55–4:59 PM):** si ya lo estaba viendo: Resume from last watch, Catch up
  with Key Plays y al final Start from beginning. La cajita dice cuál jugada está y cuántas hay ("11 of
  38"). Juego terminado, al acabar la última jugada: para y vuelve a donde se abrió. Control: derecha =
  próxima, izquierda = anterior, OK = controles con "Exit Key Plays". **"Todo se cambia a ese panel"**
  (la foto 1 de YouTube TV) para los juegos grabados: Sports, Library, Home, la página del juego y el
  player.
- **Hecho (23 dic, tarde), con el switch `KeyPlaysFeature.ENABLED`** (apagado, todo queda como antes;
  **prendido para el Beta 1.19.3** por el dueño, 5:28 PM):
  - `BeginOption.KEY_PLAYS` y su orden en `DvrResume.options` (prueba `keyPlaysInTheOwnersOrder`).
  - `RecordedGamePanel.kt`: el panel de la foto (la liga, la tarjeta con los dos logos en sus colores
    cortada en diagonal, día • canal, el nombre; a la derecha "How would you like to begin watching?"
    con Join live / Resume / la llamita / Start from beginning). En Sports, Library, Home, la página del
    juego y dentro del player (donde salía "Watch From Beginning / Watch Live").
  - Catch up en el player: abre en la primera jugada (`LiveKeyPlaysHandoff` → `dvrOpenRoute`), sigue
    jugada tras jugada, pide jugadas nuevas cada 30 s, al final en vivo (juego en vivo) o cierra el
    player (juego terminado). Derecha/izquierda/OK como dijo el dueño; "Exit Key Plays" en los
    controles; Go Live también sale de las jugadas.
  - La cajita arriba a la derecha (básica: foto del jugador o logo, nombre, cuarto y reloj, "11 of 38
    key plays"; con "Hide scores" sin marcador ni texto de ESPN). Se termina con el diseño del dueño.
  - Grabador 1.11.1: el color de cada equipo en `keyplays.json` (para la tarjeta).
  - Falta: lo que mande el dueño esta noche (la cajita), los puntitos en la barra, la Guía, y "Add to
    library" del panel (no se puso: quitar un juego de Library podría parar su grabación; preguntar).
  - Compila: "PR Full Debug Build" de dev (run 51439136702) terminó bien (build de debug, no se
    probó en la TV). Las pruebas sueltas pasan con el arnés local.
  - **Solo Cloud DVR (dueño, 23 dic 5:21 PM: "es de Recorder; el Full no tiene esto, ni el Light"):**
    todo sale de las grabaciones de la cuenta, y solo las cuentas con el botón "Cloud DVR" encendido
    graban (`dvr_can_record`: activa, Cloud DVR encendido, Full o Master; hoy solo la Master). Una
    cuenta Full sin Cloud DVR o una Light no tiene grabaciones: no ve el panel, ni Key Plays, ni la
    llamita; la app le queda como siempre.

### Solo inglés y español en las fuentes (22 dic 2026)

Pasó con Line of Fire S1E9 (cuenta ADMIN, perfil del papá): Auto Stream escogió una versión china
con subtítulos chinos pegados en la imagen. Regla del dueño: "no escoja ni enseñe las versiones con
nombre en chino, subtítulos chinos pegados o doblaje en ruso, a menos que también tengan audio en
inglés… Solamente inglés y español… si la película es italiana y no hay más nada, pues ahí sí".

- `core/smartscraper/ForeignLanguage.kt` (nuevo): lee de cada fuente (nombre, archivo, descripción)
  los idiomas que no son inglés ni español: banderas (🇷🇺 🇨🇳 🇮🇹…), palabras claras (Rus, RuDub,
  Italian, ITA, French, Hindi…), grupos rusos de doblaje (ColdFilm, LostFilm, Ultradox, HDrezka…),
  letras de otro idioma (chino, japonés, coreano, ruso…) y subtítulos pegados (CHS, 中英双字, HC,
  hardsub…). Lo que dice de los subtítulos ("Subs: French") no cuenta como audio.
- Se queda: lo que no dice otro idioma; lo que trae inglés o español además de otro (🇬🇧 • 🇷🇺,
  "Dual Audio", "MULTi"). "Multi Subs" son subtítulos, no audio.
- No se enseña ni se escoge: otro idioma sin inglés ni español, letras de otro idioma, subtítulos
  de otro idioma pegados.
- Película o serie en otro idioma (TMDB dice italiano, coreano…): sus versiones en ese idioma salen
  solo si no hay nada en inglés o español.
- Un título que nombra un idioma ("The Italian Job", "Russian Doll") no cuenta como el idioma de
  sus versiones: ahí solo cuentan las banderas y los grupos de doblaje.
- Se aplica al empezar `SmartScoreEngine.rank`, `AutoStreamEngine.rank`, `panelSources` y
  `editions`: pantalla de fuentes, Auto Stream, lista del reproductor, próximo episodio, versiones
  y el "ver desde el principio" del Live Guide. No toca la carga de canales.
- `SmartSourceRequest.originalLanguageCode` (nuevo): el idioma del título como TMDB lo da, puesto
  en los 4 lugares que ya ponían `originalLanguage`.
- Prueba: `ForeignLanguageTest` (7) con los nombres reales de Line of Fire de esa noche. Corrida
  aquí con las 93 pruebas de fuentes que ya había: 100 pasan. No es un build de Android completo;
  falta probarlo en la TV con Beta 1.20.0.
- Nota: esa noche la prueba de velocidad fallaba (arreglado en 1.20.0) y "Adaptar a la conexión"
  escondía el 1080p de 9.6 Mbps; después de 1.20.0 se puede volver a prender.

### Nuevo círculo de loading (versión 2, 31 dic 2026)

Pedido del dueño: "Cada cosa que esté loading con círculo… vas a poner esta forma de círculo", solo
en el rediseño. Escogió la muestra "A: gira suave".

- `ui/components/LoadingIndicator.kt`: ya no usa la animación Lottie. Dibuja un aro azul oscuro fijo
  y encima un arco azul eléctrico (210°, de azul profundo a la punta brillante, punta redonda y un
  brillo suave) que da una vuelta cada 1.1 s, como el reloj.
- Es el mismo componente que usan todas las pantallas (33 archivos), así que cambian todas a la vez.
  Mismo tamaño que antes (hasta 48 dp, más chico donde la pantalla le da menos espacio).
- Siempre azul: el `color` que pasan las pantallas se deja para no tocarlas, pero ya no se usa.
- No toca la carga de canales ni del IPTV; solo el dibujo del círculo.
- Falta verlo en la TV.

### El reporte de cierre siempre trae las notas de la app (31 dic 2026)

La SHIELD (19.5.0, perfil Glissette) viendo ESPN directo: a las 2:48:30 PM Android cerró la app
("SIGNALED 9", 671 MB, en frente; Sentry RCTV-TV-1W). El reporte solo traía esas 4 líneas: las notas
de la app (pantalla, qué ponía, memoria por tipo) no vinieron: solo se enseñaban cuando decían que
la app estaba "en pantalla" (por qué no lo decían esta vez, no se sabe todavía). Con su "Si":

- `SessionTrail`: lee las últimas notas sea lo que sea que digan (`readNotes`, `lastNotesText`,
  `takeLastNotes`), con cuándo se escribieron y cómo estaba la app (en pantalla, fuera de pantalla,
  cerrándose a propósito). Mismo chequeo de antes: si la caja se reinició después, no cuentan.
- `MainActivity`: cuando Android da la razón del cierre y no hay el otro resumen, se le añaden esas
  notas. Va igual a la pantalla del error, a Sentry y al reporte de errores.
- No toca la carga de canales ni el IPTV; solo el reporte. Pruebas nuevas en `SessionTrailTest` (2).
- Falta: que vuelva a pasar con la versión nueva para ver qué llena la memoria.

### La SHIELD se congeló y se cerró al abrir un juego grabado (1 ene 2027)

Foto del dueño: "The app closed because of an error · ANR (app froze)", 1:45:52 AM, SHIELD con 19.5.0,
al darle a "Resume from last watch" a Los Angeles Lakers at New Orleans Pelicans (Sentry RCTV-TV-E y 1X).

- Causa: para abrir una grabación la app busca su canal en la Guía (`DvrLinks.channelOf`), y lo hacía
  en el hilo de la pantalla. "NBA League Pass" no es un canal de la Guía, así que comparaba los 8,814
  canales, y en cada uno volvía a preparar los nombres de la grabación y a construir un patrón
  (`DvrRules.plain`). La 19.11 tiene el mismo código.
- `DvrRules.plain`: la misma respuesta sin construir patrones. `DvrLinks.channelOf`: los nombres de la
  grabación se preparan una sola vez. `dvrOpenRoute`: la búsqueda va fuera del hilo de la pantalla.
- No toca la carga de canales ni el IPTV. Pruebas: `DvrPlainTest` (nueva) y `DvrLinksTest`, en el CI.
- Falta verlo en la TV.

### Los juegos grabados siempre con sus dos equipos (1 ene 2027)

Dueño: "quiero que siempre salga el juego con los equipos anotados… Los Angeles Lakers at New Orleans
Pelicans. Como YouTube TV" (foto: la página de los Lakers decía "Dec 31 · NBA League Pass").

- `DvrLinks.gameNameOf`: el nombre del juego (solo juegos que ESPN conoce). Se usa en la página del
  equipo del DVR, en "Recently Recorded" y "Continue Watching" del Home y en "Episodes" del player
  (ahí el día pasa a la línea de abajo). Los shows y las noticias quedan como estaban.
- Panel "How would you like to begin watching?": salía el logo de los Lakers en el lado de los
  Pelicans cuando el juego no estaba en la Library del perfil (venía con un evento sin equipos). Ahora
  los lados salen de las Key Plays (logos y colores) o del nombre del juego (`DvrLinks.teamsOf`).
- La foto de la tarjeta sigue siendo la del equipo que se graba.
- Pruebas en `DvrLinksTest`. Falta verlo en la TV.

### Cada juego por sus dos equipos en toda la app, y los logos al momento (1 ene 2027)

Pedido del dueño: "cada juego de cada equipo y deporte… en Recorded y en el Home, en el Guide, en
todos lados"; "los logos que salgan inmediatamente".

- Los marcadores de ESPN llegan con el nombre corto ("LAL @ NO") y los equipos también ("Lakers"). Ahora
  `GameTitle` pone los nombres completos: "Los Angeles Lakers at New Orleans Pelicans" (soccer: "local
  vs visitante", como ya estaba en el player). Lo usan Home, el player, Sports, la Library, los avisos y
  el título con que se guarda una grabación.
- Guide, Home (canales), página del canal, búsqueda, Networks del player y el panel de detalles: un
  programa "NBA Basketball" sale con sus equipos (`GuideGameNames`): con los juegos que la app ya tiene
  (los de la búsqueda), con las palabras de la guía ("Lakers at Pelicans", `GuideMatchup`), o por el único
  juego que ese canal tiene a esa hora. Si no se sabe cuál es, queda el nombre de la guía. Solo cambia lo
  que se ve: la guía, la carga de canales y lo que se graba no cambian. No pide nada nuevo a ESPN.
- Logos: (1) cada vez que se revisaba un logo ya guardado, el sitio contestaba con el mismo y la app lo
  botaba: la próxima página lo esperaba por internet. Ahora solo se bota si cambió de verdad, y los de
  ESPN no se vuelven a preguntar en 14 días. (2) Un solo tamaño para los logos chicos: bajado una vez,
  sirve en todas las páginas. (3) Los de los juegos grabados y del día se bajan antes, con Home quieto.
  (4) El panel de un juego grabado toma logos y colores de los equipos que la app ya tiene
  (`TeamDirectory`), sin esperar las Key Plays.
- Pruebas: `GameTitleTest`, `GuideMatchupTest`, `GuideGameNamesTest`, `KeptImagesTest`. Falta verlo en la TV.

## Website (rctv-control)

| Cambio | Estado |
| --- | --- |
| Addons por cuenta | Hecho y publicado |
| Juegos en Banners (ESPN desde el navegador) | Hecho y publicado (PR #4) |
| Pegar link de juego de ESPN | En el PR #5 (merged) |
| Entrar con contraseña + "Tu contraseña" en Settings | PR #5 merged |
| Seekr por cuenta (Services → Seekr, con Test) | Subido a main; funciones `admin-secrets` y `test-service` publicadas; falta poner la llave y probar |
| Colecciones: "Pegar una lista" (de ChatGPT, con TMDB ID; revisa cada ID con su nombre y año) | Subido a main; `lookup` publicada; falta probar |

## Pendiente

- Banners: ya salen en la TV (confirmado por el dueño).
- Primera carga de canales con el IPTV nuevo: tarda (el dueño confirma que salen después).
- El generador de la lista curada (`tools/live-guide/make_curated_guide.py`) se perdió con el contenedor viejo: la lista se edita directo en `live-guide-curated.json`.
- La guía de programas del proveedor nuevo pesa ~94 MB (XML): en la Mi Box tarda minutos en leerse. Idea a futuro: prepararla en RCTV Core.

- Build nuevo y prueba en la TV de todo lo de arriba.
- RCTV Core (Oracle) también podría estar pidiendo rangos de días a ESPN: si es así, la app usa su propio camino (no se revisó el código del servidor, no está en este repo).
- Sin resolver: nombres M3U con comas;
  el modo curado se apaga si cambia el proveedor; Godfather crash; MEM-01 (sin evidencia en
  dispositivo); Content Studio; 4K primero; PIN de Kids.
