package org.matheclipse.core.reflection.system;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.zip.Adler32;
import java.util.zip.CRC32;
import java.util.zip.Checksum;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.CloseShieldInputStream;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.WL;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.FileExpr;
import org.matheclipse.core.expression.data.InputStreamExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;

public class Hash extends AbstractFunctionEvaluator {

  public static BigInteger hash(ByteArrayExpr data, String algorithmInput)
      throws IOException, NoSuchAlgorithmException {
    InputStream newInputStream = new ByteArrayInputStream(data.toData());
    return hash(newInputStream, algorithmInput);
  }

  public static BigInteger hash(FileExpr path, String algorithmInput)
      throws IOException, NoSuchAlgorithmException {
    try (InputStream newInputStream = Files.newInputStream(path.toData().toPath())) {
      return hash(newInputStream, algorithmInput);
    }
  }

  public static BigInteger hash(InputStream inputStream, String algorithmInput)
      throws IOException, NoSuchAlgorithmException {
    byte[] digest = hashBytes(inputStream, algorithmInput);
    return digest == null ? null : new BigInteger(1, digest);
  }

  /**
   * The digest itself, rather than the number it spells.
   *
   * <p>
   * A digest is a fixed number of bytes and may begin with a zero one, which reading it as a number
   * throws away. Anything which has to hand the digest on as it stands - a WebSocket handshake
   * answers with its Base64 - needs the bytes.
   */
  public static byte[] hashBytes(InputStream inputStream, String algorithmInput)
      throws IOException, NoSuchAlgorithmException {
    // the type names are case-sensitive
    // CRC32 and Adler32 (java.util.zip): 4 bytes, big-endian
    if ("CRC32".equals(algorithmInput) || "Adler32".equals(algorithmInput)) {
      Checksum checksum = "CRC32".equals(algorithmInput) ? new CRC32() : new Adler32();
      try (InputStream is = inputStream) {
        byte[] buffer = new byte[8192]; // 8KB Buffer
        int bytesRead;
        while ((bytesRead = is.read(buffer)) != -1) {
          checksum.update(buffer, 0, bytesRead);
        }
      }
      long value = checksum.getValue();
      return new byte[] {(byte) (value >>> 24), (byte) (value >>> 16), (byte) (value >>> 8),
          (byte) value};
    }

    try (InputStream is = inputStream) {
      byte[] buffer;
      switch (algorithmInput) {
        case "SHA224":
          buffer = DigestUtils.digest(MessageDigest.getInstance("SHA-224"), is);
          break;
        case "SHA256SHA256":
          buffer = DigestUtils.sha256(DigestUtils.sha256(is));
          break;
        case "Keccak224":
          buffer = keccak(is, 28, KECCAK_PADDING);
          break;
        case "Keccak256":
          buffer = keccak(is, 32, KECCAK_PADDING);
          break;
        case "Keccak384":
          buffer = keccak(is, 48, KECCAK_PADDING);
          break;
        case "Keccak512":
          buffer = keccak(is, 64, KECCAK_PADDING);
          break;
        case "MD2":
          buffer = DigestUtils.md2(is);
          break;
        case "MD4":
          buffer = md4(is);
          break;
        case "RIPEMD160":
          buffer = ripemd160(is);
          break;
        case "RIPEMD160SHA256":
          buffer = ripemd160(new ByteArrayInputStream(DigestUtils.sha256(is)));
          break;
        case "MD5":
          buffer = DigestUtils.md5(is);
          break;
        case "SHA":
        case "SHA1":
          buffer = DigestUtils.sha1(is);
          break;
        case "SHA384":
          buffer = DigestUtils.sha384(is);
          break;
        case "SHA256":
          buffer = DigestUtils.sha256(is);
          break;
        case "SHA512":
          buffer = DigestUtils.sha512(is);
          break;
        case "SHA3-224":
          buffer = DigestUtils.sha3_224(is);
          break;
        case "SHA3-256":
          buffer = DigestUtils.sha3_256(is);
          break;
        case "SHA3-384":
          buffer = DigestUtils.sha3_384(is);
          break;
        case "SHA3-512":
          buffer = DigestUtils.sha3_512(is);
          break;
        default:
          throw new NoSuchAlgorithmException("Unsupported algorithm: " + algorithmInput);
      }
      return buffer;
    }
  }

