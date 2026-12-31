## RegionConvert

```
RegionConvert(reg, "Implicit")
```

> gives the region `reg` as an `ImplicitRegion` in the formal variables `x, y, z`.

```
RegionConvert(reg, "Discretized")
```

> gives `DiscretizeRegion(reg)`.

The condition is `RegionMember(reg, {x, y, ...})`; bounds are written as chained inequalities and the denominators of polynomial conditions with rational coefficients are cleared.

### Examples

```
>> RegionConvert(Rectangle({-1,0},{2,4}), "Implicit")
ImplicitRegion(-1<=x<=2&&0<=y<=4,{x,y})

>> RegionConvert(Disk({0,0},{3,2}), "Implicit")
ImplicitRegion(4*x^2+9*y^2<=36,{x,y})

>> RegionConvert(Ball({0,1,0},3), "Implicit")
ImplicitRegion(x^2+(1-y)^2+z^2<=9,{x,y,z})

>> RegionConvert(Parallelogram({0,0},{{2,0},{1,1}}), "Implicit")
ImplicitRegion(0<=x-y<=2&&0<=y<=1,{x,y})

>> RegionConvert(Hyperplane({1,2}, 3), "Implicit")
ImplicitRegion(x+2*y==3,{x,y})
```

### Related terms 
`ImplicitRegion`, [RegionMember](RegionMember.md), `DiscretizeRegion`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RegionConvert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1490)
