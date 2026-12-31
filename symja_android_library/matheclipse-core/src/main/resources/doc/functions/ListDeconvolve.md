## ListDeconvolve

```
ListDeconvolve(kernel, list)
```

> gives an estimate of the list whose convolution with `kernel` is `list`.

```
ListDeconvolve(kernel, list, Method -> m)
```

> uses the method `m`.

The arguments are two vectors or two matrices of real numbers. The methods are `"DampedLS"` (the default), `"Tikhonov"`, `"Wiener"` and `"TSVD"`; `{m, r}` also gives the regularization parameter `r`. A larger `r` smooths noise, a small one follows the data more closely.

See
* [Wikipedia - Deconvolution](https://en.wikipedia.org/wiki/Deconvolution)
* [Wikipedia - Ridge regression](https://en.wikipedia.org/wiki/Ridge_regression)

### Examples

```
>> ListConvolve({1, 2, 1}/4, {0, 0, 0, 4, 0, 0, 0}, 2)
{0,0,1,2,1,0,0}

>> Chop(ListDeconvolve({1, 2, 1}/4, {0, 0, 1, 2, 1, 0, 0}, Method -> {"Tikhonov", 0.0001}), 0.01)
{0,0,0,4.0,0,0,0}

>> ListDeconvolve({1, 2, 1}/4, {0, 0, 1, 2, 1, 0, 0})
{0.176919,-0.574774,0.984244,2.82722,0.984244,-0.574774,0.176919}
```

### Related terms
[ListConvolve](ListConvolve.md), [ListCorrelate](ListCorrelate.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ListDeconvolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ListDeconvolve.java#L29)
