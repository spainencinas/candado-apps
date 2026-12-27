# Candado

App para Android (9 o posterior) que pide la huella para abrir las apps que elijas. Pensada para móviles Samsung.

- Solo se entra con la huella. No hay botón para usar el PIN ni la cara.
- Tras 5 huellas malas, la huella se desactiva y solo vale el código de 6 cifras de Microsoft Authenticator o Google Authenticator.
- Si alguien añade otra huella al móvil, también pide el código.
- Tras 5 códigos malos hay que esperar: 30 segundos, 1 minuto, 2 minutos... hasta 1 hora.
- «Tus apps»: dentro de Candado están las apps bloqueadas y se abren desde ahí sin pedir la huella otra vez.
- «Desactivar un rato»: de 5 minutos a 1 día. Mientras tanto nada pide la huella, salvo Candado. Después se activa solo.
- Al apagar la pantalla se vuelve a cerrar todo.
- Webs bloqueadas (Family Link, Nintendo o las que añadas): el navegador no las abre hasta poner la huella. Luego quedan abiertas 10 minutos o hasta apagar la pantalla.
- No manda datos a nadie. Usa internet solo para pasar al DNS de siempre las búsquedas de direcciones de los navegadores y para buscar versiones nuevas aquí.
- Al abrirla mira si hay una versión nueva en este repositorio y se actualiza sola. Android solo acepta la actualización si lleva la misma firma.

## Instalar en un Samsung

1. Abre `candado.apk` en el móvil y permite instalar apps de ese origen. Si no deja, desactiva mientras tanto Ajustes > Seguridad y privacidad > Bloqueador automático.
2. Abre Candado y lee el QR con la app Authenticator, mejor en otro móvil de casa. Escribe el código que sale.
3. Da los tres permisos que pide: Datos de uso, Aparecer encima y Batería sin límite. Si sale «Ajuste restringido»: ficha de la app > tres puntos > Permitir ajustes restringidos, y repite.
4. Entra con la huella y marca las apps. Desde ese momento, Ajustes también pide la huella.

## Ocultar las apps del escritorio

Lo hace el propio Samsung, porque Android no deja que una app oculte otras: mantén el dedo en un hueco de la pantalla de inicio > Ajustes > Ocultar aplicaciones en pantallas Inicio y Aplicaciones. Marca las mismas que en Candado.

## Lo que no puede hacer

- Las apps ocultas siguen saliendo en Ajustes > Aplicaciones y, en algunos modelos, en el buscador. Además, quien conozca el menú de ocultar del escritorio puede verlas. Para abrirlas hace falta la huella.
- Con el modo seguro de Samsung (mantener pulsado «Apagar») Android para todas las apps instaladas, también esta. Es un hueco, pero también la salida si pierdes el Authenticator: desde ahí se puede desinstalar.
- Los avisos y las miniaturas de apps recientes pueden seguir enseñando contenido.
- Si el Authenticator está en el mismo móvil y sin su propio bloqueo, quien tenga el móvil desbloqueado puede ver el código.
- Tarda una fracción de segundo en tapar la app, así que puede verse un instante.
- Android deja parar cualquier app desde el panel de apps activas en segundo plano. Candado intenta volver a arrancar solo en un minuto o dos.
- El teléfono, el teclado y las apps Authenticator no se pueden bloquear.

## El filtro de webs

Es una VPN local: Android la muestra con el icono de una llave, pero no hay ningún servidor fuera. Solo recibe las búsquedas de direcciones de los navegadores.

- Android admite una sola VPN a la vez. Con Tailscale u otra encendida, las webs no se filtran.
- Una página que ya estaba abierta puede seguir funcionando un rato: cierra la pestaña al terminar.
- Solo filtra navegadores, no las webs que se abren dentro de otras apps.
- Con un DNS privado puesto a mano en el móvil, no funciona. La app avisa.

## Compilar

`app/compilar.sh` pasa las pruebas de `pruebas/`, compila, firma y apunta el número en `version.txt`, que es lo que miran los móviles. Para publicar, sube VERSION y sube a main `candado.apk` y `version.txt` juntos. Si el repositorio pasa a ser privado, deja de actualizarse. La llave de firma no está aquí y nunca debe subirse: sin ella, para actualizar habría que desinstalar y volver a instalar.
