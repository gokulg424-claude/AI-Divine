# YT Stats (Android app + home-screen widget)

Shows subscribers, video count, exact views and likes for the latest 15 videos, and 24h growth for
**any public YouTube channel** — just paste the channel link, no API key needed (an optional key adds total channel views).
It includes a resizable home-screen widget that refreshes about every 30 minutes; tap ⟳ on it to refresh now.

## Build in the cloud (no Android tools needed on your PC)
Every push to the `yt-stats-app` branch makes GitHub Actions build a signed APK and publish it as a **Release**.

1. Create an empty **private** repo on github.com named `yt-stats-app` (no README).
2. Push this folder to it:
   ```
   git remote add origin https://github.com/<you>/yt-stats-app.git
   git push -u origin yt-stats-app
   ```
3. Wait about 4 minutes. Check progress in the repo's **Actions** tab.
4. On your phone, open the repo's **Releases** page, tap `YT-Stats.apk`, and install it
   (allow "Install unknown apps" for your browser when Android asks).

## Use it
1. Get a free API key: console.cloud.google.com → new project → enable **YouTube Data API v3**
   → Credentials → Create credentials → API key.
2. Open YT Stats, paste the key, type a channel (`@handle`, `UC…` ID or a channel link), then tap **Save & load**.
3. Long-press your home screen → Widgets → **YT Stats** → drag it onto the screen.

Note: YouTube's public API rounds subscriber counts to 3 significant figures.
