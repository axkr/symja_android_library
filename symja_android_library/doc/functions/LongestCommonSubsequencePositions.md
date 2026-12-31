## LongestCommonSubsequencePositions

```
LongestCommonSubsequencePositions(a, b)
```

> gives the positions `{{start1, end1}, {start2, end2}}` of the longest contiguous run which the strings or lists `a` and `b` have in common.

Without a common element the result is `{}`. The option `IgnoreCase` is not supported.

See
* [Wikipedia - Longest common substring](https://en.wikipedia.org/wiki/Longest_common_substring)

### Examples

```
>> LongestCommonSubsequencePositions("weather", "feather")
{{2,7},{2,7}}

>> LongestCommonSubsequencePositions("interval", "observation")
{{4,7},{4,7}}

>> LongestCommonSubsequencePositions({1, 2, 3, 4, 5}, {7, 3, 4, 9})
{{3,4},{2,3}}

>> LongestCommonSubsequencePositions("abc", "xyz")
{}
```

### Related terms
`LongestCommonSubsequence`, `LongestCommonSequence`, [StringPosition](StringPosition.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LongestCommonSubsequencePositions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L1073)
