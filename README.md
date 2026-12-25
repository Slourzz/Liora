<div align="center">

<img src="./github-assets/LioraLogo.png" alt="Liora app icon" width="500" />

### Minimalist YouTube Music & Local Client

= Vibecoded project =

English · [Español](README_ES.md)

[**Download**](https://github.com/Slourzz/Liora/releases) · [**Features**](#features) · [**Contributing**](#contributing) · [**Discord**](https://discord.gg/nUNE9N5bNA) · [**Disclaimer**](#disclaimer)

</div>

---

<div align="center">

<img src="./github-assets/preview.png" alt="Liora banner" width="100%" />

<<<<<<< HEAD
## 🔌 Extensiones

Liora admite **proveedores externos** que viven en un repositorio aparte
([Liora-Extensions](https://github.com/Slourzz/Liora-Extensions)): Ajustes →
Extensiones → *Añadir repositorio* → la dirección de su `registry.json`.

Una extensión es un paquete `.lioraext` (un ZIP) con un `manifest.json` y su
código en JavaScript. Se instala, se verifica con su **SHA-256** y se ejecuta
en un motor **Rhino** aislado, sin acceso a las clases de Java.

### Qué límites impone el runtime, de verdad

- **Tiempo**: cada llamada a un proveedor tiene un plazo (20 s por defecto) y
  Rhino cuenta instrucciones: al pasarse, la ejecución se aborta. Un bucle
  infinito no cuelga la app.
- **Hilos**: cada extensión corre en su propio hilo y no comparte estado con
  Liora. Un fallo se marca en esa extensión y no afecta a las demás.
- **Red**: solo los dominios que declara el manifiesto, siempre por https, y
  **se comprueba en cada salto de una redirección**. Una cabecera de
  autorización no viaja a otro dominio.
- **Ficheros**: la extensión solo escribe en su propia carpeta y en las que
  Liora le concede.
- **Memoria**: **Rhino no impone un límite de memoria** y esta es la mayor
  debilidad del aislamiento: un script que reserve mucha memoria puede
  agotar el heap de la app. El límite de instrucciones acota el tiempo, no la
  memoria. Por eso un repositorio de extensiones **no oficial** es código de
  terceros con la confianza que merezca: instálalo solo si te fías de quien
  lo publica. Un proceso separado lo aislaría del todo, a costa de un
  servicio con su propia IPC; queda como mejora pendiente.

## 🧱 Stack técnico
=======
<h1><a id="features"></a>Features</h1>
>>>>>>> origin/main

<table>
<tr>
<td width="50%" valign="top">

#### Playback
- **YouTube Music** — Stream and search music through InnerTube.
- **YouTube Music Library Sync** — Access your personal library.
- **Local & Global Playback** — Combine local music and streaming.
- **Spotify Playlist Import** — Import playlists into Liora.
- **Automix** — Smooth transitions between tracks.
- **Animated lyrics** — Word-synced Apple Music-style lyrics.

#### Library
- Access saved songs, albums and playlists.
- Import external playlists and connect music services.
- Manage local and streaming music together.

</td>
<td width="50%" valign="top">

#### Experience
- **Pixel Material You** — Dynamic themes based on artwork.
- **Liquid Glass** — Translucent surfaces and polished UI.
- **Animated canvas** — Motion artwork on the player screen.
- **Animated album covers** — Dynamic artwork while listening.

#### Lyrics
- **Normal** — Clean, fluid, word-synchronized lyrics powered by AMLL.
- **Exaggerated** — Expressive lyrics powered by Spicy Lyrics.

</td>
</tr>
</table>

</div>

## FAQ

<details>
<summary><strong>Is it safe to sign in with my YouTube / Spotify account?</strong></summary>

Yes. Liora only obtains the web session token when you sign in through the app; your password is never stored.

</details>

<details>
<summary><strong>Do I have to sign in to use the app?</strong></summary>

No. Even without signing in, Liora handles song playback and search. Sign in only if you want to sync your YouTube Music / Spotify library or use Spotify Canvas.

</details>

<details>
<summary><strong>What is a vibecoded project?</strong></summary>

Liora is vibecoded: it is developed with the help of AI tools, guided by human ideas and direction.

</details>

<details>
<summary><strong>Is Liora available for iOS?</strong></summary>

No, it is only available for Android for now.

</details>

<details>
<summary><strong>The app feels laggy or runs poorly, what should I do?</strong></summary>

Send your report to our [Discord server](https://discord.gg/nUNE9N5bNA). Keep in mind that Liora is still in beta, so you may experience some performance issues.

</details>

<details>
<summary><strong>Why isn't Liquid Glass turning on?</strong></summary>

This may be because your Android version doesn't meet the requirements or your device has hardware limitations.

</details>

## Contributing

Anyone is welcome to contribute to **Liora Music**! Whether it's bug fixes, UI refinements, translations, or new features:

1. Fork the repository.
2. Create a branch for your change (`git checkout -b feature/your-feature`).
3. Commit your changes and open a Pull Request.

Have ideas or want to discuss development? Join our [Discord server](https://discord.gg/nUNE9N5bNA).

## Acknowledgments

- [Spicy Lyrics](https://github.com/Spikerko/spicy-lyrics) — Animated synchronized lyrics engine
- [AppleMusic-like Lyrics (AMLL)](https://github.com/amll-dev/applemusic-like-lyrics/tree/main) — Apple Music-style synchronized lyrics engine

## Disclaimer

Liora Music is an independent, open-source project and is not affiliated with, endorsed by, or connected to Google, YouTube, YouTube Music, or Spotify.

## License

This project is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)**. See the `LICENSE` file for details.
