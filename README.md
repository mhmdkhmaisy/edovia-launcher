# Edovia Launcher

The game launcher for servers on [Edovia](https://edovia.com). It shows the server's news and status in the look its owner picked, then installs, updates and starts the game client.

Server owners don't build this themselves. Edovia gives each server its own copy from the dashboard, ready to share with players.

To run your own Edovia, download `edovia-launcher.jar` from [Releases](https://github.com/mhmdkhmaisy/edovia-launcher/releases) and install it with `php artisan edovia:launcher:install edovia-launcher.jar`. Every server's download is made from it.

## How it works

1. Edovia writes `edovia-launcher.properties` into the server's copy of the jar. It holds only public values: the server's public ID, the Edovia address, and the public key that Edovia signs client manifests with. A launcher never contains a server's API key or any other secret.
2. The launcher reads the server's look, clients and news from the public API (`GET /api/v1/servers/{id}/launcher`).
3. When a player presses Install, Update or Play, the launcher fetches the client's manifest. That is the list of files with their sizes and SHA-256 hashes, signed with Ed25519. The launcher checks the signature against the built-in key, and refuses the manifest if it's for another server or client, or if any path would leave the client folder.
4. It downloads only the files that changed, and checks each one's size and hash before moving it into place. A broken or tampered download is never installed.
5. It starts the client with the Java it runs on, plus the owner's allowed options (`-Xmx`, `-Xms`, `-D…`).

Updates happen on their own: the launcher checks the selected client as it opens, downloads what changed and shows the version's notes. When Edovia can't be reached it still starts clients it installed before. After the game starts it closes with a short countdown, or minimizes or stays open, as the player picks in Settings.

Clients are installed under `%APPDATA%\Edovia\<server>` on Windows, `~/Library/Application Support/Edovia/<server>` on macOS, and `~/.local/share/edovia/<server>` on Linux.

The checks and the installer live in [edovia-java-core](https://github.com/mhmdkhmaisy/edovia-java-core) (`launcher()`, `TrustedKey`, `ClientInstaller`), so a custom launcher can use them too.

## Templates

`modern_dark` (client list on the left, news on the right), `minimal` (one centred column), and `gaming` (bold title, accent gradient or background image). They match the preview on the Edovia dashboard's Launcher, Look tab.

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

MIT