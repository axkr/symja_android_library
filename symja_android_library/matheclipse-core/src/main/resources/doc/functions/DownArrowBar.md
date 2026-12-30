## DownArrowBar

```
DownArrowBar(x, y, ...)

x ⤓ y
```

> is the infix operator `⤓`, also written `\[DownArrowBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⤓ y ⤓ z` is the single call `DownArrowBar(x, y, z)`.

### Examples

```
>> FullForm(a ⤓ b ⤓ c)
DownArrowBar(a, b, c)

>> DownArrowBar(a, b)
a⤓b
```
