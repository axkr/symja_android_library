## LongestCommonSequencePositions

```
LongestCommonSequencePositions(u, v)
```

> gives the positions of a longest common, not necessarily contiguous, sequence of the strings or lists `u` and `v` as `{spans of u, spans of v}`. A span `{start, end}` is a run of consecutive positions.

### Examples

```
>> LongestCommonSequencePositions("AXBYC", "ABC")
{{{1,1},{3,3},{5,5}},{{1,3}}}
```

### Related terms 
`LongestCommonSequence`, `LongestCommonSubsequence`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LongestCommonSequencePositions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L494)
