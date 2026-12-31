## FindMaxValue

```
FindMaxValue(f, {x, x0})
```

> gives the value of the local maximum of `f` which `FindMaximum` finds starting at `x0`.

### Examples

```
>> FindMaxValue(-(x - 2)^2 + 3, {x, 1})
3.0
```

### Related terms 
[FindMaximum](FindMaximum.md), `FindMinValue`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindMaxValue](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MinMaxFunctions.java#L4202)
