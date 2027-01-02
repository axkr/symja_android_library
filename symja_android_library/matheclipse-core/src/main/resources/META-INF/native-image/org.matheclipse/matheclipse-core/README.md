# GraalVM reachability metadata for matheclipse-core

`reachability-metadata.json` is the modern unified format (GraalVM 23+). Do not
add the legacy `reflect-config.json` / `resource-config.json` next to it — the
two styles in one directory are a conflict waiting to happen.

The contents come from two sources: entries derived by reading the code, and
entries recorded by the `native-image-agent`. Both are needed. The agent only
sees what a session actually executes, and reading the code only finds what a
human thought to look for; each caught things the other missed.

Metadata for jline/jansi lives with the console application instead, since
matheclipse-core does not depend on them.

## Derived from the source

* **`org.matheclipse.core.reflection.system.rules.*Rules`** (65 classes plus
  `AutomaticRules`). `AutomaticRules.initialize()` registers a generated rule
  class at each symbol that owns its rules; `BuiltInSymbol.loadDeferredRules()`
  loads it on first access with `Class.forName(String, boolean, ClassLoader)`.
  The name is assembled at runtime, so native-image cannot reach these classes.
  Without them every affected symbol throws `IllegalStateException: Cannot load
  the built-in rules ...` the first time it is used.

  Regenerate after adding a rule class, from
  `org/matheclipse/core/reflection/system/rules/`:

      grep -o '"[A-Za-z0-9_]*"' AutomaticRules.java | sort -u

  One rule class can serve several symbols, so the class count is lower than the
  `defer()` count.

* **`org.logicng...jbuddy.BDDKernel`** — `BDDExpr` reads the BDD node table
  through the private `level`/`high`/`low` methods.

* **`org.apfloat.internal.*BuilderFactory`** — apfloat ships no metadata of its
  own and is not in the GraalVM reachability metadata repository.
  `ApfloatContext` resolves its `builderFactory` property with
  `Class.forName(String)` + `getConstructor().newInstance()`. Without this the
  image dies on the *first arithmetic operation*:

      ExceptionInInitializerError
        ApfloatConfigurationException: Error setting property "builderFactory"
          to value "org.apfloat.internal.LongBuilderFactory"
        ClassNotFoundException: org.apfloat.internal.LongBuilderFactory

  `LongBuilderFactory` is the default; `Int`/`Double`/`Float` are registered too
  because an `apfloat.properties` on the classpath can select any of them.

* The resource globs cover every file under `src/main/resources` (verified:
  2110 of 2110). `doc/*.md` plus `doc/functions/*.md` is ~8 MB of the image —
  drop those two entries if the build does not need the `?Symbol` help.
  `tz/zone.tab` (19 KB) is read by `data.GeoLocations` for `FindGeoLocation()`
  and the time zone estimate of `$GeoLocation`; without it both fall back to
  `Missing`/unset.

Deliberately *not* registered, because the reflective code cannot be reached in
a native image:

* `AndroidLoggerFix.fix()` only runs when `java.specification.vendor` contains
  "Android".
* `PatternMatcherAndInvoker.initInvoker()` is reachable only from `@Deprecated`
  constructors that nothing calls.
* `AbstractFunctionEvaluator.initSerializedRules()` and
  `BinomialCache.readBinomialCoefficients()` read `/ser/*.ser` and
  `/bin/binomials.dat`, which are not on the classpath. If those resources ever
  ship, both use `ObjectInputStream` and will additionally need serialization
  metadata.

## Recorded by the agent

Everything else: JDK locale and calendar data (`sun.text.resources.*`,
`sun.util.resources.cldr.*`) behind `DateObject`/`DateString`, the log4j
provider lookup, `IExpr[]` / `IExpr[][]` / `IPatternMatcher` array reflection,
and Paguro's `RrbTree$Node[]`.

To re-record after a dependency upgrade, run the shaded jar under the agent and
merge what is genuinely new:

    java -agentlib:native-image-agent=config-output-dir=/tmp/agent-out \
         -jar matheclipse-console-*-all.jar < probe-script.txt

Exercise a wide spread of functions — rules load lazily, so a session that only
touches `Sin` records almost nothing.
