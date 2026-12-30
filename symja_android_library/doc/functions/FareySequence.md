## FareySequence

```
FareySequence(n)
```

> gives the fractions from `0` to `1` with denominators up to `n`, in increasing order.

```
FareySequence(n, k)
```

> gives the `k`-th of them.

### Examples

```
>> FareySequence(5)
{0,1/5,1/4,1/3,2/5,1/2,3/5,2/3,3/4,4/5,1}

>> FareySequence(6, 4)
1/4
```

The number of fractions in the Farey sequence of order `n`: [OEIS - A005728](https://oeis.org/A005728)

```
>> Table(Length(FareySequence(n)), {n, 1, 12})
{2,3,5,7,11,13,19,23,29,33,43,47}
```

### Related terms 
[Rational](Rational.md), [ContinuedFraction](ContinuedFraction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FareySequence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L167)
