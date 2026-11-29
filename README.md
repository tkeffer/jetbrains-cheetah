# JetBrains plugin for the Cheetah template language

## Installing the Cheetah plugin in PyCharm

The plugin is built as `build/distributions/pycharm-cheetah-0.2.0.zip`. It was built and tested on PyCharm 2026.2.1 and works in both Community and Pro (2025.2 or newer, build 252+).

### Option A: Install the prebuilt zip

1. In PyCharm, open **Settings** (`Cmd+,` on macOS) and go to **Plugins**.
2. Click the gear icon and choose **Install Plugin from Disk…**.
3. Select `build/distributions/pycharm-cheetah-0.2.0.zip` and click **OK**.
4. Restart PyCharm when it asks.

### Option B: Build the zip yourself

1. Install a JDK 25 or newer. PyCharm's bundled JBR works:
   ```
   export JAVA_HOME=/Applications/PyCharm.app/Contents/jbr/Contents/Home
   ```
2. Edit `build.gradle.kts` so the `local("/Applications/PyCharm.app")` line points at your PyCharm install. On another machine, or with a different PyCharm location, this path must change.
3. Build:
   ```
   gradle buildPlugin
   ```
   The zip is written to `build/distributions/`. Then install it as in Option A.

### Option C: Try it in a sandbox IDE

Run `gradle runIde`. It starts a separate PyCharm instance with the plugin loaded, so you can try it without installing anything.

### Using it

- Files ending in `.tmpl` or `.inc` are recognized as Cheetah templates.
- The inner extension picks the surrounding language. For example, `index.html.tmpl` gets HTML and `data.xml.tmpl` gets XML. Plain `.tmpl` and `.inc` files default to HTML.
- You can override the surrounding language under **Settings → Languages & Frameworks → Template Data Languages**.
- If another plugin has already claimed `*.tmpl`, go to **Settings → Editor → File Types**, find **Cheetah**, and make sure `*.tmpl` and `*.inc` are listed there.
