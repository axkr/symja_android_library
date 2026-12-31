## RightTeeArrow

```
RightTeeArrow(x, y, ...)

x ↦ y
```

> is the infix operator `↦`, also written `\[RightTeeArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↦ y ↦ z` is the single call `RightTeeArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↦ b ↦ c)
RightTeeArrow(a, b, c)

>> RightTeeArrow(a, b)
a↦b
```
