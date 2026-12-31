## Regularization

```
Regularization -> "method"
```

> is an option of `Sum`, which assigns a value to a divergent sum. The methods are `"Abel"` and `"Dirichlet"`; the default `None` doesn't regularize.

`Regularization` has no evaluation of its own. `"Abel"` is the limit of `Sum(f*z^k)` for `z` to `1` from below, `"Dirichlet"` the value of the continuation of `Sum(f*k^(-s))` at `s = 0`.

See
* [Wikipedia - Divergent series](https://en.wikipedia.org/wiki/Divergent_series)

### Examples

```
>> Sum((-1)^k, {k, 0, Infinity}, Regularization -> "Abel")
1/2

>> Sum((-1)^k*k, {k, 1, Infinity}, Regularization -> "Abel")
-1/4

>> Sum(k, {k, 1, Infinity}, Regularization -> "Dirichlet")
-1/12
```

### Related terms
[Sum](Sum.md), [VerifyConvergence](VerifyConvergence.md), [SumConvergence](SumConvergence.md)
