## Predict

```
Predict({x1 -> y1, x2 -> y2, ...})
```

> gives a `PredictorFunction` which is trained with the values `y1, y2, ...` of the examples `x1, x2, ...`, numbers or vectors of numbers.

```
Predict(data, x)
```

> gives the predicted value of `x`, or the list of the values of a list of examples.

```
Predict(data, x, prop)
```

> gives the property `"Decision"` or `"Distribution"`.

The other forms of the data are `{x1, x2, ...} -> {y1, y2, ...}` and `matrix -> n` for the values in the column `n`.

The option `Method` is `"LinearRegression"` or `"NearestNeighbors"`, also as `{"NearestNeighbors", "NeighborsNumber" -> k}`. By default it is the linear regression if the examples determine it, otherwise the nearest neighbors.

See
* [Wikipedia - Linear regression](https://en.wikipedia.org/wiki/Linear_regression)
* [Wikipedia - k-nearest neighbors algorithm](https://en.wikipedia.org/wiki/K-nearest_neighbors_algorithm)

### Examples

```
>> Predict({2 -> 7, 3 -> 10, 5 -> 16}, 10)
31.0
```

```
>> Predict({1 -> 10, 2 -> 20, 3 -> 60, 9 -> 5}, 2.2, Method -> "NearestNeighbors")
30.0
```

### Related terms

[PredictorFunction](PredictorFunction.md), [LinearModelFit](LinearModelFit.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Predict](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Predict.java#L32)
