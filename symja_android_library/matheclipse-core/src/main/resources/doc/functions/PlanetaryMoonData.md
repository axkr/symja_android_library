## PlanetaryMoonData

```
PlanetaryMoonData()
```

> returns the list of known planetary moons as `Entity("PlanetaryMoon", name)` - currently the Earth's Moon.

```
PlanetaryMoonData("Properties")
```

> returns the list of supported properties.

```
PlanetaryMoonData(moon, property)
```

> returns the `property` of the `moon`.

```
PlanetaryMoonData(moon, {property, date})
```

> returns the `property` of the `moon` at the `date`, for properties which change with time.

The physical properties come from the IAU 2015 radius, the JPL gravitational parameter and the WGCCRE 2015 rotation model. 
`"LibrationLongitude"` and `"LibrationLatitude"` are the selenographic longitude and latitude of the centre of the Earth, which is
the centre of the visible lunar disk. They are computed from the lunar libration angles of the JPL DE440 ephemerides, and from the
WGCCRE 2015 rotation model outside the range of the ephemerides.

See
* [Wikipedia - Libration](https://en.wikipedia.org/wiki/Libration)
* [Wikipedia - Moon](https://en.wikipedia.org/wiki/Moon)

### Examples

```
>> PlanetaryMoonData()
{Entity(PlanetaryMoon,Moon)}

>> PlanetaryMoonData("Moon", "ParentPlanet")
Entity(Planet,Earth)

>> PlanetaryMoonData("Moon", "Mass")
Quantity(7.34579*10^22,"Kilograms")

>> Round(QuantityMagnitude(PlanetaryMoonData("Moon", {"LibrationLongitude", DateObject({2026,1,7})})), 0.1)
6.9
```

### Related terms
[DwarfPlanetData](DwarfPlanetData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PlanetaryMoonData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/SolarSystemDataFunctions.java#L474)
