## NormalizedSquaredEuclideanDistance

```
NormalizedSquaredEuclideanDistance(u, v)
```

> gives `Norm((u-Mean(u)) - (v-Mean(v)))^2 / (2*(Norm(u-Mean(u))^2 + Norm(v-Mean(v))^2))`.

### Examples

```
>> NormalizedSquaredEuclideanDistance({1, 2, 3}, {3, 2, 1})
1

>> NormalizedSquaredEuclideanDistance({1, 4, 2, 7}, {2, 1, 5, 3})
131/238

>> NormalizedSquaredEuclideanDistance({2, 5}, {4, 10})
1/10
```

### Related terms 
[SquaredEuclideanDistance](SquaredEuclideanDistance.md), [EuclideanDistance](EuclideanDistance.md), [CorrelationDistance](CorrelationDistance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NormalizedSquaredEuclideanDistance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L849)
