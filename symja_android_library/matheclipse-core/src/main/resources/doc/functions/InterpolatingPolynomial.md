## InterpolatingPolynomial

```
InterpolatingPolynomial(data-list, symbol)
```

> get the polynomial representation for the given `data-list`.

```
InterpolatingPolynomial(data-list, symbol, Modulus -> m)
```

> gives the interpolating polynomial modulo the prime `p` in the Newton form, with the abscissas and the divided differences reduced to `[0, p)`. The abscissas must be integers or fractions whose denominators are not multiples of `p`, and no two of them may be equal modulo `p`; the values and derivatives (`{{x0}, f0, f0', ...}`) must be exact: rational ones are reduced modulo `p`, symbolic ones are kept with their polynomial coefficients reduced. A number in place of the variable is put into the Newton form.

Newton polynomial interpolation, is the interpolation polynomial for a given set of data points in the Newton form. The Newton polynomial is sometimes called Newton's divided differences interpolation polynomial because the coefficients of the polynomial are calculated using divided differences.

See:  
* [Wikipedia - Newton Polynomial](https://en.wikipedia.org/wiki/Newton_polynomial) 

### Examples

```
>> InterpolatingPolynomial({{1,7},{3,11},{5,27}},x)
7+(2+3/2*(-3+x))*(-1+x)

>> InterpolatingPolynomial({{2,9},{5,1},{6,4}}, x, Modulus->13)
9+(6+9*(-5+x))*(-2+x)
```

The cake numbers, the largest number of pieces after `n - 1` plane cuts, are a polynomial of degree 3, so four values determine all of them: [OEIS - A000125](https://oeis.org/A000125)

```
>> InterpolatingPolynomial({1, 2, 4, 8}, n) /. n -> Range(12)
{1,2,4,8,15,26,42,64,93,130,176,232}
```
 
### Related terms 
[InterpolatingFunction](InterpolatingFunction.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of InterpolatingPolynomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/InterpolatingPolynomial.java#L65)
