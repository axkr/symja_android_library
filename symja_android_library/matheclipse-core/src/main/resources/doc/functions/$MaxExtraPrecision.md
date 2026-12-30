## $MaxExtraPrecision

```
$MaxExtraPrecision
```

> gives the number of extra digits of precision which may be used in internal computations. The default is `50.0`.

A numerical evaluation starts with the precision asked for. If digits cancel, Symja repeats it with more digits, up to this limit. `Block` changes the limit for one evaluation.

### Examples

```
>> $MaxExtraPrecision
50.0

>> Block({$MaxExtraPrecision = 100}, $MaxExtraPrecision)
100
```

### Related terms
[$MaxPrecision]($MaxPrecision.md), [$MinPrecision]($MinPrecision.md), [N](N.md), `Precision`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $MaxExtraPrecision](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L867)
