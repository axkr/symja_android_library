## AlternatingFactorial

```
AlternatingFactorial(n)
```

> gives `n! - (n-1)! + (n-2)! - ... ± 1!`. For a negative integer `n` it gives `ComplexInfinity`.

### Examples

```
>> AlternatingFactorial(6)
619

>> AlternatingFactorial({0, 1, 2, 3})
{0,1,1,5}

>> AlternatingFactorial(-2)
ComplexInfinity
```

The alternating factorials for `n = 0, 1, 2, ...`: [OEIS - A005165](https://oeis.org/A005165)

```
>> Table(AlternatingFactorial(n), {n, 0, 11})
{0,1,1,5,19,101,619,4421,35899,326981,3301819,36614981}
```

### Related terms 
[Factorial](Factorial.md), [Subfactorial](Subfactorial.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AlternatingFactorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L53)
