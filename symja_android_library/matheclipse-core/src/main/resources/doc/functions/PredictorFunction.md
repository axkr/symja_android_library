## PredictorFunction

```
PredictorFunction(...)
```

> is the trained function which `Predict` gives. `p(x)` is the predicted value of the example `x` or the list of the values of a list of examples, and `p(x, "Distribution")` the normal distribution with the standard deviation of the errors of the training examples. The standard deviation of an exact fit is the rounding error of a machine number.

`Information(p, prop)` gives the properties `"ExampleNumber"`, `"FeatureNumber"`, `"Method"` and `"MethodOption"`.

### Examples

```
>> p = Predict({0 -> 1, 1 -> 4, 2 -> 5, 3 -> 8})
PredictorFunction(<|Method->LinearRegression,FeatureNumber->1,ExampleNumber->4|>)
```

```
>> p({0, 4})
{1.2,10.0}
```

```
>> p(4, "Distribution")
NormalDistribution(10.0,0.632456)
```

### Related terms

[Predict](Predict.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PredictorFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/PredictorFunction.java#L24)
