## RegionDisjoint

```
RegionDisjoint(reg1, reg2, ...)
```

> gives `True` if no two of the regions have a common point, and `False` otherwise.

```
RegionDisjoint(reg)
```

> gives `True`.

Solid disks, balls and boxes are compared directly, a point by `RegionMember`, other regions by `RegionIntersection`. Regions that only touch are not disjoint.

### Examples

```
>> RegionDisjoint(Disk({0,0},1), Disk({5,0},2))
True

>> RegionDisjoint(Disk({0,0},2), Disk({3,0},1))
False

>> RegionDisjoint(Ball({0,0,0},1), Ball({0,0,3},1), Ball({4,0,0},1))
True

>> RegionDisjoint(Rectangle({0,0},{1,1}), Rectangle({1,1},{2,2}))
False

>> RegionDisjoint(Disk({0,0},1), Rectangle({1,1},{2,2}))
True

>> RegionDisjoint(Disk())
True
```

### Related terms 
`RegionIntersection`, [RegionMember](RegionMember.md), `RegionWithin`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RegionDisjoint](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1652)
