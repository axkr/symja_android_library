## RightVector

```
RightVector(x, y, ...)

x ⇀ y
```

> is the infix operator `⇀`, also written `\[RightVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⇀ y ⇀ z` is the single call `RightVector(x, y, z)`.

### Examples

```
>> FullForm(a ⇀ b ⇀ c)
RightVector(a, b, c)

>> RightVector(a, b)
a⇀b
```
