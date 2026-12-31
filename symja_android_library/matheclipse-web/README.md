# matheclipse-web (Symja in the browser with CheerpJ)

Runs Symja in the browser with CheerpJ in library mode, inside a Web Worker. There are two pages:

- **Notebook**: the matheclipse-io notebook UI with its kernel running in the browser instead of on a server.
- **Spike**: the original feasibility and timing page (`spike.html`).

All commands below are run from `symja_android_library/` (the folder with the parent `pom.xml`).

## Notebook

The notebook page (`index.html` and `media/js/*` of matheclipse-io) normally talks to the `/ajax/*` servlets.
Here `src/main/notebook/kernel*.js` hand those requests to a Web Worker running CheerpJ.
`NotebookKernel` (`call`, `upload`, `download`) answers them through `BrowserNotebook`, which runs the real matheclipse-io servlets' `doGet`/`doPost` with stand-in request, session and response objects.

1. Build the kernel jars into `matheclipse-web/target/notebook/jars/`, and the ProGuard-shrunk copies into `matheclipse-web/target/notebook/jars-min/`:

       mvn -pl matheclipse-web -am package -DskipTests

   The browser downloads every jar in full before the first evaluation, so the site publishes the shrunk set (about 37 MB instead of 66 MB).
   ProGuard removes unused classes and members from all jars and renames the classes of third-party libraries; Symja's own classes keep their names.
   The rules live in `src/main/proguard/notebook.pro`, including every class that is reached only by name: `Class.forName`, reflection, service files, log4j plugins, and the Java source that `Compile` generates at run time.
   A new class reached that way needs a rule there.
   ProGuard reads the JDK's `jmods`, so Maven must run on a JDK that ships them (Homebrew openjdk, GraalVM; not Temurin 25).
   `-Dnotebook.shrink.skip=true` skips the step; `target/proguard/` holds the log, `mapping.txt`, `usage.txt` and `seeds.txt`.

   The kernel leaves out `matheclipse-astro`, `-nlp`, `-dataset` and `-semantic` for their size, and `-or-tools`, which needs native libraries; their functions stay unevaluated.
   To add one of the first four, change its scope from `provided` to the default in `pom.xml` and check the libraries it brings for classes that they load by name.

2. Export the documentation pane as static JSON into `matheclipse-web/target/notebook/doc-json/` (or skip this step and pass `--mock` in step 3):

       matheclipse-web/tools/doc-export/export-docs.sh

3. Assemble the static site in `matheclipse-web/target/notebook-site/`:

       matheclipse-web/tools/build-notebook-site.sh

   It takes the jars from `jars-min/`; `--full-jars` takes the unshrunk `jars/` instead, which tells a ProGuard problem apart from any other.

4. Serve it:

       node matheclipse-web/tools/range-server.mjs --site matheclipse-web/target/notebook-site --jars matheclipse-web/target/notebook-site/jars

5. Open <http://localhost:8787/>.

`tools/deploy-cloudflare.sh` deploys `target/notebook-site/` to Cloudflare (`--assemble-only` stops before the upload).
It takes the account ID and API token from `matheclipse-web/.env` (`CF_ACCOUNT_ID`, `CF_WORKER_TOKEN`; git-ignored) or, when that file is missing, from the macOS Keychain items `symja-cf-account-id` and `symja-cf-worker-token`:

    security add-generic-password -a "$USER" -s symja-cf-account-id -w
    security add-generic-password -a "$USER" -s symja-cf-worker-token -w

Each command prompts for the value, so it never lands in the shell history.

### Changing the CheerpJ version

`src/main/notebook/kernel-config.js` names the runtime: `loader` (CheerpJ 5.1) and `javaVersion` (21).
`src/main/notebook/kernel-preload.json` lists the parts of that runtime which the kernel reads while it starts, so that the browser fetches them in parallel on a first visit.
The list only fits the loader and Java version it was recorded with; `build-notebook-site.sh` stops when they differ.
To change the version:

1. Compare the old and the new runtime on the spike page (`loader=`, see below).
2. Change `loader` or `javaVersion` in `kernel-config.js`, and the same two values in `kernel-preload.json`, with `"resources":{"/lt/etc/users":[0,131072]}` as a placeholder list (CheerpJ also reports preloaded parts that nothing read, so a full old list would pass them on).
3. Build and open the site, evaluate `Integrate(x^2*Sin(x),x)` and `Plot(Sin(x),{x,0,10})`, and run this in the browser console:

       copy(await symjaKernel.recordPreload())

4. Paste the result into `kernel-preload.json` and build the site again.

CheerpJ's WasmGC engine (`wasmGC: true`, a preview in 5.1) is not used: it fails with a `TypeError` while Symja initialises.
`spike.html?wasmgc=1` tells whether a later version runs.

## Spike

`SymjaCheerpJ` (Java) exposes `init`, `eval`, `benchmarkInputs`, `selfTestNames` and `selfTest`, all returning JSON strings.
`spike.html` starts `spike-worker.js`, times each step, and exposes the results as `window.spikeResults` (`window.spikeDone` is set when finished).

### Build

    mvn -pl matheclipse-web -am package -DskipTests -Dspike.skip=false

Jars and `classpath.txt` end up in `matheclipse-web/target/site/jars/`.
Without `-Dspike.skip=false`, only the notebook jars are written and the spike page fails with `classpath.txt HTTP 404`.

### Run

    node matheclipse-web/tools/range-server.mjs [--port 8787] [--no-store] [--no-range] [--site <dir>] [--jars <dir>]

The server supports HTTP Range requests (required by CheerpJ), never compresses, serves `/jars/*` from `target/site/jars/` and the rest from `src/main/site/`.
`--no-store` disables caching so every jar load is cold. Stats are at `/__stats` (`?reset=1` clears them).

Open <http://localhost:8787/spike.html?version=21&auto=1> (without `auto=1` press Start). Query parameters:

- `version=21|25`: the Java version; Hipparchus 5 needs at least 21.
- `loader=<build>`: another CheerpJ runtime, for example `5.0` or the nightly `20261119_3844`; default 5.1.
- `wasmgc=1`: CheerpJ's WasmGC engine.
- `preload=1`: use `/kernel-preload.json`; only on the assembled notebook site, to which `deploy-cloudflare.sh` adds the spike page.
- `jars=static`: download the jars whole, as the notebook does; `jarcache=api` keeps them in Cache Storage.

Built with CheerpJ (Community licence).
