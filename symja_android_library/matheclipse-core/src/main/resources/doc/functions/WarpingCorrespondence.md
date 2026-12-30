## WarpingCorrespondence

```
WarpingCorrespondence(s1, s2)
```

> returns the positions `{{i1, i2, ...}, {j1, j2, ...}}` matched by dynamic time warping of the sequences `s1` and `s2`.

The arguments are those of `WarpingDistance`.

See
* [Wikipedia - Dynamic time warping](https://en.wikipedia.org/wiki/Dynamic_time_warping)

### Examples

```
>> WarpingCorrespondence({2, 5, 9}, {2, 2, 6, 9})
{{1,1,2,3},{1,2,3,4}}
```

### Related terms

[WarpingDistance](WarpingDistance.md), [SequenceAlignment](SequenceAlignment.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of WarpingCorrespondence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WarpingFunctions.java#L29)
