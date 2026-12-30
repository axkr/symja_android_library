## GroupElementPosition

```
GroupElementPosition(group, g)
GroupElementPosition(group, {g1, g2, ...})
```

> gives the position of the permutation `g` in the sorted list `GroupElements(group)`. The position is computed from a stabilizer chain, so the elements of a large group are not listed. A permutation which is not an element of the group gives the message `GroupElementPosition::noin`.

### Examples

```
>> el = GroupElements(MathieuGroupM11());GroupElementPosition(MathieuGroupM11(), el[[{1, 99, 4321, 7920}]])
{1,99,4321,7920}
```

### Related terms 
`GroupElements`, `GroupOrder`, `GroupElementQ`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of GroupElementPosition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PermutationGroupFunctions.java#L629)
