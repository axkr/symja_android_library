## LeftArrowBar

```
LeftArrowBar(x, y, ...)

x ⇤ y
```

> is the infix operator `⇤`, also written `\[LeftArrowBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⇤ y ⇤ z` is the single call `LeftArrowBar(x, y, z)`.

### Examples

```
>> FullForm(a ⇤ b ⇤ c)
LeftArrowBar(a, b, c)

>> LeftArrowBar(a, b)
a⇤b
```
