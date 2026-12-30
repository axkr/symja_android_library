## DownRightVector

```
DownRightVector(x, y, ...)

x ⇁ y
```

> is the infix operator `⇁`, also written `\[DownRightVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⇁ y ⇁ z` is the single call `DownRightVector(x, y, z)`.

### Examples

```
>> FullForm(a ⇁ b ⇁ c)
DownRightVector(a, b, c)

>> DownRightVector(a, b)
a⇁b
```
