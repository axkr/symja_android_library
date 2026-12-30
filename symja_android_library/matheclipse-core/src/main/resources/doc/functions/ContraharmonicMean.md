## ContraharmonicMean

```
ContraharmonicMean(data, p)
```

> returns the contraharmonic (Lehmer) mean `Total(data^p)/Total(data^(p-1))`, with `p = 2` by default.

`p = 1` is the arithmetic and `p = 0` the harmonic mean. A matrix is reduced column by column.

See
* [Wikipedia - Contraharmonic mean](https://en.wikipedia.org/wiki/Contraharmonic_mean)

### Examples

```
>> ContraharmonicMean({3, 6, 9})
7

>> ContraharmonicMean({u, v}, 3)
(u^3+v^3)/(u^2+v^2)
```

### Related terms

[Mean](Mean.md), [HarmonicMean](HarmonicMean.md), [GeometricMean](GeometricMean.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ContraharmonicMean](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L139)
