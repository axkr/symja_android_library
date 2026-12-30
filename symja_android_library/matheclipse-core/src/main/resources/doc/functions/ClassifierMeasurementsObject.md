## ClassifierMeasurementsObject

```
ClassifierMeasurementsObject(...)
```

> is the result of `ClassifierMeasurements(classifier, test)`. Applied to a property name, `m("Accuracy")`, or a list of them, it gives those measurements; see [ClassifierMeasurements](ClassifierMeasurements.md) for the properties.

In the notebook interface the object is shown as a panel:

* the classifier method and the number of test examples
* the accuracy and the accuracy baseline in percent, with their standard errors `Sqrt(p (1-p) / (n-1))`
* the geometric mean of the probabilities of the actual classes and the mean cross entropy `h`, with standard errors: `e`, the standard deviation of the `-Log(p)` values over `Sqrt(n)`, for `h`, and `Exp(-h) Sinh(e)` for the geometric mean
* the time of a single evaluation and the speed of classifying the whole test set, in examples per second, millisecond or microsecond
* the confusion matrix picture, `m("ConfusionMatrixPlot")`. A cell without examples is white; a cell with `c` examples lies at `(c/cmax + r/d)/2` on a scale from pale yellow over gold to orange, where `cmax` is the largest count, `r` the rank of `c` among the `d` distinct positive counts

As text it prints its method and its number of test examples.

`ClassifierMeasurementsObject` has no evaluation of its own.

### Examples

```
>> c = Classify({-4, -3, -2, 20, 21, 22} -> {u, u, u, v, v, v}); m = ClassifierMeasurements(c, {-5 -> u, 0 -> v, 19 -> v, 30 -> u, 25 -> v})
ClassifierMeasurementsObject(<|Method->LogisticRegression,ExampleNumber->5|>)

>> {Length(m("Probabilities")), m("AccuracyBaseline")}
{5,0.6}
```

### Related terms
[ClassifierMeasurements](ClassifierMeasurements.md)

### Github

* [Implementation of ClassifierMeasurementsObject](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/expression/data/ClassifierMeasurementsObjectExpr.java)
