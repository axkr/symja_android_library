## UniqueElements

```
UniqueElements({list1, list2, ...})
```

> gives for each `listi` the elements which occur in no other list, without duplicates.

```
UniqueElements(lists, test)
```

> compares the elements with `test`.

### Examples

```
>> UniqueElements({{1, 3, 3, c, d}, {3, 5, d}})
{{1,c},{5}}

>> UniqueElements({{7, 8, 9}, {8, 9, 10}, {9, 10, 11}})
{{7},{},{11}}
```

### Related terms 
[Complement](Complement.md), [Intersection](Intersection.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of UniqueElements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L254)
