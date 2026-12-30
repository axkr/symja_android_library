## BlomqvistBeta

```
BlomqvistBeta(x, y)
```

> returns Blomqvist's beta, the medial correlation coefficient of `x` and `y`.

It is the sum of `Sign(x_i - Median(x))*Sign(y_i - Median(y))`, divided by the geometric mean of the numbers of values which differ from their median. Matrices are treated as by `GoodmanKruskalGamma`.

See
* [Wikipedia - Rank correlation](https://en.wikipedia.org/wiki/Rank_correlation)

### Examples

```
>> BlomqvistBeta({1, 2, 3, 4, 5, 6}, {2, 1, 6, 5, 4, 3})
1/3

>> BlomqvistBeta({1, 4, 4, 9}, {2, 3, 5, 7})
1/Sqrt(2)
```

### Related terms

[GoodmanKruskalGamma](GoodmanKruskalGamma.md), `SpearmanRho`, [HoeffdingD](HoeffdingD.md), [Median](Median.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BlomqvistBeta](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L319)
