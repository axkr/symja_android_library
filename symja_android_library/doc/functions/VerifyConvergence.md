## VerifyConvergence

```
VerifyConvergence -> bool
```

> is an option of `Sum`, which says whether an infinite sum is checked for convergence. The default is `True`.

`VerifyConvergence` has no evaluation of its own. With `False` a divergent sum can give the value of its closed form.

See
* [Wikipedia - Convergent series](https://en.wikipedia.org/wiki/Convergent_series)

### Examples

```
>> Sum(1/3^k, {k, 0, Infinity}, VerifyConvergence -> True)
3/2

>> Sum(2^k, {k, 0, Infinity}, VerifyConvergence -> False)
-1
```

### Related terms
[Sum](Sum.md), [SumConvergence](SumConvergence.md), [Regularization](Regularization.md)
