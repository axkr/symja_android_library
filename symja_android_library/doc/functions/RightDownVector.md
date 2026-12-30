## RightDownVector

```
RightDownVector(x, y, ...)

x ⇂ y
```

> is the infix operator `⇂`, also written `\[RightDownVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⇂ y ⇂ z` is the single call `RightDownVector(x, y, z)`.

### Examples

```
>> FullForm(a ⇂ b ⇂ c)
RightDownVector(a, b, c)

>> RightDownVector(a, b)
a⇂b
```
