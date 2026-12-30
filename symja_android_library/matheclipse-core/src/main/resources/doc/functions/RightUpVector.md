## RightUpVector

```
RightUpVector(x, y, ...)

x ↾ y
```

> is the infix operator `↾`, also written `\[RightUpVector]`. It has no built-in meaning, so it stays unevaluated.

`x ↾ y ↾ z` is the single call `RightUpVector(x, y, z)`.

### Examples

```
>> FullForm(a ↾ b ↾ c)
RightUpVector(a, b, c)

>> RightUpVector(a, b)
a↾b
```
