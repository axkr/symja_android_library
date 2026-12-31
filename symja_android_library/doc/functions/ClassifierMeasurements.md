## ClassifierMeasurements

```
ClassifierMeasurements(classifier, test)
```

> measures the `classifier` returned by `Classify` on the test set `test`, given in one of the forms of the training data of `Classify`, and returns a `ClassifierMeasurementsObject`.

```
ClassifierMeasurements(classifier, test, prop)
```

> gives the property `prop`, or a list of properties, of the measurements directly.

The properties are:

* `"Accuracy"` - the fraction of correctly classified test examples, `"Error"` the fraction of misclassified ones
* `"AccuracyBaseline"` - the accuracy of always deciding the most common test class
* `"ConfusionMatrix"` - the counts of test examples per actual class (row) and decided class (column); a last column counts the undecided examples
* `"ConfusionMatrixPlot"` - the confusion matrix as a picture, each cell shaded by its count from white (none) over gold to orange (the largest count), with the class counts at the right and the decision counts below
* `"Recall"` - per actual class the fraction classified correctly
* `"GeometricMeanProbability"` - the geometric mean of the probabilities the classifier gives the actual classes
* `"MeanCrossEntropy"` - the mean of `-Log(p)` over those probabilities
* `"Probabilities"` - those probabilities, one per test example
* `"EvaluationTime"` - the seconds one classification `classifier(x)` takes, `"BatchEvaluationTime"` the seconds per example of classifying the whole test set
* `"Examples"` - the test set as a list of rules `example -> class`
* `"ClassifierFunction"`, `"Properties"`

An unknown property prints a message and leaves the call unevaluated.

In the notebook interface a `ClassifierMeasurementsObject` result is shown as a panel of the main measurements, with standard errors, and the confusion matrix picture.

### Examples

```
>> c = Classify({-4, -3, -2, 20, 21, 22} -> {u, u, u, v, v, v}); m = ClassifierMeasurements(c, {-5 -> u, 0 -> v, 19 -> v, 30 -> u, 25 -> v}); {m("Accuracy"), m("ConfusionMatrix")}
{0.6,{{1,1,0},{1,2,0}}}

>> ClassifierMeasurements(c, {-1, 15} -> {v, v}, "Accuracy")
0.5
```

### Related terms
[ClassifierMeasurementsObject](ClassifierMeasurementsObject.md), [FindClusters](FindClusters.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ClassifierMeasurements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ClassifierMeasurements.java#L30)
