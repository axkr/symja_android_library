## DivisorSigma

```
DivisorSigma(k, n)
```

>  returns the sum of the `k`-th powers of the divisors of `n`.

See:  
* [Wikipedia - Divisor function](https://en.wikipedia.org/wiki/Divisor_function)

## Examples

```
>> DivisorSigma(0,12)
6

>> DivisorSigma(1,12)
28
```

The number of divisors of `n = 1, 2, 3, ...`: [OEIS - A000005](https://oeis.org/A000005)

```
>> DivisorSigma(0, Range(24))
{1,2,2,3,2,4,2,4,3,4,2,6,2,4,4,5,2,6,2,6,4,4,2,8}
```

The sum of the divisors of `n = 1, 2, 3, ...`: [OEIS - A000203](https://oeis.org/A000203)

```
>> DivisorSigma(1, Range(20))
{1,3,4,7,6,12,8,15,13,18,12,28,14,24,24,31,18,39,20,42}
```

The abundant numbers are smaller than the sum of their proper divisors: [OEIS - A005101](https://oeis.org/A005101)

```
>> Select(Range(100), DivisorSigma(1, #) > 2*# &)
{12,18,20,24,30,36,40,42,48,54,56,60,66,70,72,78,80,84,88,90,96,100}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DivisorSigma](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L2530) 
