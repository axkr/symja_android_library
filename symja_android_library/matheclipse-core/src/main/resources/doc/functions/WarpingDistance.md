## WarpingDistance

```
WarpingDistance(s1, s2)
```

> returns the dynamic time warping distance of two sequences of numbers, Booleans or vectors.

It is the smallest sum of the Euclidean distances of matched elements over the monotone matchings which match the ends. `WarpingDistance(s1, s2, r)` keeps the matching within `r` positions of the diagonal. The option `DistanceFunction` replaces the distance.

See
* [Wikipedia - Dynamic time warping](https://en.wikipedia.org/wiki/Dynamic_time_warping)

### Examples

```
>> WarpingDistance({2, 5, 9}, {2, 2, 6, 9})
1.0

>> WarpingDistance({1, 2, 9}, {1, 9, 9}, 0)
7.0
```

### Related terms

[WarpingCorrespondence](WarpingCorrespondence.md), [EditDistance](EditDistance.md), [EuclideanDistance](EuclideanDistance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WarpingDistance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WarpingFunctions.java#L29)
