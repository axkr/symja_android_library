## ErlangC

```
ErlangC(c, a)
```

> returns the probability that a customer of a queue with `c` servers and the offered load `a` has to wait.

It is `1` for `a >= c`. For a symbolic `c` or `a` it is a `Piecewise` expression with `1/(1 + (c-a)*E^a*Gamma(c, a)/a^c)` below `c`.

See
* [Wikipedia - Erlang C](https://en.wikipedia.org/wiki/Erlang_(unit)#Erlang_C_formula)

### Examples

```
>> ErlangC(2, 1)
1/3

>> ErlangC(4, 3)
27/53
```

### Related terms

[ErlangB](ErlangB.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ErlangC](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DescriptiveStatisticsFunctions.java#L426)
