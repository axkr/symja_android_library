## Reduce

```
Reduce(logic-expression, var)
```

> returns a simplified form of the `logic-expression` which describes all values of `var` that fulfill it.

```
Reduce(logic-expression, {var1, var2, ...})
```

> reduces the `logic-expression` for the given list of variables.

```
Reduce(logic-expression, vars, domain)
```

> reduces the `logic-expression` over `domain`, which is one of `Complexes` (the default),
> `Reals`, `Integers`, `Primes`, `Rationals` or `Booleans`.

An ordering relation (`<`, `<=`, `>`, `>=`) is only defined over the real numbers, so an
inequality is always reduced over the reals - independent of the requested domain.

`Reduce` describes the *complete* solution set. A statement which none of its methods can
decide is returned unevaluated instead of being answered incompletely.

### Examples

Equations are solved for all of their roots:

```
>> Reduce(x^6-1==0 && x>0, x)
x==1

>> Reduce(x^2==4, x)
x==-2||x==2

>> Reduce(Abs(x)==1, x, Reals)
x==-1||x==1
```

A parametric equation generates the case analysis of its leading coefficients:

```
>> Reduce(a*x==b, x)
(a!=0&&x==b/a)||(a==0&&b==0)
```

Inequalities are reduced by the sign analysis of the real roots and poles:

```
>> Reduce(4*x^3-4*x>0, x)
(x>-1&&x<0)||x>1

>> Reduce(1/x<1, x, Reals)
x<0||x>1

>> Reduce(Abs(x-2)+Abs(x-3)==1, x, Reals)
x>=2&&x<=3
```

A periodic equation is solved with integer parameters `C(1)`, `C(2)`, ...:

```
>> Reduce(Sin(x)==1/2, x)
C(1)∈Integers&&(x==Pi/6+2*Pi*C(1)||x==5/6*Pi+2*Pi*C(1))
```

Over the reals only its real members are solutions:

```
>> Reduce(Sin(x)==2, x, Reals)
False

>> Reduce(Sinh(x)==1, x, Reals)
x==ArcSinh(1)
```

Bounding the variable turns a periodic equation into finitely many solutions and a periodic
inequality into finitely many intervals:

```
>> Reduce(Sin(x)==1/2 && 0<x<2*Pi, x)
x==Pi/6||x==5/6*Pi

>> Reduce(Sin(x)>1/2 && 0<x<2*Pi, x)
x>Pi/6&&x<5/6*Pi
```

Over the integers a bounded solution set is enumerated and an unbounded one is described by a ray:

```
>> Reduce(x>0 && x<4, x, Integers)
x==1||x==2||x==3

>> Reduce(x^2>1, x, Integers)
x∈Integers&&(x<=-2||x>=2)

>> Reduce(2*x+3*y==1, {x, y}, Integers)
C(1)∈Integers&&x==2+3*C(1)&&y==-1-2*C(1)
```

Systems of equations are returned in disjunctive normal form:

```
>> Reduce({x^2==4, y==2}, {x, y})
(x==-2&&y==2)||(x==2&&y==2)
```

Quantified polynomial statements over the reals are eliminated by a cylindrical algebraic decomposition:

```
>> Reduce(Exists(y, x^2 + y^2 <= 1 && y > x^2 + 1/2), x, Reals)
x>-Sqrt(-1+Sqrt(7)/2)&&x<Sqrt(-1+Sqrt(7)/2)

>> Reduce(ForAll({x, y}, x^2 + y^2 >= 2*a*x*y), a, Reals)
a>=-1&&a<=1
```

Parameters over the reals are real too, and the result is a case analysis on their values:

```
>> Reduce(a*x > 1, x, Reals)
(a<0&&x<1/a)||(a>0&&x>1/a)

>> Reduce(x^3 == a, x, Reals)
x==Surd(a,3)
```

A complex variable inside `Re`, `Im`, `Abs` or `Conjugate` is reduced in its real and imaginary part:

