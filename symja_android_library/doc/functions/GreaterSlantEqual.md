## GreaterSlantEqual

```
GreaterSlantEqual(x, y, ...)
```

> is a symbol without a built-in meaning, so it stays unevaluated, also for numbers.

The character `⩾`, also written `\[GreaterSlantEqual]`, is another spelling of `>=`: `x ⩾ y` is `GreaterEqual(x, y)`. `GreaterSlantEqual` has no operator form and prints in function form.

`GreaterSlantEqual` has no evaluation of its own.

### Examples

```
>> GreaterSlantEqual(3, 2)
GreaterSlantEqual(3,2)

>> FullForm(a ⩾ b ⩾ c)
GreaterEqual(a, b, c)

>> 7 ⩾ 4
True
```

### Related terms
[GreaterEqual](GreaterEqual.md)
