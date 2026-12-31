## PartitionsQ

```
PartitionsQ(n)
```
> counts the ways to write `n` as a sum of different positive integers. The order of the summands does not matter.

`PartitionsP` and `PartitionsQ` use Euler's pentagonal number recurrences; `n` may be up to `200000`.

See
* [Wikipedia - Partition (number theory)](https://en.wikipedia.org/wiki/Partition_(number_theory))

### Examples

```
>> PartitionsQ(50)
3658

>> PartitionsQ(6)
4

```

The number of ways to write `n` as a sum of different positive integers: [OEIS - A000009](https://oeis.org/A000009)

```
>> Table(PartitionsQ(n), {n, 0, 28})
{1,1,1,2,2,3,4,5,6,8,10,12,15,18,22,27,32,38,46,54,64,76,89,104,122,142,165,192,
222}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PartitionsQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6555) 
