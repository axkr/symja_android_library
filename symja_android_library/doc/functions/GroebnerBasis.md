## GroebnerBasis

```
GroebnerBasis({polynomial-list},{variable-list})
```

> returns a Gröbner basis for the `polynomial-list` and `variable-list`.

Symbols which are not in the `variable-list` are variables ranked below the listed ones, so the basis also holds the relations among them; a part free of the variables which is no polynomial, like `Sqrt(a)` or `Sin(a)`, is a variable of its own, ranked just above its parameter. With the option `CoefficientDomain -> RationalFunctions` such symbols are coefficients instead, and the basis is computed over the rational functions in them.
 
See:
* [Wikipedia - Gröbner basis](https://en.wikipedia.org/wiki/Gröbner_basis)

### Examples

```
>> GroebnerBasis({x*y-2*y, 2*y^2-x^2}, {y, x})
{-2*x^2+x^3,-2*y+x*y,-x^2+2*y^2}

>> GroebnerBasis({x*y-2*y, 2*y^2-x^2}, {x, y})
{-2*y+y^3,-2*y+x*y,x^2-2*y^2}

>> GroebnerBasis({b^3 - y, y - 1}, {y})
{-1+b^3,-1+y}

>> GroebnerBasis({b^3 - y, y - 1}, {y}, CoefficientDomain -> RationalFunctions)
{1}
```

With `Modulus -> p` the basis is computed over `GF(p)`, monic, with coefficients `0 ... p-1`. For a prime `p` below `2^31` and the orders `Lexicographic`, `DegreeLexicographic` and `DegreeReverseLexicographic` this is done by the F4 algorithm (Faugère): every round reduces all critical pairs of the lowest degree together as one sparse matrix modulo `p`. A zero-dimensional ideal gets its lexicographic basis from the degree reverse lexicographic one by the conversion of Faugère, Gianni, Lazard and Mora (FGLM), modulo `p` directly and over the rationals by a lift over many primes, which is certified exactly.

```
>> GroebnerBasis({x^3 - 2*x*y, x^2*y - 2*y^2 + x}, {x, y}, MonomialOrder -> DegreeReverseLexicographic, Modulus -> 31991)
{15995*x+y^2,x*y,x^2}

>> GroebnerBasis({x^2 + y^2 + z^2 - 4, x*y*z - 1, x + y - z}, {x, y, z}, Modulus -> 32003)
{32002+32001*z+z^3,32001+y^2+32002*y*z+z^2,x+y+32002*z}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GroebnerBasis](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L2811)
