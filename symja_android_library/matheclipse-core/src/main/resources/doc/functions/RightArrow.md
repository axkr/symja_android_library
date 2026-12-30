## RightArrow

```
RightArrow(x, y, ...)

x → y
```

> is the infix operator `→`, also written `\[RightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x → y → z` is the single call `RightArrow(x, y, z)`.

### Examples

```
>> FullForm(a → b → c)
RightArrow(a, b, c)

>> RightArrow(a, b)
a→b
```
