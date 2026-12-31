## ClassifierFunction

```
ClassifierFunction(...)
```

> is the classifier which `Classify` trains.

```
c(x)
```

> gives the class of `x` for a classifier `c`. A list of inputs gives the list of their classes.

```
c(x, "Probabilities")
```

> gives the probabilities of the classes.

See
* [Wikipedia - Statistical classification](https://en.wikipedia.org/wiki/Statistical_classification)

### Examples

```
>> c = Classify({1 -> "low", 2 -> "low", 8 -> "high", 9 -> "high"})
ClassifierFunction(<|Method->LogisticRegression,Classes->{high,low},ExampleNumber->4|>)

>> c(7.5)
high

>> c(3, "Probabilities")
<|high->0.000397962,low->0.999602|>
```

### Related terms
[Classify](Classify.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ClassifierFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ClassifierFunction.java#L23)
