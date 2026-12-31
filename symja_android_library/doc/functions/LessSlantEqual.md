## LessSlantEqual

```
LessSlantEqual(x, y, ...)
```

> is a symbol without a built-in meaning, so it stays unevaluated, also for numbers.

The character `⩽`, also written `\[LessSlantEqual]`, is another spelling of `<=`: `x ⩽ y` is `LessEqual(x, y)`. `LessSlantEqual` has no operator form and prints in function form.

`LessSlantEqual` has no evaluation of its own.

### Examples

```
>> LessSlantEqual(3, 2)
LessSlantEqual(3,2)

>> FullForm(a ⩽ b ⩽ c)
LessEqual(a, b, c)

>> 7 ⩽ 4
False
```

### Related terms
[LessEqual](LessEqual.md)
