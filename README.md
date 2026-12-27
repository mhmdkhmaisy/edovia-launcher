<p align="center"><img src=".github/edovia-icon.png" width="96" height="96" alt="Edovia"></p>

# Edovia Launcher

The game launcher for servers on [Edovia](https://edovia.app). It shows the server's news and status in the look its owner picked, then installs, updates and starts the game client.

Server owners don't build this themselves. Edovia gives each server its own copy from the dashboard, ready to share with players.

To run your own Edovia, download `edovia-launcher.jar` from [Releases](https://github.com/mhmdkhmaisy/edovia-launcher/releases) and install it with `php artisan edovia:launcher:install edovia-launcher.jar`. Every server's download is made from it.

## How it works

1. Edovia writes `edovia-launcher.properties` into the server's copy of the jar. It holds only public values: the server's public ID, the Edovia address, and the public key that Edovia signs client manifests with. A launcher never contains a server's API key or any other secret.
2. The launcher reads the server's look, clients and news from the public API (`GET /api/v1/servers/{id}/launcher`).
3. When a client needs installing or updating, the launcher fetches the client's manifest. That is the list of files with their sizes and SHA-256 hashes, signed with Ed25519. The launcher checks the signature against the built-in key, and refuses the manifest if it's for another server or client, or if any path would leave the client folder.
4. It downloads only the files that changed, and checks each one's size and hash before moving it into place. A broken or tampered download is never installed.
5. It starts the client with the Java it runs on, plus the owner's allowed options (`-Xmx`, `-Xms`, `-D…`).

Updates happen on their own: the launcher checks the selected client as it opens, downloads what changed and shows the version's notes. When Edovia can't be reached it still starts clients it installed before. Next to Play now, players can tick Auto-launch (start the game as soon as it's up to date) and Auto-close (close the launcher 3 seconds after the game starts). Settings also has Repair game files and Open game folder.

Clients are installed under `%APPDATA%\Edovia\<server>` on Windows, `~/Library/Application Support/Edovia/<server>` on macOS, and `~/.local/share/edovia/<server>` on Linux.

The launcher updates itself the same way. Edovia serves the launcher it has installed as a client with the reserved ID `00000000000000000000000000`, with the same signed manifest. A newer version is downloaded in the background into `launcher/<version>` in the folder above, and the installed launcher hands over to it on the next start. The installed jar or app is never replaced, so it's what runs if an update doesn't work, and the server's settings always come from it. Edovia can also go back to an older version, but never to one older than what the player installed.

The checks and the installer live in [edovia-java-core](https://github.com/mhmdkhmaisy/edovia-java-core) (`launcher()`, `TrustedKey`, `ClientInstaller`), so a custom launcher can use them too.

## Styles and layouts

The launcher draws the server's website theme, so the launcher and the website look like one product, with the same fonts, frames and pictures: **Nightfall** (dark, carved capitals, fine double frames), **Arena** (black, heavy capitals, slanted Play button) or **Daybreak** (light, round and soft). Owners can pick another theme on the dashboard's Launcher, Look tab; the colour, logo and background also come from the website unless they're set there.

A large picture fills the window behind everything: the server's own background, or the theme's, tinted in the accent. It fades out behind text. An accent that white text wouldn't be readable on is darkened just enough, or gets dark text when it's a bright one, by the same rule as the website (`ThemeTest` checks every theme at 4.5:1). Names in letters the theme's font doesn't have use the system's font.

There are two layouts:

- **Full**: its own window frame, games on the left, the server's name and status on the large picture, news with pictures and What's new, and Play now with the Auto-launch and Auto-close boxes.
- **Compact**: a small splash with no buttons. It checks for updates, downloads them and starts the game by itself, then closes. Buttons only appear if something goes wrong (Try again, Close).

The launcher always opens as a small splash in the look it last saw, then becomes the full window or carries on as the compact one. Both match the preview on the dashboard.

## Windows installer

Each server can also get a Windows installer, `<Server> Setup.exe`. It installs the launcher for the current user (no admin rights) with Start menu and desktop shortcuts and an uninstaller. It brings two Javas, so players install nothing: a small one for the launcher, and the one the server owner picked for the game (Java 8, 11, 17, 21 or 25, Eclipse Temurin). The game's files stay in the player's data folder when it's uninstalled.

If the server's plan stops including the Windows installer, launchers installed from it keep working: they show a note saying why and wait a few seconds before starting the game. They know they came from an installer by `-Dedovia.edition=windows`, which `build.ps1` sets. The plain jar is never delayed.

Edovia builds it outside the web host:

1. An owner clicks **Build installer** on the dashboard. Edovia starts the `windows-installer` workflow here through the GitHub API with the build's ID.
2. The workflow runs `packaging/windows/run-build.ps1`. It fetches the build's spec (public values only: the server ID, name, accent, icon and the settings file) and the launcher jar from Edovia, downloads the game's Java, and runs `build.ps1`: jlink, jpackage (an app image), the icon, then Inno Setup.
3. It uploads `Setup.exe` back to Edovia, which offers it on the dashboard and the website's Play page.

Setup: the repository variable `EDOVIA_URL` and the secret `EDOVIA_BUILDER_SECRET` (the same value as in Edovia's `.env`). To try the packaging without Edovia, run the workflow by hand with the build ID `test`; it keeps a sample installer as a run artifact.

Installers aren't code-signed yet, so Windows SmartScreen warns on first run. `packaging/windows/sign.ps1` is where signing plugs in: set `EDOVIA_SIGN=1` and fill in the signtool command.

To build one locally (Windows, JDK 17+, Inno Setup 6):

```powershell
.\packaging\windowsuild.ps1 -Spec packaging\windows\sample-spec.json -LauncherJar target\edovia-launcher.jar -ClientJre <a Java home> -Out out
```

## Development

Java 17 or newer.

```bash
./mvnw verify                 # build and test; the runnable jar is target/edovia-launcher.jar
```

To run against a local Edovia, write a config file and point the launcher at it:

```properties
server_id=01m9tn7kdztthj0zpnt5z3af5g
api_url=http://edovia.localhost:8000
trusted_key=<the public key from php artisan edovia:launcher:keygen>
folder=my-test-server
```

```bash
java -Dedovia.config=dev.properties -jar target/edovia-launcher.jar
```

## License

MIT. The jar also has fonts under the SIL Open Font License (Cinzel, Barlow Condensed, Baloo 2, Instrument Sans and Nunito, cut down to the letters the launcher needs; licences beside them in `fonts/`) and the WebP reader from [TwelveMonkeys ImageIO](https://github.com/haraldk/TwelveMonkeys) under the BSD 3-Clause License (`META-INF/licenses`).