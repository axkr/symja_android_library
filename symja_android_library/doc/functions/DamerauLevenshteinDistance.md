## DamerauLevenshteinDistance

```
DamerauLevenshteinDistance(u, v)
```

> gives the smallest number of insertions, deletions, substitutions and transpositions of two neighbors which turn the string or list `u` into `v`.

The option `IgnoreCase -> True` compares strings in lower case.

### Examples

```
>> DamerauLevenshteinDistance("ca", "abc")
2

>> DamerauLevenshteinDistance("ABcd", "abdc", IgnoreCase -> True)
1
```

### Related terms 
[EditDistance](EditDistance.md), [HammingDistance](HammingDistance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DamerauLevenshteinDistance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L416)
