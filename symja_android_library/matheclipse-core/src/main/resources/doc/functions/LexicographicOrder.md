## LexicographicOrder

```
LexicographicOrder(list1, list2)
```

> gives `1` if `list1` comes before `list2` when their elements are compared one after the other, `-1` if it comes after it and `0` if they are the same. A list which is a prefix of the other comes first. Strings are compared character by character.

```
LexicographicOrder(list1, list2, p)
```

> compares the elements with the ordering function `p`.

### Examples

```
>> LexicographicOrder({1, 4}, {1, 5})
1

>> LexicographicOrder({3}, {2, 9, 9})
-1

>> LexicographicOrder({1, 4}, {1, 5}, Greater)
-1
```

### Related terms 
`LexicographicSort`, [Order](Order.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LexicographicOrder](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SequenceOperators.java#L272)
