## Midpoint

```
Midpoint({p, q})
```

> gives the point halfway between `p` and `q`.

```
Midpoint(Line({p, q}))
```

> gives the midpoint of the line segment.

### Examples

```
>> Midpoint({{2,5},{8,-1}})
{5,2}

>> Midpoint(Line({{1,0,3},{4,2,-1}}))
{5/2,1,1}

>> Midpoint({{a,b},{c,d}})
{1/2*(a+c),1/2*(b+d)}
```

### Related terms 
[PerpendicularBisector](PerpendicularBisector.md), [RegionCentroid](RegionCentroid.md), [Mean](Mean.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Midpoint](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L983)
