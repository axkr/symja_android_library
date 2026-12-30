## SystemColor

```
SystemColor("name")
```

> is the color of an element of the user interface, such as `"Window"`, `"Highlight"`, `"Menu"`, `"Tooltip"` or `"WindowText"`.

Symja's renderers use the variant for a light background.

`SystemColor` has no evaluation of its own.

### Examples

```
>> SystemColor("Tooltip")
SystemColor(Tooltip)
```

```
>> Graphics({SystemColor("Highlight"), Disk()})
```

### Related terms 
[ThemeColor](ThemeColor.md), [LightDarkSwitched](LightDarkSwitched.md)
