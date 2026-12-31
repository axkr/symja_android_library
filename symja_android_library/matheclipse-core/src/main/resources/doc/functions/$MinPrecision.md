## $MinPrecision

```
$MinPrecision
```

> gives the smallest precision of arbitrary-precision numbers. The default is `0`.

`Block` sets the bound for one evaluation.

### Examples

```
>> $MinPrecision
0

>> Block({$MinPrecision = 30}, $MinPrecision)
30
```

### Related terms
[$MaxPrecision]($MaxPrecision.md), [$MaxExtraPrecision]($MaxExtraPrecision.md), `Precision`, [N](N.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $MinPrecision](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L896)
