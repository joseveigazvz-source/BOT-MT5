# Filtro Privacidad (Android)

App que imita un **protector de pantalla antiespía** en el móvil: tú, que miras de frente
y de cerca, sigues leyendo; quien mira de lado, por encima del hombro o desde lejos ve
mucho peor. Y con el **modo guardián**, si otra cara aparece mirando, la pantalla se pone
en negro al momento.

## Aviso importante: qué puede y qué no puede hacer el software

Un cristal antiespía de verdad lleva unas **micro-láminas físicas** (como una persiana
microscópica) que solo dejan salir la luz hacia delante. **Ninguna app puede cambiar hacia
dónde sale la luz de la pantalla**; eso es hardware. Por eso esta app combina dos capas:

| Capa | Cómo funciona | Eficacia real |
|------|---------------|---------------|
| **1. Filtro de pantalla** | Oscurece la imagen y le añade una micro-rejilla de líneas. Con poco brillo y bajo contraste, quien mira en ángulo o desde más lejos pierde legibilidad mucho antes que tú. | Lo dificulta, **no lo impide**. Funciona mejor con el brillo bajo y modo oscuro, y en pantallas LCD. |
| **2. Modo guardián** | La cámara frontal cuenta las caras que miran la pantalla (detección en el propio móvil, sin internet). Si hay **2 o más**, tapa la pantalla en negro. Toca para seguir viendo 10 s. | Protección **de verdad**, no depende del ángulo. Gasta algo más de batería y Android muestra el punto verde de cámara en uso. |

Opcional: "Tapar también si yo no estoy mirando" pone la pantalla en negro cuando la
cámara no ve ninguna cara (por ejemplo, si dejas el móvil sobre la mesa).

Si quieres la sensación exacta de un cristal antiespía, la única forma es un protector
físico o un móvil con pantalla de privacidad por hardware. Esta app es lo más cerca que
se puede llegar por software.

## Instalar en el móvil

1. Abre en el móvil la página **Releases** de este repositorio en GitHub y busca
   **"Filtro Privacidad (APK para Android)"**.
   (También está en *Actions → Filtro Privacidad - compilar APK → Artifacts*.)
2. Descarga `FiltroPrivacidad.apk` y ábrelo. Si Android lo pide, permite
   *instalar apps desconocidas* para el navegador.
3. Abre **Filtro Privacidad** y pulsa **Activar filtro**. La primera vez te pedirá el
   permiso *Mostrar sobre otras apps*: actívalo y vuelve atrás.
4. (Opcional) Activa **Tapar la pantalla si otra persona mira** y concede la cámara.
5. (Opcional) Despliega los ajustes rápidos → lápiz de editar → arrastra el botón
   **Privacidad** para activarlo con un toque.

Requiere Android 8.0 o superior. No funciona en iPhone: iOS no permite que una app
dibuje encima de las demás.

## Ajustes

- **Intensidad**: cuánto se oscurece la pantalla. Usa la más alta con la que tú leas bien.
- **Patrón**: líneas verticales (mejor contra quien está sentado a tu lado), horizontales
  (contra quien mira desde arriba o abajo), rejilla, o solo oscurecer.
- **Finura**: grosor de las líneas en píxeles. 2–3 px casi no se nota de cerca.

Nota técnica: en Android 12+ el sistema no deja pasar los toques a través de una capa con
más del 80 % de opacidad, así que el filtro normal llega como mucho a ese valor. El
apagón del modo guardián sí es negro total.

## Compilar tú mismo

```bash
cd privacy-screen-android
./gradlew assembleDebug
# APK en app/build/outputs/apk/debug/app-debug.apk
```

El workflow `.github/workflows/privacy-screen-apk.yml` lo compila automáticamente en cada
push que toque esta carpeta.
