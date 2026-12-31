## OneIdentity

```
OneIdentity
```

> is an attribute of a symbol `f`. It indicates that `f(x)` is identical to `x` for matching, and so is `f(f(x))` with any number of nested calls.
          
### Examples

`OneIdentity` affects pattern matching. It does not affect evaluation.
  
```
>> SetAttributes[f, OneIdentity]

>> a /. f(x_:0, u_) -> {u}
{a}
```

However, without a default argument, the pattern does not match:

```
>> a /. f(u_) -> {u}
a
```

`OneIdentity` does not affect evaluation:

```
>> f(a)
f(a)  
```
