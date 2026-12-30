## Cashflow

```
Cashflow({c0, c1, ...})
Cashflow({c0, c1, ...}, q)
Cashflow({{t0, c0}, {t1, c1}, ...})
```

> represents the amounts `c0, c1, ...` paid at the times `0, 1, ...`, at the times `0, q, 2*q, ...`, or at the given times. `TimeValue(cf, i, t)` gives its value at the time `t` (default 0) at the interest rate `i`: `Sum(c_k*(1+i)^(t-t_k))`.

`Cashflow` has no evaluation of its own.

### Examples

```
>> TimeValue(Cashflow({-100,30,40,50}), 0.05)
8.04449

>> TimeValue(Cashflow({-100,30,40,50}), r, 3)
50+40*(1+r)+30*(1+r)^2-100*(1+r)^3
```

### Related terms
[TimeValue](TimeValue.md), [Annuity](Annuity.md)

### Github

* [Implementation of Cashflow](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FinancialFunctions.java)
