## PerpendicularBisector

```
PerpendicularBisector({p, q})
```

> is the perpendicular bisector of a segment as an `InfiniteLine`: the line in the plane which crosses the segment from `p` to `q` in its middle and at a right angle.

The result is the `InfiniteLine` through the midpoint whose direction is `q - p` turned clockwise by a right angle. Segments in other dimensions and a segment of length 0 stay unevaluated.

### Examples

```
>> PerpendicularBisector({{1,1},{5,3}})
InfiniteLine({3,2},{2,-4})

>> PerpendicularBisector(Line({{-2,0},{0,4}}))
InfiniteLine({-1,2},{4,-2})

>> PerpendicularBisector({{0,0,0},{2,4,6}})
PerpendicularBisector({{0,0,0},{2,4,6}})
```

### Related terms 
[Midpoint](Midpoint.md), [Hyperplane](Hyperplane.md), `InfiniteLine`, [TriangleConstruct](TriangleConstruct.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PerpendicularBisector](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1005)
