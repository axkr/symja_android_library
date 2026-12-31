## Pruning

```
Pruning(image)
Pruning(image, n)
```

> removes the end pixels of the lines of a binary image `n` times, or until nothing changes; in every round all end pixels go at once. An end pixel has a single run of set pixels among its 8 neighbours; a line of two pixels and a single pixel stay. A matrix of `0` and `1` gives a matrix.

### Examples

```
>> Pruning({{0,0,0,0},{0,1,1,1},{0,0,0,0}})
{{0,0,0,0},
 {0,0,1,0},
 {0,0,0,0}}
```

### Related terms
`Thinning`, `MorphologicalGraph`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Pruning](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/MorphologyFunctions.java#L176)
