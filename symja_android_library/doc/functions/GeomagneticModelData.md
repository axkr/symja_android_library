## GeomagneticModelData

```
GeomagneticModelData(location, date, property)
```

> returns the Earth's main magnetic field at `location` and `date`. Without `date` the current date is used, without `property` an association of all properties is returned.

`location` is a `GeoPosition`, its altitude in meters above the WGS84 ellipsoid. Symja has no
terrain elevation data, so a position without altitude is on the ellipsoid, not on the ground. The
property is a single name; the properties are
`"Magnitude"`, `"NorthComponent"`, `"EastComponent"`, `"DownComponent"` and
`"HorizontalComponent"` in `"Nanoteslas"`, and `"Declination"` (east of north) and
`"Inclination"` (below the horizontal) in `"AngularDegrees"`. `"Potential"` is not available.

The model is the World Magnetic Model WMM-2025 from 2025 to 2030 and the International Geomagnetic
Reference Field IGRF-14 from 1900 to 2025, both evaluated by [Orekit](https://www.orekit.org/).
`Method -> {"Model" -> "WMM"}` or `Method -> {"Model" -> "IGRF"}` selects one of them. Outside its years a model gives
`Missing("NotAvailable")`.

`GeomagneticModelData` is implemented in the `matheclipse-astro` module and is not available in a
`matheclipse-core` only build.

See
* [Wikipedia - World Magnetic Model](https://en.wikipedia.org/wiki/World_Magnetic_Model)
* [Wikipedia - International Geomagnetic Reference Field](https://en.wikipedia.org/wiki/International_Geomagnetic_Reference_Field)

### Examples

```
>> Lookup(GeomagneticModelData(GeoPosition({43, 93, 65000}), DateObject({2025,1,1,0,0,0})), {"Declination","Inclination","Magnitude"})
{Quantity(0.496358,"AngularDegrees"),Quantity(64.09661,"AngularDegrees"),Quantity(55626.62,"Nanoteslas")}

>> GeomagneticModelData(GeoPosition({51.32, 9.49}), DateObject({2026,1,1}), "Declination", Method->{"Model"->"IGRF"})
Quantity(3.9487,"AngularDegrees")

>> GeomagneticModelData(GeoPosition({51, 9}), DateObject({2035,1,1}), "Declination")
GeomagneticModelData: Calculations for WMM are only valid between the years 2025 and 2030.
Missing(NotAvailable)
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GeomagneticModelData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/AstroGeophysicsFunctions.java#L196)
