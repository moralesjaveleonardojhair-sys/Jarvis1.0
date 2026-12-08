# Jarvis para Android

Asistente de voz que escucha en segundo plano (con la pantalla apagada) y responde cuando dices "Jarvis".

## Cómo instalarlo en tu celular
1. Instala **Android Studio** en una computadora (gratis, developer.android.com/studio).
2. Descomprime este zip y abre la carpeta `Jarvis` con *File > Open*. Espera a que termine "Gradle sync" (acepta usar Gradle 8.7 si lo pide).
3. En tu celular: Ajustes > Acerca del teléfono > toca 7 veces "Número de compilación" > Opciones de desarrollador > activa **Depuración USB**.
4. Conecta el celular por USB, acepta el aviso y pulsa el botón verde **Run** (▶). Se instala y abre solo.
   - Para tener el archivo APK: Build > Build Bundle(s)/APK(s) > Build APK(s). Pásalo a tu celular y ábrelo (permite "instalar apps desconocidas").

## Primer uso (en la app, de arriba a abajo)
1. **Permisos**: micrófono, llamadas, contactos, notificaciones.
2. **Abrir apps**: activa "Mostrar sobre otras apps" (sin esto Android bloquea que Jarvis abra apps con la pantalla apagada).
3. **Acceso a notificaciones**: opcional, para "Jarvis, lee mis notificaciones".
4. **Quitar ahorro de batería**: para que Android no cierre a Jarvis.
5. Pulsa **Activar Jarvis**.

## Sin internet
En Ajustes del celular busca "Reconocimiento de voz sin conexión" (o app Google > Ajustes > Voz > Reconocimiento de voz sin conexión) y descarga **Español**. Jarvis usa ese modo automáticamente y pasa a modo en línea si no está disponible.

## Comandos (siempre empieza con "Jarvis", o di "Jarvis" y espera "Dime")
hora, fecha, abre WhatsApp/cualquier app instalada, llama a mamá o al 987654321, WhatsApp al 987654321 hola, mensaje al 987654321 hola, llévame a Miraflores, reproduce salsa (en Spotify o YouTube), busca recetas, clima en Cusco, temporizador de 5 minutos, alarma a las 7 30, enciende/apaga la linterna, sube/baja el volumen, anota comprar pan, lee mis notas, lee mis notificaciones, calcula 15 por 8, chiste.

## Límites reales
- El reconocimiento de Android puede hacer un pequeño sonido al reiniciarse, y algunos fabricantes (Xiaomi, Huawei, Samsung) cierran servicios en segundo plano: desactiva el ahorro de batería para Jarvis.
- La voz es la del motor de texto a voz del celular (se hace grave y lenta). Para otra voz: Ajustes > Salida de texto a voz.
- Código no compilado ni probado en un dispositivo por quien lo generó: si Android Studio marca un error, copia el mensaje y se corrige.

## Alternativa sin Android Studio: crear el APK en la nube (GitHub)
1. Crea una cuenta gratis en github.com y un repositorio nuevo.
2. Sube **todo el contenido de esta carpeta** (incluida la carpeta oculta `.github`) arrastrándola desde una computadora.
3. En la pestaña **Actions**, abre "Construir APK de Jarvis" y espera unos minutos.
4. Abre la ejecución terminada, baja a **Artifacts** y descarga **Jarvis-APK**. Dentro está `app-debug.apk`: ábrelo en tu celular e instala (permite "instalar apps desconocidas").
