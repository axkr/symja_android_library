## VerifyDigitalSignature

```
VerifyDigitalSignature({expr, signature}, publicKey)
```

> gives `True` if `signature` is a signature of `expr` made with the private key of the RSA `publicKey`, and `False` otherwise.

See
* [Wikipedia - Digital signature](https://en.wikipedia.org/wiki/Digital_signature)

### Examples

```
>> p = GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>);

>> sig = GenerateDigitalSignature({u, v}, p["PrivateKey"]);

>> {VerifyDigitalSignature({{u, v}, sig}, p["PublicKey"]), VerifyDigitalSignature({{u, w}, sig}, p["PublicKey"])}
{True,False}
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [Encrypt](Encrypt.md), [Decrypt](Decrypt.md), [GenerateDigitalSignature](GenerateDigitalSignature.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of VerifyDigitalSignature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java#L501)
