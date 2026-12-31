## $MaxPrecision

```
$MaxPrecision
```

> gives the largest precision of arbitrary-precision numbers. The default is `Infinity`.

`Block` sets the bound for one evaluation. A larger precision asked for in `N` is reduced to the bound.

### Examples

```
>> $MaxPrecision
Infinity

>> Block({$MaxPrecision = 20}, N(Pi, 40))
N: Requested precision 40 is larger than $MaxPrecision. Using current $MaxPrecision of 20 instead. $MaxPrecision = Infinity specifies that any precision should be allowed.
3.1415926535897932385
```

### Related terms
[$MinPrecision]($MinPrecision.md), [$MaxExtraPrecision]($MaxExtraPrecision.md), `Precision`, [N](N.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of $MaxPrecision](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConstantDefinitions.java#L896)
