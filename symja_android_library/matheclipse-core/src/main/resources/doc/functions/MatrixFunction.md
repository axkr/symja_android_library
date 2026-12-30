## MatrixFunction

```
MatrixFunction(function-head, matrix)
```

> computes the matrix function of the `matrix`.
 
See
* [Wikipedia - Analytic function of a matrix](https://en.wikipedia.org/wiki/Analytic_function_of_a_matrix)
* [Wikipedia - Matrix exponential](https://en.wikipedia.org/wiki/Matrix_exponential)

### Examples

An example from Wikipedia:

```
>> mf=MatrixFunction(Gamma, {{1,3},{2,1}})
{{1/2*(Gamma(1-Sqrt(6))+Gamma(1+Sqrt(6))),1/2*Sqrt(3/2)*(-Gamma(1-Sqrt(6))+Gamma(1+Sqrt(6)))},{(-Gamma(1-Sqrt(6))+Gamma(1+Sqrt(6)))/Sqrt(6),1/2*(Gamma(1-Sqrt(6))+Gamma(1+Sqrt(6)))}}

>> N(mf)
{{2.81144,0.407999},{0.271999,2.81144}}
```

A matrix with fewer eigenvectors than rows:

```
>> MatrixFunction(Log, {{5.0,1.0,0},{-1,3,0},{0,1,4}})
{{1.63629,0.25,0.0},{-0.25,1.13629,0.0},{0.03125,0.28125,1.38629}}
```

### Related terms 
[JordanDecomposition](JordanDecomposition.md), [MatrixExp](MatrixExp.md), [MatrixLog](MatrixLog.md), [SchurDecomposition](SchurDecomposition.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MatrixFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/MatrixFunction.java#L42)
