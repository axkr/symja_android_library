## DominantColors

```
DominantColors(image)
DominantColors(image, n)
DominantColors(image, n, prop)
```

> gives the prevalent colours of `image`, commonest first, found by clustering the pixels in CIE L*a*b*; a colour is the mean of the pixels of its cluster. Without `n` close clusters are merged and those with less than one percent of the pixels dropped; with `n` the `n` commonest clusters are given. `prop` is `"Color"`, `"Count"`, `"Coverage"` or a list of them.

### Examples

```
>> DominantColors(Image({{{1,0,0},{1,0,0},{0,0,1}},{{1,0,0},{0,0,1},{1,1,1}}}),2,{"Color","Count"})
{{RGBColor(1.0,0.0,0.0),3},{RGBColor(0.0,0.0,1.0),2}}
```

### Related terms
`ColorQuantize`, [ColorBalance](ColorBalance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DominantColors](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L316)
