## HoeffdingD

```
HoeffdingD(x, y)
```

> returns Hoeffding's dependence statistic `D` of at least 5 pairs of values, scaled to `1` for a monotone relation without ties.

Ties share their mean rank. Matrices are treated as by `GoodmanKruskalGamma`; the diagonal of the matrix of one matrix is `1`.

See
* [Wikipedia - Hoeffding independence test](https://en.wikipedia.org/wiki/Hoeffding%27s_independence_test)

### Examples

```
>> HoeffdingD({1, 2, 3, 4, 5}, {2, 3, 1, 5, 4})
0

>> HoeffdingD({1, 2, 2, 3, 4}, {2, 2, 3, 4, 5})
9/64
```

### Related terms

[GoodmanKruskalGamma](GoodmanKruskalGamma.md), [BlomqvistBeta](BlomqvistBeta.md), `SpearmanRho`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HoeffdingD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L366)
