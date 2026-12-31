## StringPartition

```
StringPartition(s, n)
```

> gives the substrings of `s` of length `n`.

```
StringPartition(s, n, d)
```

> gives the substrings of length `n` with offset `d`.

### Examples

```
>> StringPartition("abcdefg", 3)
{abc,def}

>> StringPartition("abcdefg", 3, 2)
{abc,cde,efg}
```

### Related terms 
[Partition](Partition.md), [StringTake](StringTake.md), `Characters`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StringPartition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L71)
