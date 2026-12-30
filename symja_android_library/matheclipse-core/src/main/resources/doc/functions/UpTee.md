## UpTee

```
UpTee(x, y, ...)

x ⊥ y
```

> is the infix operator `⊥`, also written `\[UpTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⊥ y ⊥ z` groups to the left: `UpTee(UpTee(x, y), z)`. `⊥` binds less tightly than `⊢` and `⊨`,
and groups left to right together with `⊣`, `⫤` and `⊤`.

### Examples

```
>> FullForm(a ⊥ b ⊥ c)
UpTee(UpTee(a, b), c)

>> FullForm(x ⊥ y ⊢ z)
UpTee(x, RightTee(y, z))

>> FullForm(x ⊤ y ⊥ z)
UpTee(DownTee(x, y), z)

>> UpTee(a, b)
a⊥b
```
