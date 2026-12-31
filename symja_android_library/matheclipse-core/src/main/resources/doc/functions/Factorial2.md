## Factorial2

```
Factorial2(n)

n!!
```

> returns the double factorial number of the integer `n` as `n*(n-2)*(n-4)...`.
 
See
* [Wikipedia - Double Factorial](https://en.wikipedia.org/wiki/Factorial#Double_factorial)

### Examples

```
>> Factorial2(3)
3

>> Factorial2(9)
945

>> Factorial2(10)
3840
```

The double factorials for `n = 0, 1, 2, ...`: [OEIS - A006882](https://oeis.org/A006882)

```
>> Table(n!!, {n, 0, 16})
{1,1,2,3,8,15,48,105,384,945,3840,10395,46080,135135,645120,2027025,10321920}
```

The products of the odd numbers from `1` to `2*n - 1`: [OEIS - A001147](https://oeis.org/A001147)

```
>> Table((2*n - 1)!!, {n, 0, 11})
{1,1,3,15,105,945,10395,135135,2027025,34459425,654729075,13749310575}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Factorial2](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L3750) 
