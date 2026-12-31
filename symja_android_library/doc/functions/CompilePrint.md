## CompilePrint

```
CompilePrint({list-of-arguments}, expression)
```

> compile the `expression` into a Java function and return the corresponding Java source code function, which has the arguments defined in `list-of-arguments`. You have to run Symja from a Java Development Kit (JDK) to compile to Java binary code.


### Examples

Compile the expression into a `CompiledFunction` and assign it to `f`:

```
>> f=CompilePrint({{x, _Real}}, E^3-Cos(Pi^2/x)) 
```

```
>> f = CompilePrint({{n, _Integer}}, Module({p = Range(n),i,x,t}, Do(x = RandomInteger({1,i}); t = p[[i]]; p[[i]] = p[[x]]; p[[x]] = t,{i,n,2,-1}); p))
```

### Options

| option | default | |
|---|---|---|
| `RuntimeAttributes` | `{}` | attributes the compiled function is evaluated with |
| `RuntimeOptions` | `Automatic` | how the compiled function behaves while it runs |
| `CompilationOptions` | `Automatic` | how the expression is compiled; inlines calls to other compiled functions |
| `CompilationTarget` | `"WVM"` | accepted and ignored |
| `Parallelization` | `Automatic` | accepted and ignored |

Two of the options change the generated source: with `RuntimeOptions -> "Speed"` integer operations
are not tested for overflow, and `CompilationOptions` decides whether the body of another compiled
function is inserted in place of its call.

### Related terms 
[Compile](Compile.md), [CompiledFunction](CompiledFunction.md), [OptimizeExpression](OptimizeExpression.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CompilePrint](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-compile/src/main/java/org/matheclipse/compile/builtin/CompilerFunctions.java#L322)
