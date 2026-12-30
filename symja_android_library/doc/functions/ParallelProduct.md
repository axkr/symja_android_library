## ParallelProduct

```
ParallelProduct(f, {i, imin, imax})
```

> gives the product of `f` for `i` from `imin` to `imax`, as `Product` does.

Symja evaluates it like `Product`, one factor after the other, and ignores the options of the parallel evaluation.

### Examples

```
>> ParallelProduct(k^2, {k, 1, 5})
14400

>> ParallelProduct(1 - 1/k^2, {k, 2, 10})
11/20
```

The products of the first `n` odd numbers: [OEIS - A001147](https://oeis.org/A001147)

```
>> Table(ParallelProduct(2*k - 1, {k, 1, n}), {n, 1, 9})
{1,3,15,105,945,10395,135135,2027025,34459425}
```

### Related terms
[Product](Product.md), [ParallelSum](ParallelSum.md), [ParallelTable](ParallelTable.md), [ParallelMap](ParallelMap.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParallelProduct](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L626)
