# Candado

App para Android (9 o posterior) que pide la huella para abrir las apps que elijas. Pensada para móviles Samsung.

- Solo se entra con la huella. No hay botón para usar el PIN ni la cara.
- Tras 5 huellas malas, la huella se desactiva y solo vale el código de 6 cifras de Microsoft Authenticator o Google Authenticator.
- Si alguien añade otra huella al móvil, también pide el código.
- Tras 5 códigos malos hay que esperar: 30 segundos, 1 minuto, 2 minutos... hasta 1 hora.
- «Tus apps»: dentro de Candado están las apps bloqueadas y se abren desde ahí sin pedir la huella otra vez.
- Al apagar la pantalla se vuelve a cerrar todo.
- No tiene permiso de internet. Nada sale del móvil.

## Instalar en un Samsung

1. Abre `candado.apk` en el móvil y permite instalar apps de ese origen. Si no deja, desactiva mientras tanto Ajustes > Seguridad y privacidad > Bloqueador automático.
2. Abre Candado y lee el QR con la app Authenticator, mejor en otro móvil de casa. Escribe el código que sale.
3. Pulsa «Abrir Accesibilidad» > Aplicaciones instaladas > Candado, y actívalo. Si sale «Ajuste restringido»: ficha de la app > tres puntos > Permitir ajustes restringidos, y repite.
4. En cuanto se activa, Ajustes ya pide la huella. Vuelve a Candado y marca las apps.
5. Si deja de funcionar al cabo de unos días: Ajustes > Batería > Límites de uso en segundo plano > Aplicaciones que nunca se suspenden, y añade Candado.

## Ocultar las apps del escritorio

Lo hace el propio Samsung, porque Android no deja que una app oculte otras: mantén el dedo en un hueco de la pantalla de inicio > Ajustes > Ocultar aplicaciones en pantallas Inicio y Aplicaciones. Marca las mismas que en Candado.

## Lo que no puede hacer

- Las apps ocultas siguen saliendo en Ajustes > Aplicaciones y, en algunos modelos, en el buscador. Además, quien conozca el menú de ocultar del escritorio puede verlas. Para abrirlas hace falta la huella.
- Con el modo seguro de Samsung (mantener pulsado «Apagar») Android para todas las apps instaladas, también esta. Es un hueco, pero también la salida si pierdes el Authenticator: desde ahí se puede desinstalar.
- Los avisos y las miniaturas de apps recientes pueden seguir enseñando contenido.
- Si el Authenticator está en el mismo móvil y sin su propio bloqueo, quien tenga el móvil desbloqueado puede ver el código.
- Algunas apps de bancos avisan o no se abren si hay un servicio de Accesibilidad activo.
- El teléfono, el teclado y las apps Authenticator no se pueden bloquear.

## Compilar

`app/compilar.sh` pasa las pruebas de `pruebas/`, compila y firma. La llave de firma no está aquí y nunca debe subirse: sin ella, para actualizar habría que desinstalar y volver a instalar.
