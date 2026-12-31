## DeleteBorderComponents

```
DeleteBorderComponents(image)
```

> gives the image without the components which reach its border.

A matrix of labels can be given in place of the image. Pixels which touch at a corner are connected unless `CornerNeighbors -> False` is given.

### Examples

```
>> DeleteBorderComponents({{1, 0, 0, 0}, {0, 2, 0, 0}, {0, 0, 0, 0}})
{{0,0,0,0},
 {0,2,0,0},
 {0,0,0,0}}
```

### Related terms
[SelectComponents](SelectComponents.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DeleteBorderComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ComponentFunctions.java#L436)
