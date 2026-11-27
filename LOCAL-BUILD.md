# Local build settings

The app reads three optional Gradle properties at build time:

| Property | What it sets | Default |
|---|---|---|
| `spectraq.serverUrl` | The remote server the app uploads to in drive mode (`BuildConfig.SERVER_URL`) | empty: the app uses `http://127.0.0.1:8000` |
| `spectraq.shopPin` | The shop PIN on the login screen (`BuildConfig.SHOP_PIN`) | `000000` |
| `spectraq.demoPin` | The demo mechanic's PIN (`BuildConfig.DEMO_PIN`) | `000000` |

Put your own values in `~/.gradle/gradle.properties` (outside the repo), for example `spectraq.serverUrl=https://your-server.example`.
Never commit real addresses or PINs to the repo.