```
>> Reduce(Re(z) > 0 && Abs(z) < 1, z)
0<Re(z)<1&&-Sqrt(1-Re(z)^2)<Im(z)<Sqrt(1-Re(z)^2)

>> Reduce(z^2 == Conjugate(z), z)
z==-1/2-I*1/2*Sqrt(3)||z==-1/2+I*1/2*Sqrt(3)||z==0||z==1
```

Exponentials, logarithms and periodic inequalities:

```
>> Reduce(x + E^x == 1, x, Reals)
x==0

>> Reduce(Log(x) < 1 - x, x, Reals)
x>0&&x<1

>> Reduce(E^x > x + 2, x, Reals)
x<-2-ProductLog(-1/E^2)||x>-2-ProductLog(-1,-1/E^2)

>> Reduce(Sin(x) > 1/2, x, Reals)
C(1)∈Integers&&x>Pi/6+2*Pi*C(1)&&x<5/6*Pi+2*Pi*C(1)
```

A generalized Pell equation over the integers has infinite families of solutions:

```
>> Reduce(x^2 - 7*y^2 == 1 && x > 0 && y > 0, {x, y}, Integers)
C(1)∈Integers&&C(1)>=1&&x==1/2*((8-3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))&&y==(-(8-3*Sqrt(7))^C(1)+(8+3*Sqrt(7))^C(1))/(2*Sqrt(7))

>> Reduce(x^3 + y^3 == 9 && x > 0, {x, y}, Integers)
(x==1&&y==2)||(x==2&&y==1)
```

A Thue equation with an irreducible cubic form whose polynomial has one real root is solved by Skolem's p-adic method:

```
>> Reduce(x^3 - 2*y^3 == 1, {x, y}, Integers)
(x==-1&&y==-1)||(x==1&&y==0)
```

Two real variables, if the second one occurs with degree 1 in every factor which contains the first one:

```
>> Reduce(x/y<=0, {x,y}, Reals)
(x<0&&y>0)||(x==0&&(y<0||y>0))||(x>0&&y<0)

>> Reduce(x*y>1 && y<x, {x,y}, Reals)
(x<=-1&&y<x)||(x>-1&&x<0&&y<1/x)||(x>1&&y>1/x&&y<x)
```

A product of a power of the variable and an exponential or logarithm over the reals:

```
>> Reduce(Log(x)/x==1/5, x, Reals)
x==E^(-ProductLog(-1/5))||x==E^(-ProductLog(-1,-1/5))
```

A polynomial in `Sin(u)` and `Cos(u)`:

```
>> Reduce(Sin(x)*Cos(x)==1/4, x, Reals)
C(1)∈Integers&&(x==Pi/12+Pi*C(1)||x==5/12*Pi+Pi*C(1))
```

A polynomial system modulo a number:

```
>> Reduce({x^2+1==0, y==x+1}, {x,y}, Modulus->65537)
(x==256&&y==257)||(x==65281&&y==65282)
```

The real solutions of a polynomial plus `Sin` and `Cos` terms lie in a bounded interval:

```
>> Reduce(Cos(x)==x, x, Reals)
x==Root({-#1+Cos(#1)&,0.739085})
```

### Options

* `Backsubstitution` - with `True` a solved variable is given explicitly, even if that repeats a `Root` object; by default it may refer to another variable
* `Cubics`, `Quartics` - return the radicals of a general cubic/quartic instead of `Root` objects
* `GeneratedParameters` - the head of the generated parameters, `C` by default
* `Modulus` - reduce in the residue class ring of the given modulus
* `WorkingPrecision` - the precision the exact result is converted to

```
>> Reduce(x^2==2, x, Modulus->7)
x==3||x==4
```

### Related terms
[Solve](Solve.md), [NSolve](NSolve.md), [Roots](Roots.md), [NRoots](NRoots.md), [Resolve](Resolve.md), [Eliminate](Eliminate.md), [FindInstance](FindInstance.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of Reduce](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Reduce.java#L80)
