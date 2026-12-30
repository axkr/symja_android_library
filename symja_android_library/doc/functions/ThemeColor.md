## ThemeColor

```
ThemeColor("name")
```

> is the color of a theme which depends on the background, such as `"Foreground"`, `"Background"`, `"Accent1"` ... `"Accent9"`, `"Syntax1"` ... `"Syntax8"` and `"SyntaxError1"` ... `"SyntaxError6"`.

Symja's renderers use the light variant; the accents follow the default plot colors. An unknown name doesn't change the color.

`ThemeColor` has no evaluation of its own.

### Examples

```
>> ThemeColor("Accent4")
ThemeColor(Accent4)
```

```
>> Graphics({ThemeColor("Accent2"), Disk()})
```

### Related terms 
[LightDarkSwitched](LightDarkSwitched.md), [SystemColor](SystemColor.md)
