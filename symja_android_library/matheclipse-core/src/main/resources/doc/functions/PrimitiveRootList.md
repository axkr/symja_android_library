## PrimitiveRootList

```
PrimitiveRootList(n)
```

> returns the list of the primitive roots of `n`.
 
See
* [Wikipedia - Primitive root modulo n](https://en.wikipedia.org/wiki/Primitive_root_modulo_n)

### Examples

```
>> PrimitiveRootList(37)
{2,5,13,15,17,18,19,20,22,24,32,35}

>> PrimitiveRootList(127)
{3,6,7,12,14,23,29,39,43,45,46,48,53,55,56,57,58,65,67,78,83,85,86,91,92,93,96,97,101,106,109,110,112,114,116,118}
```

The numbers greater than `1` which have a primitive root: [OEIS - A033948](https://oeis.org/A033948)

```
>> Select(Range(54), PrimitiveRootList(#) != {} &)
{2,3,4,5,6,7,9,10,11,13,14,17,18,19,22,23,25,26,27,29,31,34,37,38,41,43,46,47,49,
50,53,54}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of PrimitiveRootList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L7160) 
