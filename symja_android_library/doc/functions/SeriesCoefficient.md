## SeriesCoefficient

```
SeriesCoefficient(expr, {x, x0, n})
```

> get the coefficient of `(x- x0)^n` at the point `x = x0`

See:
* [Wikipedia - Taylor series](https://en.wikipedia.org/wiki/Taylor_series)
* [Wikipedia - Big O notation](https://en.wikipedia.org/wiki/Big_O_notation)
* [Wikipedia - Formal power series](https://en.wikipedia.org/wiki/Formal_power_series)

### Examples

```
>> SeriesCoefficient(Sin(x),{x,f+g,n}) 
Piecewise({{Sin(f+g+1/2*n*Pi)/n!,n>=0}},0)
```

The coefficients of this generating function are the tribonacci numbers: [OEIS - A000073](https://oeis.org/A000073)

```
>> Table(SeriesCoefficient(1/(1 - x - x^2 - x^3), {x, 0, n}), {n, 0, 14})
{1,1,2,4,7,13,24,44,81,149,274,504,927,1705,3136}
```

### Related terms
[ComposeSeries](ComposeSeries.md), [InverseSeries](InverseSeries.md), [Series](Series.md), [SeriesData](SeriesData.md)






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SeriesCoefficient](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SeriesFunctions.java#L4836) 

* [Rule definitions of SeriesCoefficient](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rule_sets/SeriesCoefficientRules.m) 
