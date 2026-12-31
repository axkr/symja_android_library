## QFactorial

```
QFactorial(n, q)
```

> gives the q-factorial `QPochhammer(q, q, n)/(1-q)^n` for a number `q`. A symbolic `q` stays unevaluated (except `n == 0`); `FunctionExpand` gives the `QPochhammer` form, which a numeric evaluation uses for non-integer `n` and `|q| < 1`.

See:
* [Wikipedia - q-analog](https://en.wikipedia.org/wiki/Q-analog)

### Examples

```
>> QFactorial(4, q)
QFactorial(4,q)

>> FunctionExpand(QFactorial(n, q))
QPochhammer(q,q)/((1-q)^n*QPochhammer(q^(1+n),q))

>> N(QFactorial(5/2, 1/3))
1.59425

>> QFactorial(4, 3)
2080
```

The q-factorials for `q = 2` and `n = 0, 1, 2, ...`: [OEIS - A005329](https://oeis.org/A005329)

```
>> Map(QFactorial(#, 2) &, Range(0, 8))
{1,1,3,21,315,9765,615195,78129765,19923090075}
```

### Related terms
[QBinomial](QBinomial.md), `QPochhammer`, [Factorial](Factorial.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of QFactorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L578)
