## RightTee

```
RightTee(x, y, ...)

x ⊢ y
```

> is the infix operator `⊢`, also written `\[RightTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⊢ y ⊢ z` groups to the right: `RightTee(x, RightTee(y, z))`.

### Examples

```
>> FullForm(a ⊢ b ⊢ c)
RightTee(a, RightTee(b, c))

>> RightTee(a, b)
a⊢b
```
