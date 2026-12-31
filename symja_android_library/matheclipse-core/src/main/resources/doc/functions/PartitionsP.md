## PartitionsP

```
PartitionsP(n)
```

> gives the number of unrestricted partitions of the integer `n`.


See
* [Wikipedia - Partition (number theory)](https://en.wikipedia.org/wiki/Partition_(number_theory))
* [Fungrim - Partition function](http://fungrim.org/topic/Partition_function/)

### Examples

```
>> PartitionsP(50)
204226

>> PartitionsP(6)
11

>> IntegerPartitions(6)
{{6},{5,1},{4,2},{4,1,1},{3,3},{3,2,1},{3,1,1,1},{2,2,2},{2,2,1,1},{2,1,1,1,1},{1,1,1,1,1,1}}
```

The number of ways to write `n` as a sum of positive integers: [OEIS - A000041](https://oeis.org/A000041)

```
>> Table(PartitionsP(n), {n, 0, 24})
{1,1,2,3,5,7,11,15,22,30,42,56,77,101,135,176,231,297,385,490,627,792,1002,1255,
1575}
```

The numbers `n` for which the number of partitions is prime: [OEIS - A046063](https://oeis.org/A046063)

```
>> Select(Range(200), PrimeQ(PartitionsP(#)) &)
{2,3,4,5,6,13,36,77,132,157,168,186,188}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PartitionsP](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6468) 
