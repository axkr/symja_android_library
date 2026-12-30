## ParallelSum

```
ParallelSum(f, {i, imin, imax})
```

> gives the sum of `f` for `i` from `imin` to `imax`, as `Sum` does.

Symja evaluates it like `Sum`, one term after the other, and ignores the options of the parallel evaluation.

### Examples

```
>> ParallelSum(k^3, {k, 1, 10})
3025

>> ParallelSum(1/2^k, {k, 0, Infinity})
2
```

The sums of the factorials from `1!` to `n!`: [OEIS - A007489](https://oeis.org/A007489)

```
>> Table(ParallelSum(k!, {k, 1, n}), {n, 1, 10})
{1,3,9,33,153,873,5913,46233,409113,4037913}
```

### Related terms
[Sum](Sum.md), [ParallelProduct](ParallelProduct.md), [ParallelTable](ParallelTable.md), [ParallelMap](ParallelMap.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParallelSum](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L626)
