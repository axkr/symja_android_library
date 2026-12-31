## InsertLinebreaks

```
InsertLinebreaks(s)
```

> breaks the string `s` into lines of at most 78 characters at the spaces between words.

```
InsertLinebreaks(s, n)
```

> uses lines of at most `n` characters. A longer word is split.

### Examples

```
>> InsertLinebreaks("one two three four five", 9)
one two
three
four five
```

### Related terms 
[StringSplit](StringSplit.md), [StringRiffle](StringRiffle.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InsertLinebreaks](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringUtilityFunctions.java#L261)
