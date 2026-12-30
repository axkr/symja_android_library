## ControllerManipulate

```
ControllerManipulate(expr, {u, umin, umax})
```

> is a `Manipulate` whose parameters are set with a game controller or another external device.

It holds its arguments and becomes a `Manipulate` with the options `AppearanceElements -> None`, `ControllerMethod -> Automatic`, `ControlType -> None`, `Paneled -> False` and `SynchronousUpdating -> True`. An option given in the arguments is kept and not added again.

### Examples

```
>> ControllerManipulate(u^2, {u, 0, 1}, Paneled -> True) // InputForm
Manipulate(u^2,{u,0,1},Paneled->True,AppearanceElements->None,ControllerMethod->Automatic,ControlType->None,SynchronousUpdating->True)
```

### Related terms
[Manipulate](Manipulate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ControllerManipulate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ManipulateFunction.java#L267)
