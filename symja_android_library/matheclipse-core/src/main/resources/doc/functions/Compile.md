## Compile

```
Compile({list-of-arguments}, expression)
```

> compile the `expression` into a Java function, which has the arguments defined in `list-of-arguments` and return the compiled result in an `CompiledFunction` expression. 


### Examples

Compile the expression into a `CompiledFunction` and assign it to `f`:

```
>> f=Compile({{x, _Real}}, E^3-Cos(Pi^2/x));

>> f(1.4567) 
19.20421

>> f = Compile({{n, _Integer}}, Module({p = Range(n),i,x,t}, Do(x = RandomInteger({1,i}); t = p[[i]]; p[[i]] = p[[x]]; p[[x]] = t,{i,n,2,-1}); p));

>> f(4)
```

A loop with local variables of different types:

```
>> steps=Compile({{z, _Complex}}, Module({w=0.0, k=0}, While(Abs(w)<2 && k<50, w=w^2+z; k++); k));

>> steps(0.5+I*0.5)
5
```

An argument which is a matrix:

```
>> Compile({{m, _Real, 2}}, Map(Total, m))[{{1.0, 2.0}, {3.0, 4.5}}]
{3.0,7.5}
```

A compiled function which counts the steps of the `3*n + 1` problem until `1` is reached: [OEIS - A006577](https://oeis.org/A006577)

```
>> cf = Compile({{n, _Integer}}, Module({m = n, c = 0}, While(m > 1, m = If(EvenQ(m), Quotient(m, 2), 3*m + 1); c++); c)); Table(cf(k), {k, 1, 16})
{0,1,7,2,5,8,16,3,19,6,14,9,9,17,17,4}
```

### Arguments

An argument is declared as `{x, type, rank}`:

| declaration | argument |
|---|---|
| `x` or `{x, _Real}` | a machine-size real number |
| `{n, _Integer}` | a machine-size integer |
| `{z, _Complex}` | a complex number |
| `{b, True|False}` | a truth value |
| `{v, _Real, 1}`, `{m, _Real, 2}`, ... | a vector, a matrix, ... of numbers |

### Compiled functions

If the type of every subexpression is known, the expression is compiled to Java code which works on
machine numbers and packed arrays only. A local variable gets the widest type of the values it is
set to. There is typed code for these groups of functions; ``Compile`CompilerFunctions()`` returns
the complete list:

* arithmetic, elementary and rounding functions, comparisons, logical and bit operations
* `If`, `Which`, `Switch`, `Piecewise`, `Do`, `For`, `While`, `Break`, `Continue`, `Return`,
  `Catch`, `Throw`, `Label`, `Goto`, `Module`, `Block`, `With`
* assignments to variables and to parts of arrays, `Part` with `All` and `Span`
* `Table`, `Sum`, `Product`, `Array`, `Map`, `MapThread`, `Fold`, `Nest`, `FixedPoint`, `Select`,
  `Cases`, `Outer`, ... with pure functions
* list functions like `Join`, `Partition`, `Sort`, `Union`, `Tally`, `Transpose`
* `Dot`, `Det`, `Inverse`, `LinearSolve`, `Mean`, `Variance`, ...
* random numbers

A function without typed code, whose result type is known, is evaluated with the values of its
arguments. An expression with a part of unknown type is compiled to code which works on symbolic
expressions; it gives the same result, but is slower. `CompilePrint` shows which code is used: a
call of the evaluator is written as `F.eval(...)`.

If an integer leaves the 64-bit range, or a real number overflows, the uncompiled expression is
evaluated.

### Options

| option | default | |
|---|---|---|
| `RuntimeAttributes` | `{}` | attributes the compiled function is evaluated with |
| `RuntimeOptions` | `Automatic` | how the compiled function behaves while it runs |
| `CompilationOptions` | `Automatic` | how the expression is compiled; inlines calls to other compiled functions |
| `CompilationTarget` | `"WVM"` | accepted and ignored |
| `Parallelization` | `Automatic` | accepted and ignored |

```
>> Compile({{x, _Real}}, x^2, RuntimeAttributes -> {Listable}, RuntimeOptions -> "Speed")[3.]
9.0
```

### Related terms 
[CompiledFunction](CompiledFunction.md), [CompilePrint](CompilePrint.md), [OptimizeExpression](OptimizeExpression.md)

### Implementation status

* &#x2615; - supported on Java virtual machine

### Github

* [Implementation of Compile](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-compile/src/main/java/org/matheclipse/compile/builtin/CompilerFunctions.java#L171)
