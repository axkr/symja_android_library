## Hyperplane

```
Hyperplane(n, c)
```

> represents the hyperplane of the points `x` with `n . x == c`.

```
Hyperplane(n, p)
```

> represents the hyperplane with the normal `n` through the point `p`.

```
Hyperplane(n)
```

> is `Hyperplane(n, 0)`, the hyperplane with the normal `n` through the origin.

The region functions treat a hyperplane in the plane as an `InfiniteLine`, in space as an `InfinitePlane` and in more dimensions as an `ImplicitRegion`.

### Examples

```
>> Hyperplane({1,1})
Hyperplane({1,1},0)

>> RegionMember(Hyperplane({2,-1}, 3), {2,1})
True

>> RegionMember(Hyperplane({1,2,2}, 3), {1,1,0})
True

>> RegionDistance(Hyperplane({3,4}, 10), {0,0})
2

>> RegionDimension(Hyperplane({1,2,2}, {1,0,0}))
2

>> RegionMember(Hyperplane({1,1,1,1}, 2), {1,1,0,0})
True
```

### Related terms 
`HalfSpace`, `InfiniteLine`, `InfinitePlane`, [PerpendicularBisector](PerpendicularBisector.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Hyperplane](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L908)
