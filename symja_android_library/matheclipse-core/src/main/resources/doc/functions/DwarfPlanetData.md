## DwarfPlanetData

```
DwarfPlanetData()
```

> returns the list of known dwarf planets as `Entity("DwarfPlanet", name)` - currently Ceres and Pluto.

```
DwarfPlanetData("Properties")
```

> returns the list of supported properties, the same as for `PlanetData`.

```
DwarfPlanetData(dwarfplanet, property)
```

> returns the `property` of the `dwarfplanet`.

```
DwarfPlanetData(dwarfplanet, {property, date})
```

> returns the `property` of the `dwarfplanet` at the `date`, for properties which change with time.

Pluto's positions come from the JPL DE440 ephemerides, its radius and rotation from the WGCCRE 2015 report. 
Its mass is `Missing("NotAvailable")`, because the ephemerides only carry the gravitational parameter of Pluto and Charon together.
Ceres answers its orbital elements; its other properties are `Missing("NotAvailable")`.

See
* [Wikipedia - Dwarf planet](https://en.wikipedia.org/wiki/Dwarf_planet)

### Examples

```
>> DwarfPlanetData()
{Entity(DwarfPlanet,Ceres),Entity(DwarfPlanet,Pluto)}

>> DwarfPlanetData("Pluto", "SemimajorAxis")
Quantity(39.48212,"AstronomicalUnit")

>> DwarfPlanetData("Pluto", {"Obliquity", DateObject({2026,12,9})})
Quantity(119.611,"AngularDegrees")
```

### Related terms
[MinorPlanetData](MinorPlanetData.md), [PlanetaryMoonData](PlanetaryMoonData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DwarfPlanetData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/SolarSystemDataFunctions.java#L417)