  /** The domain padding byte of the original Keccak submission. */
  static final int KECCAK_PADDING = 0x01;

  /** The domain padding byte of SHA-3 (FIPS 202). */
  static final int SHA3_PADDING = 0x06;

  private static final long[] KECCAK_ROUND_CONSTANTS = {0x0000000000000001L, 0x0000000000008082L,
      0x800000000000808aL, 0x8000000080008000L, 0x000000000000808bL, 0x0000000080000001L,
      0x8000000080008081L, 0x8000000000008009L, 0x000000000000008aL, 0x0000000000000088L,
      0x0000000080008009L, 0x000000008000000aL, 0x000000008000808bL, 0x800000000000008bL,
      0x8000000000008089L, 0x8000000000008003L, 0x8000000000008002L, 0x8000000000000080L,
      0x000000000000800aL, 0x800000008000000aL, 0x8000000080008081L, 0x8000000000008080L,
      0x0000000080000001L, 0x8000000080008008L};

  /** The rotation of each lane in the order the pi step visits them. */
  private static final int[] KECCAK_ROTATIONS =
      {1, 3, 6, 10, 15, 21, 28, 36, 45, 55, 2, 14, 27, 41, 56, 8, 25, 43, 62, 18, 39, 61, 20, 44};

  /** The lanes in the order the pi step visits them. */
  private static final int[] KECCAK_PI_LANES =
      {10, 7, 11, 17, 18, 3, 5, 16, 8, 21, 24, 4, 15, 23, 19, 13, 12, 2, 20, 14, 22, 9, 6, 1};

  /** The permutation Keccak-f[1600] on the 25 lanes of the state. */
  private static void keccakF(long[] state) {
    long[] columns = new long[5];
    for (int round = 0; round < 24; round++) {
      // theta
      for (int i = 0; i < 5; i++) {
        columns[i] = state[i] ^ state[i + 5] ^ state[i + 10] ^ state[i + 15] ^ state[i + 20];
      }
      for (int i = 0; i < 5; i++) {
        long t = columns[(i + 4) % 5] ^ Long.rotateLeft(columns[(i + 1) % 5], 1);
        for (int j = 0; j < 25; j += 5) {
          state[j + i] ^= t;
        }
      }
      // rho and pi
      long t = state[1];
      for (int i = 0; i < 24; i++) {
        int lane = KECCAK_PI_LANES[i];
        long next = state[lane];
        state[lane] = Long.rotateLeft(t, KECCAK_ROTATIONS[i]);
        t = next;
      }
      // chi
      for (int j = 0; j < 25; j += 5) {
        for (int i = 0; i < 5; i++) {
          columns[i] = state[j + i];
        }
        for (int i = 0; i < 5; i++) {
          state[j + i] ^= ~columns[(i + 1) % 5] & columns[(i + 2) % 5];
        }
      }
      // iota
      state[0] ^= KECCAK_ROUND_CONSTANTS[round];
    }
  }

  /**
   * The Keccak sponge with a digest of <code>digestLength</code> bytes and the capacity of twice
   * that: <code>padding</code> {@link #KECCAK_PADDING} gives the Keccak hashes,
   * {@link #SHA3_PADDING} the SHA-3 hashes.
   */
  static byte[] keccak(byte[] message, int digestLength, int padding) {
    try {
      return keccak(new ByteArrayInputStream(message), digestLength, padding);
    } catch (IOException e) {
      // a byte array stream doesn't fail
      throw new java.io.UncheckedIOException(e);
    }
  }

