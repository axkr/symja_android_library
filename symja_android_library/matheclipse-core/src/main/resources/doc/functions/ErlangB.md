## ErlangB

```
ErlangB(c, a)
```

> returns the probability that all `c` servers of a loss system with the offered load `a` are busy.

It is `(a^c/c!)/Sum(a^k/k!, {k, 0, c})`. For a symbol it is a `Piecewise` expression with the incomplete gamma function.

See
* [Wikipedia - Erlang B](https://en.wikipedia.org/wiki/Erlang_(unit)#Erlang_B_formula)

### Examples

```
>> ErlangB(2, 3)
9/17

>> ErlangB(c, 5)
Piecewise({{5^c/(E^5*Gamma(1+c,5)),c∈Integers&&c>0}},Indeterminate)
```

### Related terms

[ErlangC](ErlangC.md), [Gamma](Gamma.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ErlangB](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L426)
