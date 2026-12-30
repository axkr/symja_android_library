## ContourIntegrate

```
ContourIntegrate(f, Element(z, contour))

ContourIntegrate(f, z ∈ contour)
```

> computes the integral of `f` with respect to the complex variable `z` along the curve `contour` in the complex plane.

The points of the `contour` are given as `{x, y}`, which stand for `x+I*y`. The variable `z` is local to the call.

Functions which are analytic up to isolated singularities are integrated by the residue theorem. Rational functions are also integrated along open paths. Other functions, like `Abs(z)`, `Conjugate(z)` or a function whose branch cut meets the contour, are integrated over the parameters of the contour. An exact result is compared with a numerical integral where one can be computed. Input which contains inexact numbers, a call inside of `N` and the option `WorkingPrecision` give a numerical integral.

If no value is found, the call stays unevaluated.

See:
* [Wikipedia - Contour integration](https://en.wikipedia.org/wiki/Contour_integration)
* [Wikipedia - Residue theorem](https://en.wikipedia.org/wiki/Residue_theorem)

### Contours

| Contour | Direction |
| --- | --- |
| `Circle(c, r)`, `Circle(c, {rx, ry})` | counterclockwise |
| `Circle(c, r, {t1, t2})` - an arc | from the angle `t1` to the angle `t2` |
| `Disk(...)` - its boundary, for a sector `{t1, t2}` with `t1 < t2` and the two radii | counterclockwise |
| `Annulus(c, {r1, r2})`, `Annulus(c, {r1, r2}, {t1, t2})` - the boundary | outer circle counterclockwise, inner circle clockwise |
| `Rectangle(p1, p2)`, `Triangle({p1, p2, p3})`, `RegularPolygon(...)` - the boundary | counterclockwise |
| `Polygon({p1, p2, ...})`, `Polygon(outer -> holes)` - the boundary | outer counterclockwise, holes clockwise |
| `Line({p1, p2, ...})` | from the first point to the last one |
| `ParametricRegion({x(t), y(t)}, {{t, tmin, tmax}})` | increasing `t` |

An arc with `t2 < t1` runs clockwise, and an arc with the angles `{0, 4*Pi}` runs twice around the circle. An `Annulus` sector with `t2 < t1` runs the other way round. The corners of a symbolic `Rectangle` are taken as the lower and the upper one.

The boundary of a `Polygon` whose edges intersect runs counterclockwise around each part of its region; a polygon which winds around a part twice, like a pentagram, is not supported. Use `Line` to run along the edges in the order of the points. The holes of `Polygon(outer -> holes)` must lie inside the outer ring and apart from each other, and the rings of a list of rings must not meet or lie inside each other; otherwise the call stays unevaluated.

### Options

- `Assumptions` - conditions on the parameters, `$Assumptions` by default
- `GenerateConditions` - with `False` the condition that no singularity lies on the contour is left out
- `Direction` - with `"Clockwise"` a circle, an arc or the boundary of a region is run clockwise; `Automatic` by default. `Line`, `ParametricRegion` and arcs which run clockwise already are not changed. With other values the call stays unevaluated
- `PrincipalValue` - with `True` the Cauchy principal value at simple poles on the contour is computed, `False` by default
- `WorkingPrecision` - the number of digits of a numerical integral

### Examples

```
>> ContourIntegrate(1/z, Element(z, Circle()))
I*2*Pi

>> ContourIntegrate(1/(1+z^4), Element(z, Circle({0,1},1)))
Pi/Sqrt(2)

>> ContourIntegrate(Tan(z), Element(z, Circle({0,0},2)))
-I*4*Pi

>> ContourIntegrate(z*E^(1/z), Element(z, Circle()))
I*Pi
```

Open paths:

```
>> ContourIntegrate(1/z, Element(z, Line({{1,0},{0,1},{-1,0}})))
I*Pi

>> ContourIntegrate(1/z, Element(z, Line({{1,0},{0,-1},{-1,0}})))
-I*Pi
```

The other direction, and a polygon whose edges intersect:

```
>> ContourIntegrate(1/z, Element(z, Circle()), Direction->"Clockwise")
-I*2*Pi

>> ContourIntegrate(Conjugate(z), Element(z, Polygon({{0,0},{1,1},{1,0},{0,1}})))
I
```

A function which is not analytic:

```
>> ContourIntegrate(Conjugate(z), Element(z, Rectangle({0,0},{1,1})))
I*2
```

A pole on a closed contour gives `Undefined`, on an open one the integral stays unevaluated:

```
>> ContourIntegrate(1/(z-1), Element(z, Circle()))
Undefined

>> ContourIntegrate(1/z, Element(z, Line({{-1,0},{1,0}})))
ContourIntegrate(1/z,z∈Line({{-1,0},{1,0}}))

>> ContourIntegrate(1/(z-1), Element(z, Circle()), PrincipalValue->True)
I*Pi
```

Poles whose position depends on parameters:

```
>> ContourIntegrate(1/(z-a), Element(z, Circle()))
ConditionalExpression(Piecewise({{I*2*Pi,Abs(a)<1}},0),Abs(a)!=1)

>> ContourIntegrate(1/(z-a), Element(z, Circle()), Assumptions->a>1)
0
```

Conditions are found for full circles only; the formulas hold where the poles are distinct.

Branch cuts and roots of polynomials which have no expression in radicals:

```
>> ContourIntegrate(Sqrt(z-5), Element(z, Circle()))
I*32/3-I*8*Sqrt(6)

>> N(ContourIntegrate(z^4/(z^5-z-1), Element(z, Circle({0,0},2))))
I*6.28319
```

Numerical integration:

```
>> N(ContourIntegrate(1/(1+z^4), Element(z, Circle({0,1},1))))
2.22144
```

### Related terms
[Integrate](Integrate.md), [NIntegrate](NIntegrate.md), [NResidue](NResidue.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of ContourIntegrate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ContourIntegrate.java#L46)
