## FortranForm

```
FortranForm(expr)
```

> shows `expr` as a Fortran expression.

Constants in a quotient are written as real numbers, because Fortran divides integers without a remainder. `ToString(FortranForm(expr), PageWidth -> n)` breaks long expressions into continuation lines.

See
* [Wikipedia - Fortran](https://en.wikipedia.org/wiki/Fortran)

### Examples

```
>> FortranForm(x^2 + Sin(y)/3)
x**2 + Sin(y)/3.

>> FortranForm(Sqrt(a)*b^3)
Sqrt(a)*b**3

>> FortranForm(Exp(2*x) == 5)
E**(2*x).eq.5
```

### Related terms
`CForm`, [TeXForm](TeXForm.md), [InputForm](InputForm.md), [PageWidth](PageWidth.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FortranForm](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/OutputFunctions.java#L186)
