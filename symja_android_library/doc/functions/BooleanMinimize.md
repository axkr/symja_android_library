## BooleanMinimize

```
BooleanMinimize(expr)
```

> minimizes a boolean function with the [Quine McCluskey algorithm](https://en.wikipedia.org/wiki/Quine%E2%80%93McCluskey_algorithm)

```
BooleanMinimize(expr, form)
```

> gives the result in the form `"DNF"` (or `"SOP"`), `"CNF"` (or `"POS"`), `"AND"`, `"OR"`, `"NAND"` or `"NOR"`. The forms `"OR"` and `"NAND"` are written from the minimal disjunctive normal form, `"AND"` and `"NOR"` from the minimal conjunctive one.
 
### Examples

```
>> BooleanMinimize(x&&y||(!x)&&y)
y

>> BooleanMinimize((a&&!b)||(!a&&b)||(b&&!c)||(!b&&c))
(a&&!b)||(!a&&c)||(b&&!c)

>> BooleanMinimize(p&&q||r, "NAND")
(p⊼q)⊼!r

>> BooleanMinimize(a&&b||a&&!b||c, "AND")
!(!a&&!c)
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BooleanMinimize](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L1777)
