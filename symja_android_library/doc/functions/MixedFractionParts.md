## MixedFractionParts

```
MixedFractionParts(x)
```

> gives `{IntegerPart(x), FractionalPart(x)}`.

### Examples

```
>> MixedFractionParts(17/5)
{3,2/5}

>> MixedFractionParts(-7/3)
{-2,-1/3}
```

### Related terms 
[IntegerPart](IntegerPart.md), [FractionalPart](FractionalPart.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MixedFractionParts](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L261)
