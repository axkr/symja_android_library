## GeogravityModelData

```
GeogravityModelData(location, property)
```

> returns the Earth's gravity at `location`. Without `property` an association of all properties is returned.

`location` is a `GeoPosition`, its altitude in meters above the WGS84 ellipsoid; a position without
altitude is on the ellipsoid, not on the ground, as Symja has no terrain elevation data. Gravity is the
attraction of the Earth's mass together with the centrifugal acceleration of its rotation, as a
gravimeter at rest measures it. The attraction is the spherical harmonic model EIGEN-6S of GFZ and
GRGS, up to degree and order 240, evaluated by [Orekit](https://www.orekit.org/).

The property is a single name, one of `"Magnitude"`, `"NorthComponent"`, `"EastComponent"`, `"DownComponent"` and
`"HorizontalComponent"` in `"Meters"/"Seconds"^2`, `"Declination"` and `"Inclination"` of the
gravity vector in `"AngularDegrees"`, and `"Potential"`, the potential energy per unit mass in
`"Joules"/"Kilograms"`, which is negative.

`GeogravityModelData` is implemented in the `matheclipse-astro` module and is not available in a
`matheclipse-core` only build.

See
* [Wikipedia - Geopotential model](https://en.wikipedia.org/wiki/Geopotential_model)

### Examples

```
>> GeogravityModelData(GeoPosition({0, 0, 0}), "Magnitude")
Quantity(9.78029,"Meters"/"Seconds"^2)

>> GeogravityModelData(GeoPosition({51.32, 9.49, 400000}), "Magnitude")
Quantity(8.68506,"Meters"/"Seconds"^2)
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GeogravityModelData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/AstroGeophysicsFunctions.java#L295)
