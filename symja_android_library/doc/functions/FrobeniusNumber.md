## FrobeniusNumber

```
FrobeniusNumber({a1, ... ,aN})
```

> returns the Frobenius number of the nonnegative integers `{a1, ... ,aN}`

The Frobenius problem, also known as the postage-stamp problem or the money-changing problem, is an integer programming problem that seeks nonnegative integer solutions to `x1*a1 + ... + xN*aN = M` where `ai` and `M` are positive integers.
In particular, the Frobenius number `FrobeniusNumber({a1, ... ,aN})`, is the largest `M` so that this equation fails to have a solution.

See: 
* [Wikipedia - Coin problem](https://en.wikipedia.org/wiki/Coin_problem)

### Examples

```
>> FrobeniusNumber({1000, 1476, 3764, 4864, 4871, 7773})
47350

>> FrobeniusNumber({4,6,8})
Infinity
```

The largest amount which can't be paid with coins of the values `n` and `n + 1`, for `n` from `2`: [OEIS - A028387](https://oeis.org/A028387)

```
>> Table(FrobeniusNumber({n, n + 1}), {n, 2, 16})
{1,5,11,19,29,41,55,71,89,109,131,155,181,209,239}
```

### Related terms 
[FrobeniusSolve](FrobeniusSolve.md), [IntegerPartitions](IntegerPartitions.md) 






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FrobeniusNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L4487) 
