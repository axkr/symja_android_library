## Snippet

```
Snippet(s)
```

> gives the first line of the string `s`.

```
Snippet(s, n)
```

> gives the first `n` lines, or the last `-n` lines for a negative `n`.

```
Snippet(s, m ;; n)
```

> gives the lines `m` to `n`.

Every line is cut to 80 characters.

### Examples

```
>> Snippet("first line\nsecond line\nthird line", -1)
third line
```

### Related terms 
[StringTake](StringTake.md), [StringSplit](StringSplit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Snippet](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L311)
