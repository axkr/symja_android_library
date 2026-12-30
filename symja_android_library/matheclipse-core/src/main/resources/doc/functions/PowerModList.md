## PowerModList

```
PowerModList(a, s/r, m)
```

> gives the sorted list of all integers `0 <= x < m` with `x^r == a^s (mod m)`.

### Examples

```
>> PowerModList(4, 1/2, 15)
{2,7,8,13}

>> PowerModList(8, 1/3, 1001)
{2,57,123,200,288,431,695,772,981}

>> PowerModList(3, 1/2, 7)
{}
```

The number of solutions of `x^2 == 1` modulo `n` for `n = 2, 3, 4, ...`: [OEIS - A060594](https://oeis.org/A060594)

```
>> Table(Length(PowerModList(1, 1/2, n)), {n, 2, 24})
{1,2,2,2,2,2,4,2,2,2,4,2,2,4,4,2,2,2,4,4,2,2,8}
```

### Related terms
[PowerMod](PowerMod.md), [MultiplicativeOrder](MultiplicativeOrder.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PowerModList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L518)
