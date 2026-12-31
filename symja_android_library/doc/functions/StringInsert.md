## StringInsert

```
StringInsert(string, new-string, position)
```

> inserts a string at a specified position: `new-string` starts at the character with the number `position`.

```
StringInsert(string, new-string, -position)
```

> counts the position from the end of `string`; with `-1` the new string is appended.

```
StringInsert(string, new-string, {pos1, pos2,...})
```

> returns a string with `new-string` inserted at each position `posN` in `string`.

```
StringInsert({str1, str2,...}, new-string, position)
```

> inserts `new-string` into all the strings and returns them in a list.

### Examples

```
>> StringInsert({"", "Symja"}, "X", {1, 1, -1}) 
{XXX,XXSymjaX}
```

### Related terms
[StringCases](StringCases.md), [StringContainsQ](StringContainsQ.md), [StringCount](StringCount.md), [StringExpression](StringExpression.md), [StringFreeQ](StringFreeQ.md), [StringJoin](StringJoin.md), [StringLength](StringLength.md), [StringMatchQ](StringMatchQ.md), [StringPart](StringPart.md), [StringPosition](StringPosition.md), [StringQ](StringQ.md), [StringReplace](StringReplace.md), [StringRiffle](StringRiffle.md), [StringSplit](StringSplit.md), [StringTake](StringTake.md), [StringToByteArray](StringToByteArray.md), [StringTrim](StringTrim.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StringInsert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L2557) 
