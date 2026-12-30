## GoodmanKruskalGamma

```
GoodmanKruskalGamma(x, y)
```

> returns Goodman and Kruskal's gamma `(c - d)/(c + d)` of the numbers `c` of concordant and `d` of discordant pairs.

Pairs with a tie are left out; without other pairs the result is `Indeterminate`. `GoodmanKruskalGamma(m)` gives the matrix of the columns of `m`, `GoodmanKruskalGamma(m1, m2)` of the columns of `m1` and `m2`.

See
* [Wikipedia - Goodman and Kruskal gamma](https://en.wikipedia.org/wiki/Goodman_and_Kruskal%27s_gamma)

### Examples

```
>> GoodmanKruskalGamma({1, 2, 3, 4, 5}, {1, 3, 2, 5, 4})
3/5

>> GoodmanKruskalGamma({{1, 3}, {2, 1}, {3, 2}})
{{1,-1/3},{-1/3,1}}
```

### Related terms

`KendallTau`, `SpearmanRho`, [BlomqvistBeta](BlomqvistBeta.md), [HoeffdingD](HoeffdingD.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GoodmanKruskalGamma](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L285)