  /** The Keccak sponge over the bytes of <code>input</code>, read block by block. */
  static byte[] keccak(InputStream input, int digestLength, int padding) throws IOException {
    final int rate = 200 - 2 * digestLength;
    long[] state = new long[25];
    int position = 0;
    byte[] buffer = new byte[8192];
    int bytesRead;
    while ((bytesRead = input.read(buffer)) != -1) {
      for (int i = 0; i < bytesRead; i++) {
        state[position >>> 3] ^= (buffer[i] & 0xFFL) << ((position & 7) << 3);
        if (++position == rate) {
          keccakF(state);
          position = 0;
        }
      }
    }
    state[position >>> 3] ^= (long) padding << ((position & 7) << 3);
    state[(rate - 1) >>> 3] ^= 0x80L << (((rate - 1) & 7) << 3);
    keccakF(state);
    byte[] digest = new byte[digestLength];
    for (int i = 0; i < digestLength; i++) {
      digest[i] = (byte) (state[i >>> 3] >>> ((i & 7) << 3));
    }
    return digest;
  }

  /** A compression function on the 32-bit state words and one block of 16 little-endian words. */
  private interface BlockCompression {
    void compress(int[] state, int[] block);
  }

  /**
   * The Merkle-Damgard construction of MD4 and RIPEMD-160: 64-byte blocks read as little-endian
   * words, the message padded with the byte <code>0x80</code>, zeros and its length in bits as a
   * little-endian 64-bit number; the digest is the final state, little-endian.
   */
  private static byte[] littleEndianDigest(InputStream input, int[] state,
      BlockCompression compression) throws IOException {
    byte[] block = new byte[64];
    int[] words = new int[16];
    int fill = 0;
    long length = 0;
    byte[] buffer = new byte[8192];
    int bytesRead;
    while ((bytesRead = input.read(buffer)) != -1) {
      for (int i = 0; i < bytesRead; i++) {
        block[fill++] = buffer[i];
        if (fill == 64) {
          compressBlock(state, block, words, compression);
          fill = 0;
        }
      }
      length += bytesRead;
    }
    block[fill++] = (byte) 0x80;
    if (fill > 56) {
      java.util.Arrays.fill(block, fill, 64, (byte) 0);
      compressBlock(state, block, words, compression);
      fill = 0;
    }
    java.util.Arrays.fill(block, fill, 56, (byte) 0);
    long bits = length << 3;
    for (int i = 0; i < 8; i++) {
      block[56 + i] = (byte) (bits >>> (8 * i));
    }
    compressBlock(state, block, words, compression);
    byte[] digest = new byte[4 * state.length];
    for (int i = 0; i < digest.length; i++) {
      digest[i] = (byte) (state[i >>> 2] >>> ((i & 3) << 3));
    }
    return digest;
  }

  private static void compressBlock(int[] state, byte[] block, int[] words,
      BlockCompression compression) {
    for (int i = 0; i < 16; i++) {
      words[i] = (block[4 * i] & 0xFF) | (block[4 * i + 1] & 0xFF) << 8
          | (block[4 * i + 2] & 0xFF) << 16 | (block[4 * i + 3] & 0xFF) << 24;
    }
    compression.compress(state, words);
  }

  /** The word order of the second and third round of MD4. */
  private static final int[][] MD4_ORDER =
      {{0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15},
          {0, 4, 8, 12, 1, 5, 9, 13, 2, 6, 10, 14, 3, 7, 11, 15},
          {0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15}};

  private static final int[][] MD4_SHIFTS = {{3, 7, 11, 19}, {3, 5, 9, 13}, {3, 9, 11, 15}};

  private static final int[] MD4_CONSTANTS = {0, 0x5A827999, 0x6ED9EBA1};

  /** MD4 (RFC 1320), 16 bytes. */
  static byte[] md4(InputStream input) throws IOException {
    int[] state = {0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476};
    return littleEndianDigest(input, state, (h, x) -> {
      int a = h[0];
      int b = h[1];
      int c = h[2];
      int d = h[3];
      for (int round = 0; round < 3; round++) {
        for (int i = 0; i < 16; i++) {
          int f;
          switch (round) {
            case 0:
              f = (b & c) | (~b & d);
              break;
            case 1:
              f = (b & c) | (b & d) | (c & d);
              break;
            default:
              f = b ^ c ^ d;
          }
          int t = Integer.rotateLeft(
              a + f + x[MD4_ORDER[round][i]] + MD4_CONSTANTS[round], MD4_SHIFTS[round][i & 3]);
          a = d;
          d = c;
          c = b;
          b = t;
        }
      }
      h[0] += a;
      h[1] += b;
      h[2] += c;
      h[3] += d;
    });
  }

