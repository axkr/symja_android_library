## ConicHullRegion

```
ConicHullRegion({p}, {v1, v2, ...})
```

> represents the cone of the points `p + t1*v1 + t2*v2 + ...` with nonnegative `ti`.

```
ConicHullRegion({p1, p2, ...})
```

> represents the affine hull of the points `pi`.

With one generator the cone is a `HalfLine`; with as many independent generators as dimensions the region functions use the `ImplicitRegion` of the nonnegative coefficients. The affine hull is a point, an `InfiniteLine`, an `InfinitePlane` or, if the points span the space, `FullRegion(n)`, which is the value of `ConicHullRegion({p1, p2, ...})` then.

### Examples

```
>> RegionMember(ConicHullRegion({{0,0}},{{1,0},{1,1}}), {3,1})
True

>> RegionMember(ConicHullRegion({{0,0}},{{1,0},{1,1}}), {1,2})
False

>> ConicHullRegion({{0,0},{2,1},{1,3}})
FullRegion(2)

>> RegionMember(ConicHullRegion({{0,0},{1,1}}), {3,3})
True

>> RegionDimension(ConicHullRegion({{0,0,0}},{{1,0,0},{0,1,0},{0,0,1}}))
3
```

### Related terms 
`HalfLine`, `ImplicitRegion`, [RegionMember](RegionMember.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConicHullRegion](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L928)
