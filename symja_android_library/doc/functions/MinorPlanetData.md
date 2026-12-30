## MinorPlanetData

```
MinorPlanetData()
```

> gives the list of known minor planets as `Entity("MinorPlanet", name)` objects.

```
MinorPlanetData("name")
```

> gives the entity standing for the minor planet `name`.

```
MinorPlanetData("name", "property")
```

> gives the value of the property for the minor planet `name`.

```
MinorPlanetData("Properties")
```

> gives the list of supported properties: `"Eccentricity"`, `"OrbitPeriod"` and `"SemimajorAxis"`.

Minor planets are a separate entity type from the planets of `PlanetData`, so `EntityList("Planet")` doesn't list them. Only Ceres is known at the moment.

See
* [Wikipedia - Minor planet](https://en.wikipedia.org/wiki/Minor_planet)
* [Wikipedia - Ceres (dwarf planet)](https://en.wikipedia.org/wiki/Ceres_(dwarf_planet))

### Examples

```
>> MinorPlanetData()
{Entity("MinorPlanet","Ceres")}

>> MinorPlanetData("Ceres", "SemimajorAxis")
Quantity(2.76662,"AstronomicalUnit")

>> MinorPlanetData("Ceres", "Eccentricity")
0.0791839

>> Entity("MinorPlanet", "Ceres")["OrbitPeriod"]
Quantity(4.60185,"JulianYears")

>> EntityValue(Entity("MinorPlanet", "Ceres"), "SemimajorAxis")
Quantity(2.76662,"AstronomicalUnit")
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MinorPlanetData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/SolarSystemDataFunctions.java#L367)
