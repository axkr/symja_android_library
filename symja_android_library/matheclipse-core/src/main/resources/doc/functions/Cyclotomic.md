## Cyclotomic

```
Cyclotomic(n, x)
```

> returns the Cyclotomic polynomial `C_n(x)`.

See:  
* [Wikipedia - Cyclotomic polynomial](https://en.wikipedia.org/wiki/Cyclotomic_polynomial)

### Examples

```
>> Cyclotomic(25,x)
1+x^5+x^10+x^15+x^20
```
			
The case of the 105-th cyclotomic polynomial is interesting because 105 is the lowest integer that is the product of three distinct odd prime numbers and this polynomial is the first one that has a coefficient other than `1, 0` or `−1`:

```
>> Cyclotomic(105, x) 
1+x+x^2-x^5-x^6-2*x^7-x^8-x^9+x^12+x^13+x^14+x^15+x^16+x^17-x^20-x^22-x^24-x^26-x^28+x^31+x^32+x^33+x^34+x^35+x^36-x^39-x^40-2*x^41-x^42-x^43+x^46+x^47+x^48
```

The values of the cyclotomic polynomials at `2`: [OEIS - A019320](https://oeis.org/A019320)

```
>> Table(Cyclotomic(n, 2), {n, 1, 18})
{1,3,7,5,31,3,127,17,73,11,2047,13,8191,43,151,257,131071,57}
```

The values of the cyclotomic polynomials at `1`: [OEIS - A020500](https://oeis.org/A020500)

```
>> Table(Cyclotomic(n, 1), {n, 1, 20})
{0,2,3,2,5,1,7,2,3,1,11,1,13,1,1,2,17,1,19,1}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Cyclotomic](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L1891) 