  /** The word order of the left line of RIPEMD-160. */
  private static final int[] RIPEMD_LEFT_ORDER = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13,
      14, 15, 7, 4, 13, 1, 10, 6, 15, 3, 12, 0, 9, 5, 2, 14, 11, 8, 3, 10, 14, 4, 9, 15, 8, 1, 2,
      7, 0, 6, 13, 11, 5, 12, 1, 9, 11, 10, 0, 8, 12, 4, 13, 3, 7, 15, 14, 5, 6, 2, 4, 0, 5, 9, 7,
      12, 2, 10, 14, 1, 3, 8, 11, 6, 15, 13};

  /** The word order of the right line of RIPEMD-160. */
  private static final int[] RIPEMD_RIGHT_ORDER = {5, 14, 7, 0, 9, 2, 11, 4, 13, 6, 15, 8, 1,
      10, 3, 12, 6, 11, 3, 7, 0, 13, 5, 10, 14, 15, 8, 12, 4, 9, 1, 2, 15, 5, 1, 3, 7, 14, 6, 9,
      11, 8, 12, 2, 10, 0, 4, 13, 8, 6, 4, 1, 3, 11, 15, 0, 5, 12, 2, 13, 9, 7, 10, 14, 12, 15, 10,
      4, 1, 5, 8, 7, 6, 2, 13, 14, 0, 3, 9, 11};

  /** The rotations of the left line of RIPEMD-160. */
  private static final int[] RIPEMD_LEFT_SHIFTS = {11, 14, 15, 12, 5, 8, 7, 9, 11, 13, 14, 15, 6,
      7, 9, 8, 7, 6, 8, 13, 11, 9, 7, 15, 7, 12, 15, 9, 11, 7, 13, 12, 11, 13, 6, 7, 14, 9, 13, 15,
      14, 8, 13, 6, 5, 12, 7, 5, 11, 12, 14, 15, 14, 15, 9, 8, 9, 14, 5, 6, 8, 6, 5, 12, 9, 15, 5,
      11, 6, 8, 13, 12, 5, 12, 13, 14, 11, 8, 5, 6};

  /** The rotations of the right line of RIPEMD-160. */
  private static final int[] RIPEMD_RIGHT_SHIFTS = {8, 9, 9, 11, 13, 15, 15, 5, 7, 7, 8, 11, 14,
      14, 12, 6, 9, 13, 15, 7, 12, 8, 9, 11, 7, 7, 12, 7, 6, 15, 13, 11, 9, 7, 15, 11, 8, 6, 6, 14,
      12, 13, 5, 14, 13, 13, 7, 5, 15, 5, 8, 11, 14, 14, 6, 14, 6, 9, 12, 9, 12, 5, 15, 8, 8, 5, 12,
      9, 12, 5, 14, 6, 8, 13, 6, 5, 15, 13, 11, 11};

  private static final int[] RIPEMD_LEFT_CONSTANTS =
      {0, 0x5A827999, 0x6ED9EBA1, 0x8F1BBCDC, 0xA953FD4E};

  private static final int[] RIPEMD_RIGHT_CONSTANTS =
      {0x50A28BE6, 0x5C4DD124, 0x6D703EF3, 0x7A6D76E9, 0};

  /** The boolean function of the 16 steps of <code>round</code> of RIPEMD-160. */
  private static int ripemdFunction(int round, int x, int y, int z) {
    switch (round) {
      case 0:
        return x ^ y ^ z;
      case 1:
        return (x & y) | (~x & z);
      case 2:
        return (x | ~y) ^ z;
      case 3:
        return (x & z) | (y & ~z);
      default:
        return x ^ (y | ~z);
    }
  }

  /** RIPEMD-160, 20 bytes. */
  static byte[] ripemd160(InputStream input) throws IOException {
    int[] state = {0x67452301, 0xEFCDAB89, 0x98BADCFE, 0x10325476, 0xC3D2E1F0};
    return littleEndianDigest(input, state, (h, x) -> {
      int al = h[0], bl = h[1], cl = h[2], dl = h[3], el = h[4];
      int ar = al, br = bl, cr = cl, dr = dl, er = el;
      for (int j = 0; j < 80; j++) {
        int round = j >>> 4;
        int t = Integer.rotateLeft(al + ripemdFunction(round, bl, cl, dl)
            + x[RIPEMD_LEFT_ORDER[j]] + RIPEMD_LEFT_CONSTANTS[round], RIPEMD_LEFT_SHIFTS[j]) + el;
        al = el;
        el = dl;
        dl = Integer.rotateLeft(cl, 10);
        cl = bl;
        bl = t;
        t = Integer.rotateLeft(ar + ripemdFunction(4 - round, br, cr, dr)
            + x[RIPEMD_RIGHT_ORDER[j]] + RIPEMD_RIGHT_CONSTANTS[round], RIPEMD_RIGHT_SHIFTS[j])
            + er;
        ar = er;
        er = dr;
        dr = Integer.rotateLeft(cr, 10);
        cr = br;
        br = t;
      }
      int t = h[1] + cl + dr;
      h[1] = h[2] + dl + er;
      h[2] = h[3] + el + ar;
      h[3] = h[4] + al + br;
      h[4] = h[0] + bl + cr;
      h[0] = t;
    });
  }

  public static BigInteger hash(InputStreamExpr stream, String algorithmInput)
      throws IOException, NoSuchAlgorithmException {
    InputStream newInputStream = stream.toData();
    return hash(newInputStream, algorithmInput);
  }

  public Hash() {}

  /**
   * The digest, written the way the second-or-third argument asks for it.
   *
   * <p>
   * The formats: an integer by default, a decimal or hexadecimal string zero-padded to the width of
   * the digest (the hexadecimal one also with the bytes in reverse order), a base-36 string, the
   * Base64 encoding of the bytes, or the raw bytes.
   */
  private static IExpr formatHash(byte[] digest, String format) {
    BigInteger value = new BigInteger(1, digest);
    switch (format) {
      case "Integer":
        return F.ZZ(value);
      case "DecimalString":
        // the widest decimal a digest of this many bytes can reach
        int decimalDigits = new BigInteger(1, fullBytes(digest.length)).toString().length();
        return F.$str(padLeft(value.toString(), decimalDigits));
      case "HexString":
        return F.$str(padLeft(value.toString(16), digest.length * 2));
      case "HexStringLittleEndian":
        byte[] reversed = new byte[digest.length];
        for (int i = 0; i < digest.length; i++) {
          reversed[i] = digest[digest.length - 1 - i];
        }
        return F.$str(padLeft(new BigInteger(1, reversed).toString(16), digest.length * 2));
      case "Base64Encoding":
        return F.$str(java.util.Base64.getEncoder().encodeToString(digest));
      case "Base36String":
        int base36Digits = new BigInteger(1, fullBytes(digest.length)).toString(36).length();
        return F.$str(padLeft(value.toString(36), base36Digits));
      case "ByteArray":
        return ByteArrayExpr.newInstance(digest);
      default:
        return F.NIL;
    }
  }

  private static byte[] fullBytes(int length) {
    byte[] max = new byte[length];
    java.util.Arrays.fill(max, (byte) 0xFF);
    return max;
  }

  private static String padLeft(String digits, int width) {
    if (digits.length() >= width) {
      return digits;
    }
    StringBuilder buf = new StringBuilder(width);
    for (int i = digits.length(); i < width; i++) {
      buf.append('0');
    }
    return buf.append(digits).toString();
  }

  /**
   * An input stream over the bytes of a string, a byte array, a file or a stream; any other
   * expression is hashed by its WXF serialization, which neither depends on how symbols are printed
   * nor coincides with the bytes of a string.
   */
  private static InputStream openStream(IExpr arg1) throws IOException {
    if (arg1 instanceof IStringX) {
      return IOUtils.toInputStream(arg1.toString(), StandardCharsets.UTF_8);
    }
    if (arg1 instanceof ByteArrayExpr) {
      return new ByteArrayInputStream(((ByteArrayExpr) arg1).toData());
    }
    if (arg1 instanceof FileExpr) {
      return Files.newInputStream(((FileExpr) arg1).toData().toPath());
    }
    if (arg1 instanceof InputStreamExpr) {
      // the stream belongs to the caller and stays open
      return CloseShieldInputStream.wrap(((InputStreamExpr) arg1).toData());
    }
    return new ByteArrayInputStream(WL.serialize(arg1));
  }

  /** Distribute the 32 bits of a hash code over 64 bits (the finalizer of SplitMix64). */
  private static long spread(int hashCode) {
    return mix64((hashCode & 0xFFFFFFFFL) + 0x9E3779B97F4A7C15L);
  }

  /** The finalizer of SplitMix64. */
  private static long mix64(long z) {
    z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
    z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
    return z ^ (z >>> 31);
  }

  /**
   * A 64-bit hash of the whole structure of <code>expr</code>: the head and every argument, and for
   * an association every key and value. {@link Object#hashCode()} of a large expression looks at
   * part of it only, which is right for hash tables but makes two lists which differ in a late
   * element hash alike - and a program which keys a cache on the hash of a list then mistakes one
   * for the other.
   */
  public static long expressionHash(IExpr expr) {
    if (expr.isAssociation()) {
      IAssociation association = (IAssociation) expr;
      long h = 0x243F6A8885A308D3L;
      for (int i = 1; i < association.size(); i++) {
        h = mix64(h * 0x100000001B3L ^ expressionHash(association.getRule(i)));
      }
      return h;
    }
    if (expr instanceof IAST) {
      IAST ast = (IAST) expr;
      long h = mix64(0x13198A2E03707344L ^ expressionHash(ast.head()));
      for (int i = 1; i < ast.size(); i++) {
        h = mix64(h * 0x100000001B3L ^ expressionHash(ast.get(i)));
      }
      return mix64(h ^ ast.argSize());
    }
    return spread(expr.hashCode());
  }

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (!Config.FILESYSTEM_ENABLED && (arg1 instanceof FileExpr || arg1 instanceof InputStreamExpr)) {
      // Only what is read from the system is refused; an expression is hashed in memory.
      // The operation `1` is not allowed in sandbox mode.
      return Errors.printMessage(S.Hash, "sandbox", F.List(S.Hash));
    }
    String algorithm = "Expression";
    if (ast.size() >= 3) {
      IExpr arg2 = ast.arg2();
      if (arg2 instanceof IStringX) {
        algorithm = arg2.toString();
      } else {
        // `1` is not a valid Hash specification.
        return Errors.printMessage(S.Hash, "invhash", F.List(arg2), engine);
      }
    }
    String format = "Integer";
    if (ast.size() >= 4) {
      IExpr arg3 = ast.arg3();
      if (arg3 instanceof IStringX) {
        format = arg3.toString();
      } else {
        // `1` is not a valid Hash specification.
        return Errors.printMessage(S.Hash, "invhash", F.List(arg3), engine);
      }
    }
    if (algorithm.equals("Expression")) {
      // a non-negative 64-bit value, so that the string formats have a fixed width
      long h = expressionHash(arg1);
      byte[] bytes = new byte[8];
      for (int i = 7; i >= 0; i--) {
        bytes[i] = (byte) h;
        h >>>= 8;
      }
      IExpr formatted = formatHash(bytes, format);
      if (formatted.isNIL()) {
        // Invalid hash format `1`.
        return Errors.printMessage(S.Hash, "uform", F.List(F.$str(format)), engine);
      }
      return formatted;
    }
    try (InputStream inputStream = openStream(arg1)) {
      byte[] digest = hashBytes(inputStream, algorithm);
      if (digest == null) {
        return F.NIL;
      }
      IExpr formatted = formatHash(digest, format);
      if (formatted.isNIL()) {
        // Invalid hash format `1`.
        return Errors.printMessage(S.Hash, "uform", F.List(F.$str(format)), engine);
      }
      return formatted;
    } catch (NoSuchAlgorithmException nsae) {
      // `1` is not a valid Hash specification.
      return Errors.printMessage(S.Hash, "invhash", F.List(F.$str(algorithm)), engine);
    } catch (IOException ioe) {
      return Errors.printMessage(S.Hash, ioe, engine);
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_3;
  }

}
