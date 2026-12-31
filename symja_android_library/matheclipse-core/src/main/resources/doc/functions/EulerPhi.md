## EulerPhi

```
EulerPhi(n)
```

> compute Euler's totient function.

See:
* [Wikipedia - Euler's totient function](http://en.wikipedia.org/wiki/Euler%27s_totient_function)
* [Fungrim - Totient function](http://fungrim.org/topic/Totient_function/)

### Examples

```
>> EulerPhi(10)
4
```

The values of Euler's totient function for `n = 1, 2, 3, ...`: [OEIS - A000010](https://oeis.org/A000010)

```
>> EulerPhi(Range(24))
{1,1,2,2,4,2,6,4,6,4,10,4,12,6,8,8,16,6,18,8,12,10,22,8}
```

The sums of the first `n` values: [OEIS - A002088](https://oeis.org/A002088)

```
>> Accumulate(EulerPhi(Range(20)))
{1,2,4,6,10,12,18,22,28,32,42,46,58,64,72,80,96,102,120,128}
```

The numbers which have no common factor with their totient; every group of such an order is cyclic: [OEIS - A003277](https://oeis.org/A003277)

```
>> Select(Range(60), GCD(#, EulerPhi(#)) == 1 &)
{1,2,3,5,7,11,13,15,17,19,23,29,31,33,35,37,41,43,47,51,53,59}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EulerPhi](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L2885) 
