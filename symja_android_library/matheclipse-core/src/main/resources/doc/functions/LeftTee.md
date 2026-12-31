## LeftTee

```
LeftTee(x, y, ...)

x ⊣ y
```

> is the infix operator `⊣`, also written `\[LeftTee]`. It has no built-in meaning, so it stays unevaluated.

`x ⊣ y ⊣ z` groups to the left: `LeftTee(LeftTee(x, y), z)`. It binds less tightly than `⊢` and `⊨`, and groups left to right together with `⊣`, `⫤`, `⊤` and `⊥`.

### Examples

```
>> FullForm(a ⊣ b ⊣ c)
LeftTee(LeftTee(a, b), c)

>> FullForm(x ⊢ y ⊣ z)
LeftTee(RightTee(x, y), z)

>> FullForm(x ⊥ y ⊣ z)
LeftTee(UpTee(x, y), z)

>> LeftTee(a, b)
a⊣b
```
