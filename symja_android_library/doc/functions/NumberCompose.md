## NumberCompose

```
NumberCompose({c1, c2, ...}, {u1, u2, ...})
```

> gives `c1*u1 + c2*u2 + ...`. The units must be nonincreasing positive numbers; the list of coefficients may be shorter than the list of units.

### Examples

```
>> NumberCompose({2, 1, 5}, {100, 10, 1})
215

>> NumberCompose({3, 4}, {60, 1/2, 1/4})
182
```

### Related terms
[NumberExpand](NumberExpand.md), `NumberDecompose`, [FromDigits](FromDigits.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NumberCompose](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L258)
