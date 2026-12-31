## Hyperfactorial

```
Hyperfactorial(n)
```

> returns the hyper factorial number of the integer `n`. The hyperfactorial of a positive integer n is the product of the numbers of the form `x^x` from `1^1` to `n^n`.

See 
* [Wikipedia - Hyperfactorial](https://en.wikipedia.org/wiki/Hyperfactorial)

### Examples

```
>> Hyperfactorial(-7) 
-4031078400000
```

The hyperfactorials for `n = 0, 1, 2, ...`: [OEIS - A002109](https://oeis.org/A002109)

```
>> Table(Hyperfactorial(n), {n, 0, 7})
{1,1,4,108,27648,86400000,4031078400000,3319766398771200000}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Hyperfactorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L4786) 
