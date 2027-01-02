# Unit database generator data

Input data for `org.matheclipse.tools.units.UnitsJsonGenerator`, which generates
`matheclipse-core/src/main/resources/units/units.json` — the unit database for Symja's
quantity/unit system (see `QUANTITY_REFACTORING_PLAN.md` in the repository root).

## Files

- `default_en.txt`, `constants_en.txt` — **vendored copies of pint's unit definition database**,
  retrieved 2026-08-11 from the master branch of <https://github.com/hgrecco/pint>
  (`pint/default_en.txt`, `pint/constants_en.txt`). Pint is licensed under the BSD 3-Clause
  License, copyright 2012 by Hernan E. Grecco and pint contributors; see
  <https://github.com/hgrecco/pint/blob/master/LICENSE>. Do not edit these files — refresh them
  from upstream instead and re-run the generator.
- `units_overrides.json` — hand-curated overlay: confirmed WMA canonical names (everything else
  gets an auto-generated name marked `"provisional": true`), WL-only units (USDollars,
  temperature-difference units, PureUnities, Gregorian Months), and corrections where pint's
  conventions differ from WMA/SI (international vs. US-survey feet for fathom/rod/acre, exact
  IAU parsec, SI-equivalent gauss/maxwell/oersted instead of Gaussian-CGS).

## Regenerating units.json

```
cd symja_android_library/tools/src/main/java
javac --release 11 -encoding UTF-8 -d /tmp/units-classes org/matheclipse/tools/units/*.java
java -cp /tmp/units-classes org.matheclipse.tools.units.UnitsJsonGenerator
```

(Or run `UnitsJsonGenerator.main` from an IDE; the repository root is auto-detected, or pass
`--repo <path>`.) The run writes `units.json` plus a generation report
(`tools/target/units-report.txt`) listing unresolved units, provisional names awaiting curation
in `units_overrides.json`, and every legacy `si.properties` key that could not be attached as an
alias (with the value discrepancy, e.g. CODATA-vintage differences).

The legacy short names from `matheclipse-core/src/main/resources/unit/si.properties` are imported
as aliases automatically (matched by exact base-expansion value); prefixed short names like `kW`
need no alias because the runtime resolves them by prefix-splitting.
