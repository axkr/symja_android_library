package org.matheclipse.core.reflection.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import java.nio.charset.StandardCharsets;
import org.matheclipse.core.basic.Config;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/** The digest types and formats of <code>Hash</code>. */
@Isolated("switches the file access of the JVM on")
public class HashDigestTest extends ExprEvaluatorTestCase {

  /**
   * The sponge with the SHA-3 padding must give the SHA-3 digests of the platform, on every
   * message length around the block boundaries of all four rates.
   */
  @Test
  public void testKeccakSpongeAgainstSha3() {
    for (int length = 0; length <= 300; length++) {
      byte[] message = new byte[length];
      for (int i = 0; i < length; i++) {
        message[i] = (byte) (31 * i + 7);
      }
      assertArrayEquals(DigestUtils.sha3_224(message),
          Hash.keccak(message, 28, Hash.SHA3_PADDING), "SHA3-224 length " + length);
      assertArrayEquals(DigestUtils.sha3_256(message),
          Hash.keccak(message, 32, Hash.SHA3_PADDING), "SHA3-256 length " + length);
      assertArrayEquals(DigestUtils.sha3_384(message),
          Hash.keccak(message, 48, Hash.SHA3_PADDING), "SHA3-384 length " + length);
      assertArrayEquals(DigestUtils.sha3_512(message),
          Hash.keccak(message, 64, Hash.SHA3_PADDING), "SHA3-512 length " + length);
    }
  }

  /** Messages across the read buffer of 8192 bytes, through a stream. */
  @Test
  public void testKeccakStreamAcrossBuffers() throws java.io.IOException {
    for (int length : new int[] {8191, 8192, 8193, 20000}) {
      byte[] message = new byte[length];
      for (int i = 0; i < length; i++) {
        message[i] = (byte) (13 * i + 5);
      }
      assertArrayEquals(DigestUtils.sha3_256(message),
          Hash.keccak(new java.io.ByteArrayInputStream(message), 32, Hash.SHA3_PADDING),
          "SHA3-256 length " + length);
    }
  }

  @Test
  public void testKeccakEmptyMessage() {
    // the published Keccak-256 digest of the empty message
    assertEquals("c5d2460186f7233c927e7db2dcc703c0e500b653ca82273b7bfad8045d85a470",
        Hex.encodeHexString(Hash.keccak(new byte[0], 32, Hash.KECCAK_PADDING)));
  }

  @Test
  public void testDigestTypes() {
    byte[] symja = "symja".getBytes(StandardCharsets.UTF_8);
    check("Hash(\"symja\", \"SHA224\", \"HexString\")", //
        "3577cbc94a67df6a29dc81def85b4af08649ea2427e520015f402b31");
    assertEquals("3577cbc94a67df6a29dc81def85b4af08649ea2427e520015f402b31",
        new DigestUtils("SHA-224").digestAsHex(symja));
    check("Hash(\"symja\", \"SHA256SHA256\", \"HexString\")", //
        "4445796f0f8e31ff2694fcfb552b1ed498cb3e18f54fa009848039da6d847828");
    assertEquals("4445796f0f8e31ff2694fcfb552b1ed498cb3e18f54fa009848039da6d847828",
        Hex.encodeHexString(DigestUtils.sha256(DigestUtils.sha256(symja))));
    check("Hash(\"symja\", \"Keccak256\", \"HexString\")", //
        "04b8e3278298433a05a8bfaf39f7cce1853ad0b63080cfeca8da13d14a313d9c");
    check("Hash(\"symja\", \"Keccak384\", \"Base64Encoding\")", //
        "CQt4y581RAXMTJqafA24u7z+7Ar0/CLewWt1hYhUX71c+On2PdRETeKFS5SRnoNN");
    check("Hash(ByteArray({0, 255, 16}), \"Keccak224\", \"HexString\")", //
        "4a553aafb6d103e52747ffb702c23c74fa66cf7a7c4e2b8be835cf08");
    check("Hash(\"symja\", \"Adler32\")", //
        "111411749");
    check("Hash(\"symja\", \"Adler32\")==FromDigits(Hash(\"symja\", \"Adler32\", \"HexString\"), 16)", //
        "True");
  }

