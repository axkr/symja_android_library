## SelectComponents

```
SelectComponents(image, crit)
```

> gives the image with only those components for which `crit` is `True`. The properties of a component are the named slots of `crit`, for example `#Count > 10 &`.

```
SelectComponents(image, "property", crit)
```

> applies `crit` to the value of one property.

```
SelectComponents(image, "property", n)
```

> takes the `n` components with the largest values, for a negative `n` those with the smallest ones.

A matrix of labels can be given in place of the image. The properties are `"Area"`, `"BoundingBox"`, `"Centroid"`, `"Count"`, `"EquivalentDiskRadius"` and `"Label"`. Pixels which touch at a corner are connected unless `CornerNeighbors -> False` is given.

### Examples

```
>> SelectComponents({{1, 1, 0}, {0, 0, 2}}, #Count > 1 &)
{{1,1,0},
 {0,0,0}}
```

```
>> SelectComponents({{1, 1, 0}, {0, 0, 2}}, "Count", -1)
{{0,0,0},
 {0,0,2}}
```

### Related terms
[DeleteBorderComponents](DeleteBorderComponents.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SelectComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ComponentFunctions.java#L297)
