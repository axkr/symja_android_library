## Classify

```
Classify({x1 -> c1, x2 -> c2, ...})
```

> trains a `ClassifierFunction` on the examples `xi` with the classes `ci`.

```
Classify({x1, x2, ...} -> {c1, c2, ...})
```

> takes the examples and the classes as two lists.

```
Classify(data, x)
```

> classifies `x` with a classifier trained on `data`.

```
Classify(data, x, prop)
```

> gives the property `prop` of the classification of `x`.

An example is a number, a string, a symbol or a vector of them, and the data must have at least two classes. The option `Method` is `Automatic`, `"LogisticRegression"`, `"Markov"` or `"NearestNeighbors"`; `Automatic` takes `"Markov"` for strings and `"LogisticRegression"` otherwise.

See
* [Wikipedia - Statistical classification](https://en.wikipedia.org/wiki/Statistical_classification)
* [Wikipedia - Logistic regression](https://en.wikipedia.org/wiki/Logistic_regression)

### Examples

```
>> c = Classify({1 -> "low", 2 -> "low", 8 -> "high", 9 -> "high"})
ClassifierFunction(<|Method->LogisticRegression,Classes->{high,low},ExampleNumber->4|>)

>> c(3)
low

>> c({0, 10})
{low,high}

>> c(3, "Probabilities")
<|high->0.000397962,low->0.999602|>

>> Classify({1 -> "low", 2 -> "low", 8 -> "high", 9 -> "high"}, 3, Method -> "NearestNeighbors")
low
```

### Related terms
[ClassifierFunction](ClassifierFunction.md), [FindClusters](FindClusters.md), [Nearest](Nearest.md), [ClusterClassify](ClusterClassify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Classify](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Classify.java#L43)