  /** The published test vectors of RFC 1320 and of the RIPEMD-160 authors. */
  @Test
  public void testMd4Ripemd160Vectors() throws java.io.IOException {
    String digits = "1234567890".repeat(8);
    String[][] md4 = {{"", "31d6cfe0d16ae931b73c59d7e0c089c0"},
        {"abc", "a448017aaf21d8525fc10ae87aa6729d"},
        {"message digest", "d9130a8164549fe818874806e1c7014b"},
        {digits, "e33b4ddc9c38f2199c3e7b164fcc0536"}};
    for (String[] v : md4) {
      assertEquals(v[1], Hex.encodeHexString(
          Hash.md4(new java.io.ByteArrayInputStream(v[0].getBytes(StandardCharsets.US_ASCII)))),
          "MD4 " + v[0]);
    }
    String[][] ripemd = {{"", "9c1185a5c5e9fc54612808977ee8f548b2258d31"},
        {"abc", "8eb208f7e05d987a9b044a8e98c6b087f15a0bfc"},
        {"message digest", "5d0689ef49d2fae572b881b123a85ffa21595f36"},
        {digits, "9b752e45573d4b39f4dbd3323cab82bf63326bfb"}};
    for (String[] v : ripemd) {
      assertEquals(v[1],
          Hex.encodeHexString(Hash.ripemd160(
              new java.io.ByteArrayInputStream(v[0].getBytes(StandardCharsets.US_ASCII)))),
          "RIPEMD160 " + v[0]);
    }
    check("Hash(\"symja\", \"RIPEMD160SHA256\", \"HexString\")==" //
        + "Hash(Hash(\"symja\", \"SHA256\", \"ByteArray\"), \"RIPEMD160\", \"HexString\")", //
        "True");
  }

  @Test
  public void testTypeNames() {
    // the type names are case-sensitive
    // Hash: sha256 is not a valid Hash specification.
    check("Hash(\"symja\", \"sha256\")", //
        "Hash(symja,sha256)");
    check("Check(Hash(\"symja\", \"SHA-256\"), failed, Hash::invhash)", //
        "failed");
    // any other expression is hashed too
    check("Head(Hash(x + y, \"SHA256\"))", //
        "Integer");
    // by its serialization, which is not the bytes of a string
    check("Hash(12345, \"CRC32\", \"HexString\")==Hash(\"12345\", \"CRC32\", \"HexString\")", //
        "False");
    check("Hash({\"b\"}, \"MD5\")==Hash({b}, \"MD5\")", //
        "False");
    check("Hash(f(b, 2/3), \"SHA256\")==Hash(f(b, 2/3), \"SHA256\")", //
        "True");
  }

  @Test
  public void testFileHashTypeName() {
    boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
    try {
      // FileHash: md5 is not a known type of hash.
      check("Check(FileHash(StringToStream(\"hash me\"), \"md5\"), failed, FileHash::hshtype)", //
          "failed");
      check("FileHash(StringToStream(\"hash me\"), \"MD5\")==Hash(\"hash me\", \"MD5\")", //
          "True");
    } finally {
      Config.FILESYSTEM_ENABLED = fileSystemEnabled;
    }
  }

  @Test
  public void testFormats() {
    // the bytes of the digest in reverse order
    check("Hash(\"symja\", \"CRC32\", \"HexString\")", //
        "8bcf0884");
    check("Hash(\"symja\", \"CRC32\", \"HexStringLittleEndian\")", //
        "8408cf8b");
    check("Hash(\"symja\", \"SHA\", \"Base64Encoding\")", //
        "HtYHHzinJifY5joPNf2KR4NeJiQ=");
    check("BaseDecode(Hash(\"symja\", \"SHA\", \"Base64Encoding\")) == Hash(\"symja\", \"SHA\", \"ByteArray\")", //
        "True");
    // the 8 bytes of the expression hash
    check("StringLength(Hash({1, 2}, \"Expression\", \"HexStringLittleEndian\"))", //
        "16");
    check("StringLength(Hash({1, 2}, \"Expression\", \"Base64Encoding\"))", //
        "12");
    // the decimal and base-36 strings are padded to the widest value of the digest
    check("StringLength(Hash({1, 2}, \"Expression\", \"DecimalString\"))", //
        "20");
    check("StringLength(Hash({1, 2}, \"Expression\", \"Base36String\"))", //
        "13");
    // the CRC32 of "rhombus" is 388722
    check("Hash(\"rhombus\", \"CRC32\", \"Base36String\")", //
        "0008bxu");
    check("Hash(\"rhombus\", \"CRC32\", \"DecimalString\")", //
        "0000388722");
    // the 4 bytes of a checksum, big-endian
    check("Normal(Hash(\"symja\", \"Adler32\", \"ByteArray\"))", //
        "{6,164,2,37}");
  }
}
