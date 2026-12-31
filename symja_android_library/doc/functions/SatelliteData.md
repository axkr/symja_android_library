## SatelliteData

```
SatelliteData({line1, line2}, property)
SatelliteData({line1, line2}, {property, date})
SatelliteData({line1, line2}, property, location, date)
```

> returns a property of the Earth satellite described by the NORAD two-line element set `{line1, line2}`. A three-line set `{name, line1, line2}` and `Entity("Satellite", {...})` are accepted as well. Without `property` an association of the orbital elements is returned.

```
SatelliteData("Properties")
```

> lists the properties.

Symja has no satellite catalogue, so the satellite is given by its element set, as published for
example by CelesTrak. The orbit is propagated with the SGP4/SDP4 model of
[Orekit](https://www.orekit.org/).

* the mean elements of the set: `"Name"`, `"NORADNumber"`, `"NSSDCID"`, `"Epoch"`,
  `"Inclination"`, `"Eccentricity"`, `"MeanMotion"`, `"MeanAnomaly"`, `"PeriapsisArgument"`,
  `"AscendingNodeLongitude"`, `"PeriapsisLongitude"`, `"SemimajorAxis"`, `"SemiminorAxis"`,
  `"ApoapsisDistance"` and `"PeriapsisDistance"` (from the Earth's centre)
* distances are in `"Miles"`, the speed in `"Miles"/"Hours"`, `"MeanMotion"` in
  `"Revolutions"/"Days"` and the period in `"Minutes"`; angles, the altitude above the horizon
  included, are in `"AngularDegrees"`
* at a date, now if none is given: `"Position"` (a `GeoPosition` with altitude),
  `"ElevationWGS84"`, `"Velocity"` and `"PeriodOsculating"`
* seen from `location`, or else from `$GeoLocation`: `"Altitude"` above the horizon, `"Azimuth"`
  and `"DistanceFromLocation"`

An unknown property gives `Missing("UnknownProperty", {"Satellite", property})`.

The same element set can be passed to `AstroPosition`, `AstroDistance`, `AstroAngularSeparation`
and `AstroSubpoint`. `GeoPosition(Entity("Satellite", {line1, line2}))` is the satellite's
position now, with its altitude. `AstroRiseSet` and `FindAstroEvent` do not accept satellites.

`SatelliteData` is implemented in the `matheclipse-astro` module and is not available in a
`matheclipse-core` only build.

See
* [Wikipedia - Two-line element set](https://en.wikipedia.org/wiki/Two-line_element_set)
* [Wikipedia - Simplified perturbations models](https://en.wikipedia.org/wiki/Simplified_perturbations_models)

### Examples

```
>> sat = {"1 99901U 26042A   26074.50000000  .00000000  00000-0  30000-4 0  9993", "2 99901  51.6000 100.0000 0005000  30.0000  45.0000 15.50000000 10002"};

>> SatelliteData(sat, "SemimajorAxis")
Quantity(4222.133,"Miles")

>> SatelliteData(sat, {"ElevationWGS84","Velocity"}, DateObject({2026,3,15,12,30,0}))
{Quantity(262.3949,"Miles"),Quantity(17127.84,"Miles"/"Hours")}

>> SatelliteData(sat, {"Altitude","Azimuth","DistanceFromLocation"}, GeoPosition({51.32, 9.49}), DateObject({2026,3,15,12,30,0}))
{Quantity(-44.54823,"AngularDegrees"),Quantity(259.1809,"AngularDegrees"),Quantity(5918.963,"Miles")}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SatelliteData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-astro/src/main/java/org/matheclipse/astro/builtin/SatelliteFunctions.java#L71)
