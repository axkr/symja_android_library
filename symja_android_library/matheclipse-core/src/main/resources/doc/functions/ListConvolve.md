## ListConvolve

```
ListConvolve(kernel-list, tensor-list)
```

> create the convolution of the `kernel-list` with `tensor-list`.

```
ListConvolve(kernel-list, tensor-list, {kL, kR}, p, g, h)
```

> create the cyclic or padded convolution, aligned at the elements `kL` and `kR` of the kernel. `p` is the padding; with `{}` the terms outside of `tensor-list` are left out. The functions `g` and `h` are used in place of `Times` and `Plus`.

### Examples

```
>> ListConvolve({x, y}, {a, b, c, d, e, f})
{b*x+a*y,c*x+b*y,d*x+c*y,e*x+d*y,f*x+e*y}
```

`ListConvolve` is `ListCorrelate` with the kernel reversed on every level, and like it accepts a
kernel and a tensor of any rank:

```
>> ListConvolve({x,y},{a,b,c,d}) == ListCorrelate({y,x},{a,b,c,d})
True

>> ListConvolve({{{1,2},{3,4}},{{5,6},{7,8}}}, ArrayReshape(Range(27),{3,3,3}))
{{{184,220},{292,328}},{{508,544},{616,652}}}
```

The convolution of the Fibonacci numbers with themselves: [OEIS - A001629](https://oeis.org/A001629)

```
>> With({f = Fibonacci(Range(11))}, Table(First(ListConvolve(Take(f, n), Take(f, n))), {n, 1, 11}))
{1,2,5,10,20,38,71,130,235,420,744}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ListConvolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TensorFunctions.java#L1419)
