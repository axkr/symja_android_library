## Solve 

```
Solve(equations, vars)
```

> attempts to solve `equations` for the variables `vars`.

```
Solve(equations, vars, domain)
```

> attempts to solve `equations` for the variables `vars` in the given `domain`.

### Options

- `GenerateConditions` - if `True` (default value) the solutions for multi-valued inverse functions are generated with the `ConditionalExpression` function; if `False` some solutions for multi-valued inverse functions get lost. 
- `MaxRoots` the maximum number of roots, which should be returned 
- `Modulus` - if a positive integer `n` is given, solve the equations modulo `n`, i.e. return all solutions in the complete residue system `{0, 1, ..., n-1}` 

### Examples

It's important to use the `==` operator to define the equations. If you have unintentionally assigned a value to the variables `x, y` with the `=` operator you have to call `Clear(x,y)` to clear the definitions for these variables. An argument which isn't a quantified system of equations and inequalities - a bare expression like `x^2-4` instead of the equation `x^2-4==0` - reports the message `naqs` and stays unevaluated.

```
>> Solve({x^2==4,x+y^2==6}, {x,y})
{{x->-2,y->-2*Sqrt(2)},{x->-2,y->2*Sqrt(2)},{x->2,y->-2},{x->2,y->2}}

>> Solve({2*x + 3*y == 4, 3*x - 4*y <= 5,x - 2*y > -21}, {x,  y}, Integers)
{{x->-7,y->6},{x->-4,y->4},{x->-1,y->2}}

>> Solve(Xor(a, b, c, d) && (a || b) && ! (c || d), {a, b, c, d}, Booleans)
{{a->True,b->False,c->False,d->False},{a->False,b->True,c->False,d->False}}

>> Solve(30*p+7*q==1,{p,q}, Integers, MaxRoots->10)
{{p->-31,q->133},{p->-24,q->103},{p->-17,q->73},{p->-10,q->43},{p->-3,q->13},{p->4,q->-17},{p->11,q->-47},{p->18,q->-77},{p->25,q->-107},{p->32,q->-137}}

>> Solve(a+b+c==100,{a,b,c},Primes, MaxRoots->100)
{{a->2,b->19,c->79},{a->2,b->31,c->67},{a->2,b->37,c->61},{a->2,b->61,c->37},{a->2,b->67,c->31},{a->2,b->79,c->19},{a->19,b->2,c->79},{a->19,b->79,c->2},{a->31,b->2,c->67},{a->31,b->67,c->2},{a->37,b->2,c->61},{a->37,b->61,c->2},{a->61,b->2,c->37},{a->61,b->37,c->2},{a->67,b->2,c->31},{a->67,b->31,c->2},{a->79,b->2,c->19},{a->79,b->19,c->2}}
```

The solutions for multi-valued inverse functions are generated with the `ConditionalExpression` function.

```
>> Solve(Sin(x^2)==0,x)
{{x->ConditionalExpression(Sqrt(2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(2*Pi)*Sqrt(C(1)),C(1)∈Integers)},{x->ConditionalExpression(-Sqrt(Pi+2*Pi*C(1)),C(1)∈Integers)},{x->ConditionalExpression(Sqrt(Pi+2*Pi*C(1)),C(1)∈Integers)}}

>> Solve(Sin(x^2)==0,x,GenerateConditions->False) 
{{x->0}}    
```

Equations with an exponential function over the `Reals` are solved with all their real solutions.

```
>> Solve(E^(-x^2)==x^2, x, Reals)
{{x->-Sqrt(ProductLog(1))},{x->Sqrt(ProductLog(1))}}

>> Solve((4-x)*E^x==4, x, Reals)
{{x->0},{x->4+ProductLog(-4/E^4)}}
```

If only `Sin` and `Cos` of a real polynomial are added to a polynomial, the real solutions lie in a bounded interval and all of them are found as `Root` objects.

```
>> Solve(Cos(x)==x, x, Reals)
{{x->Root({-#1+Cos(#1)&,0.739085})}}
```

The families of several variables are independent of each other and get constants of their own. A constant of the equations is not used again.

```
>> Solve(E^x==2 && E^y==3, {x,y})
{{x->ConditionalExpression(I*2*Pi*C(1)+Log(2),C(1)∈Integers),y->ConditionalExpression(I*2*Pi*C(2)+Log(3),C(2)∈Integers)}}

>> Solve(E^x==C(1), x)
{{x->ConditionalExpression(I*2*Pi*C(2)+Log(C(1)),C(2)∈Integers)}}
```

Over the integers the condition of a solution of linear equations with parameters also has the values of the parameters.

```
>> Solve(4*x+7*y==c, {x,y}, Integers)
{{x->ConditionalExpression(2*C(1)+7*C(2),(C(1)|C(2))∈Integers&&c==C(1)),y->ConditionalExpression(-C(1)-4*C(2),(C(1)|C(2))∈Integers&&c==C(1))}}
```

The option `GeneratedParameters` names the constants.

```
>> Solve(E^x==2, x, GeneratedParameters->k)
{{x->ConditionalExpression(I*2*Pi*k(1)+Log(2),k(1)∈Integers)}}
```

With the `Modulus` option the equations are solved in the residue class ring of the given modulus.

```
>> Solve({x^2 == 2, y == x}, {x, y}, Modulus -> 7)
{{x->3,y->3},{x->4,y->4}}

>> Solve({x^2 == 3, y == x}, {x, y}, Modulus -> 7)
{}
```

### Option

```
Solve(..., Method -> "ORTools")
```

> searches the solutions over the `Integers` with the CP-SAT solver of OR-Tools in place of choco-solver. It needs the module `matheclipse-or-tools`; without it the default method is used.

### Related terms 
[DSolve](DSolve.md), [Eliminate](Eliminate.md), [GroebnerBasis](GroebnerBasis.md), [FindInstance](FindInstance.md), [FindRoot](FindRoot.md), [NRoots](NRoots.md), [NSolve](NSolve.md), [NSolveValues](NSolveValues.md), [Reduce](Reduce.md), [Roots](Roots.md), [SolveValues](SolveValues.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Solve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Solve.java#L136)
