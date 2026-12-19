package org.matheclipse.core.expression;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatArithmeticException;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import com.google.common.math.DoubleMath;

/**
 *
 */
public class NumberUtil {

  /**
   * The value of <code>LogGamma</code> at a pole, where the apfloat library throws an exception.
   *
   * @param aaex the exception of the <code>logGamma</code> function of the apfloat library
   * @return <code>ComplexInfinity</code> at zero and the negative integers, otherwise
   *         {@link F#NIL}
   */
  @AllowNIL
  static IExpr logGammaAtPole(ApfloatArithmeticException aaex) {
    String localizationKey = aaex.getLocalizationKey();
    if ("logGamma.ofZero".equals(localizationKey)
        || "logGamma.ofNegativeInteger".equals(localizationKey)) {
      return F.CInfinity;
    }
    if (Config.SHOW_STACKTRACE) {
      aaex.printStackTrace();
    }
    return F.NIL;
  }
  public static final BigInteger MINUS_ONE = BigInteger.valueOf(-1);

  /**
   * The greatest common divisor of the <i>rational content</i> of two expressions, for use as a
   * ring-level GCD of coefficients which are not themselves rational.
   *
   * <p>
   * Over the ring of constant {@link IExpr} coefficients every non-zero element is a unit, so a GCD
   * is only defined up to units and any consistent choice is sound. What a polynomial GCD engine
   * needs from it is a divisor that divides every coefficient exactly, so that dividing the
   * polynomial by it leaves ring elements: the rational content satisfies that, because
   * <code>2*Sqrt(3)</code> divided by <code>2</code> is exactly <code>Sqrt(3)</code>. Answering
   * <code>1</code> instead, as the previous fallback did, loses the content of a polynomial such as
   * <code>2*x^2+2*Sqrt(3)</code> and leaves the fraction it came from uncancelled.
   *
   * @param a the first expression
   * @param b the second expression
   * @return the {@link IRational} GCD of the rational contents of <code>a</code> and
   *         <code>b</code>, or {@link F#C1} if there is no common rational factor
   */
  public static IExpr rationalContentGCD(IExpr a, IExpr b) {
    IRational contentA = rationalContent(a);
    IRational contentB = rationalContent(b);
    IRational gcd = contentA.isOne() || contentB.isOne() ? F.C1 : contentA.gcd(contentB);
    IExpr restA = withoutRationalContent(a, contentA);
    if (restA.equals(withoutRationalContent(b, contentB))) {
      // The two differ only in their rational factor, so the shared non-rational part divides both:
      // gcd(Sqrt(3), 2*Sqrt(3)) is Sqrt(3), not 1.
      return gcd.isOne() ? restA : restA.times(gcd);
    }
    return gcd.isOne() ? F.C1 : gcd;
  }

  /**
   * The rational factor of <code>expr</code>: the expression itself if it is rational, its first
   * argument if it is a {@link S#Times} with a rational first argument (<code>Times</code> is
   * orderless, so a number sorts to the front), and {@link F#C1} otherwise.
   *
   * @param expr
   * @return the rational content of <code>expr</code>, never <code>null</code>
   */
  private static IRational rationalContent(IExpr expr) {
    if (expr.isRational()) {
      return (IRational) expr;
    }
    if (expr.isTimes() && expr.first().isRational()) {
      return (IRational) expr.first();
    }
    return F.C1;
  }

  /**
   * <code>expr</code> divided by its rational content, i.e. the part {@link #rationalContent(IExpr)}
   * did not return.
   *
   * @param expr
   * @param content the value {@link #rationalContent(IExpr)} returned for <code>expr</code>
   * @return the non-rational part of <code>expr</code>, or {@link F#C1} if there is none
   */
  private static IExpr withoutRationalContent(IExpr expr, IRational content) {
    if (content.isOne()) {
      return expr;
    }
    if (expr.isRational()) {
      return F.C1;
    }
    return ((IAST) expr).rest().oneIdentity1();
  }

  private static boolean[] bad255 = {false, false, true, true, false, true, true, true, true, false,
      true, true, true, true, true, false, false, true, true, false, true, false, true, true, true,
      false, true, true, true, true, false, true, true, true, false, true, false, true, true, true,
      true, true, true, true, true, true, true, true, true, false, true, false, true, true, true,
      false, true, true, true, true, false, true, true, true, false, true, false, true, true, false,
      false, true, true, true, true, true, false, true, true, true, true, false, true, true, false,
      false, true, true, true, true, true, true, true, true, false, true, true, true, true, true,
      false, true, true, true, true, true, false, true, true, true, true, false, true, true, true,
      false, true, true, true, true, false, false, true, true, true, true, true, true, true, true,
      true, true, true, true, true, false, false, true, true, true, true, true, true, true, false,
      false, true, true, true, true, true, false, true, true, false, true, true, true, true, true,
      true, true, true, true, true, true, false, true, true, false, true, false, true, true, false,
      true, true, true, true, true, true, true, true, true, true, true, false, true, true, false,
      true, true, true, true, true, false, false, true, true, true, true, true, true, true, false,
      false, true, true, true, true, true, true, true, true, true, true, true, true, true, false,
      false, true, true, true, true, false, true, true, true, false, true, true, true, true, false,
      true, true, true, true, true, false, true, true, true, true, true, false, true, true, true,
      true, true, true, true, true, false, false, true, true, false, true, true, true, true, false,
      true, true, true, true, true, false, false, true, true, false, true, false, true, true, true,
      false, true, true, true, true, false, true, true, true, false, true, false, true, true, true,
      true, true, true, true, true, true, true, true, true, false, true, false, true, true, true,
      false, true, true, true, true, false, true, true, true, false, true, false, true, true, false,
      false, true, true, true, true, true, false, true, true, true, true, false, true, true, false,
      false, true, true, true, true, true, true, true, true, false, true, true, true, true, true,
      false, true, true, true, true, true, false, true, true, true, true, false, true, true, true,
      false, true, true, true, true, false, false, true, true, true, true, true, true, true, true,
      true, true, true, true, true, false, false, true, true, true, true, true, true, true, false,
      false, true, true, true, true, true, false, true, true, false, true, true, true, true, true,
      true, true, true, true, true, true, false, true, true, false, true, false, true, true, false,
      true, true, true, true, true, true, true, true, true, true, true, false, true, true, false,
      true, true, true, true, true, false, false, true, true, true, true, true, true, true, false,
      false, true, true, true, true, true, true, true, true, true, true, true, true, true, false,
      false, true, true, true, true, false, true, true, true, false, true, true, true, true, false,
      true, true, true, true, true, false, true, true, true, true, true, false, true, true, true,
      true, true, true, true, true, false, false};

  private static int[] start = {1, 3, 1769, 5, 1937, 1741, 7, 1451, 479, 157, 9, 91, 945, 659, 1817,
      11, 1983, 707, 1321, 1211, 1071, 13, 1479, 405, 415, 1501, 1609, 741, 15, 339, 1703, 203, 129,
      1411, 873, 1669, 17, 1715, 1145, 1835, 351, 1251, 887, 1573, 975, 19, 1127, 395, 1855, 1981,
      425, 453, 1105, 653, 327, 21, 287, 93, 713, 1691, 1935, 301, 551, 587, 257, 1277, 23, 763,
      1903, 1075, 1799, 1877, 223, 1437, 1783, 859, 1201, 621, 25, 779, 1727, 573, 471, 1979, 815,
      1293, 825, 363, 159, 1315, 183, 27, 241, 941, 601, 971, 385, 131, 919, 901, 273, 435, 647,
      1493, 95, 29, 1417, 805, 719, 1261, 1177, 1163, 1599, 835, 1367, 315, 1361, 1933, 1977, 747,
      31, 1373, 1079, 1637, 1679, 1581, 1753, 1355, 513, 1539, 1815, 1531, 1647, 205, 505, 1109, 33,
      1379, 521, 1627, 1457, 1901, 1767, 1547, 1471, 1853, 1833, 1349, 559, 1523, 967, 1131, 97, 35,
      1975, 795, 497, 1875, 1191, 1739, 641, 1149, 1385, 133, 529, 845, 1657, 725, 161, 1309, 375,
      37, 463, 1555, 615, 1931, 1343, 445, 937, 1083, 1617, 883, 185, 1515, 225, 1443, 1225, 869,
      1423, 1235, 39, 1973, 769, 259, 489, 1797, 1391, 1485, 1287, 341, 289, 99, 1271, 1701, 1713,
      915, 537, 1781, 1215, 963, 41, 581, 303, 243, 1337, 1899, 353, 1245, 329, 1563, 753, 595,
      1113, 1589, 897, 1667, 407, 635, 785, 1971, 135, 43, 417, 1507, 1929, 731, 207, 275, 1689,
      1397, 1087, 1725, 855, 1851, 1873, 397, 1607, 1813, 481, 163, 567, 101, 1167, 45, 1831, 1205,
      1025, 1021, 1303, 1029, 1135, 1331, 1017, 427, 545, 1181, 1033, 933, 1969, 365, 1255, 1013,
      959, 317, 1751, 187, 47, 1037, 455, 1429, 609, 1571, 1463, 1765, 1009, 685, 679, 821, 1153,
      387, 1897, 1403, 1041, 691, 1927, 811, 673, 227, 137, 1499, 49, 1005, 103, 629, 831, 1091,
      1449, 1477, 1967, 1677, 697, 1045, 737, 1117, 1737, 667, 911, 1325, 473, 437, 1281, 1795,
      1001, 261, 879, 51, 775, 1195, 801, 1635, 759, 165, 1871, 1645, 1049, 245, 703, 1597, 553,
      955, 209, 1779, 1849, 661, 865, 291, 841, 997, 1265, 1965, 1625, 53, 1409, 893, 105, 1925,
      1297, 589, 377, 1579, 929, 1053, 1655, 1829, 305, 1811, 1895, 139, 575, 189, 343, 709, 1711,
      1139, 1095, 277, 993, 1699, 55, 1435, 655, 1491, 1319, 331, 1537, 515, 791, 507, 623, 1229,
      1529, 1963, 1057, 355, 1545, 603, 1615, 1171, 743, 523, 447, 1219, 1239, 1723, 465, 499, 57,
      107, 1121, 989, 951, 229, 1521, 851, 167, 715, 1665, 1923, 1687, 1157, 1553, 1869, 1415, 1749,
      1185, 1763, 649, 1061, 561, 531, 409, 907, 319, 1469, 1961, 59, 1455, 141, 1209, 491, 1249,
      419, 1847, 1893, 399, 211, 985, 1099, 1793, 765, 1513, 1275, 367, 1587, 263, 1365, 1313, 925,
      247, 1371, 1359, 109, 1561, 1291, 191, 61, 1065, 1605, 721, 781, 1735, 875, 1377, 1827, 1353,
      539, 1777, 429, 1959, 1483, 1921, 643, 617, 389, 1809, 947, 889, 981, 1441, 483, 1143, 293,
      817, 749, 1383, 1675, 63, 1347, 169, 827, 1199, 1421, 583, 1259, 1505, 861, 457, 1125, 143,
      1069, 807, 1867, 2047, 2045, 279, 2043, 111, 307, 2041, 597, 1569, 1891, 2039, 1957, 1103,
      1389, 231, 2037, 65, 1341, 727, 837, 977, 2035, 569, 1643, 1633, 547, 439, 1307, 2033, 1709,
      345, 1845, 1919, 637, 1175, 379, 2031, 333, 903, 213, 1697, 797, 1161, 475, 1073, 2029, 921,
      1653, 193, 67, 1623, 1595, 943, 1395, 1721, 2027, 1761, 1955, 1335, 357, 113, 1747, 1497,
      1461, 1791, 771, 2025, 1285, 145, 973, 249, 171, 1825, 611, 265, 1189, 847, 1427, 2023, 1269,
      321, 1475, 1577, 69, 1233, 755, 1223, 1685, 1889, 733, 1865, 2021, 1807, 1107, 1447, 1077,
      1663, 1917, 1129, 1147, 1775, 1613, 1401, 555, 1953, 2019, 631, 1243, 1329, 787, 871, 885,
      449, 1213, 681, 1733, 687, 115, 71, 1301, 2017, 675, 969, 411, 369, 467, 295, 693, 1535, 509,
      233, 517, 401, 1843, 1543, 939, 2015, 669, 1527, 421, 591, 147, 281, 501, 577, 195, 215, 699,
      1489, 525, 1081, 917, 1951, 2013, 73, 1253, 1551, 173, 857, 309, 1407, 899, 663, 1915, 1519,
      1203, 391, 1323, 1887, 739, 1673, 2011, 1585, 493, 1433, 117, 705, 1603, 1111, 965, 431, 1165,
      1863, 533, 1823, 605, 823, 1179, 625, 813, 2009, 75, 1279, 1789, 1559, 251, 657, 563, 761,
      1707, 1759, 1949, 777, 347, 335, 1133, 1511, 267, 833, 1085, 2007, 1467, 1745, 1805, 711, 149,
      1695, 803, 1719, 485, 1295, 1453, 935, 459, 1151, 381, 1641, 1413, 1263, 77, 1913, 2005, 1631,
      541, 119, 1317, 1841, 1773, 359, 651, 961, 323, 1193, 197, 175, 1651, 441, 235, 1567, 1885,
      1481, 1947, 881, 2003, 217, 843, 1023, 1027, 745, 1019, 913, 717, 1031, 1621, 1503, 867, 1015,
      1115, 79, 1683, 793, 1035, 1089, 1731, 297, 1861, 2001, 1011, 1593, 619, 1439, 477, 585, 283,
      1039, 1363, 1369, 1227, 895, 1661, 151, 645, 1007, 1357, 121, 1237, 1375, 1821, 1911, 549,
      1999, 1043, 1945, 1419, 1217, 957, 599, 571, 81, 371, 1351, 1003, 1311, 931, 311, 1381, 1137,
      723, 1575, 1611, 767, 253, 1047, 1787, 1169, 1997, 1273, 853, 1247, 413, 1289, 1883, 177, 403,
      999, 1803, 1345, 451, 1495, 1093, 1839, 269, 199, 1387, 1183, 1757, 1207, 1051, 783, 83, 423,
      1995, 639, 1155, 1943, 123, 751, 1459, 1671, 469, 1119, 995, 393, 219, 1743, 237, 153, 1909,
      1473, 1859, 1705, 1339, 337, 909, 953, 1771, 1055, 349, 1993, 613, 1393, 557, 729, 1717, 511,
      1533, 1257, 1541, 1425, 819, 519, 85, 991, 1693, 503, 1445, 433, 877, 1305, 1525, 1601, 829,
      809, 325, 1583, 1549, 1991, 1941, 927, 1059, 1097, 1819, 527, 1197, 1881, 1333, 383, 125, 361,
      891, 495, 179, 633, 299, 863, 285, 1399, 987, 1487, 1517, 1639, 1141, 1729, 579, 87, 1989,
      593, 1907, 839, 1557, 799, 1629, 201, 155, 1649, 1837, 1063, 949, 255, 1283, 535, 773, 1681,
      461, 1785, 683, 735, 1123, 1801, 677, 689, 1939, 487, 757, 1857, 1987, 983, 443, 1327, 1267,
      313, 1173, 671, 221, 695, 1509, 271, 1619, 89, 565, 127, 1405, 1431, 1659, 239, 1101, 1159,
      1067, 607, 1565, 905, 1755, 1231, 1299, 665, 373, 1985, 701, 1879, 1221, 849, 627, 1465, 789,
      543, 1187, 1591, 923, 1905, 979, 1241, 181};

  /**
   * 
   * @deprecated use {@link IExpr#isZero()}
   */
  @Deprecated
  public static boolean isZero(final IExpr e) {
    if (e instanceof INumber) {
      return e.isZero();
    }
    return false;
  }

  public static boolean isZero(final BigFraction fraction) {
    return fraction.equals(BigFraction.ZERO);
  }

  public static BigFraction inverse(final BigFraction fraction) {
    return new BigFraction(fraction.getDenominator(), fraction.getNumerator());
  }

  @Deprecated
  public static boolean isNegative(BigInteger a) {
    return (a.signum() < 0);
  }

  @Deprecated
  public static boolean isPositive(BigInteger a) {
    return (a.signum() > 0);
  }

  public static boolean isZero(BigInteger a) {
    return a.signum() == 0;
  }

  public static boolean isOne(BigInteger a) {
    return a.equals(BigInteger.ONE);
  }

  public static boolean isMinusOne(BigInteger a) {
    return a.equals(MINUS_ONE);
  }

  public static boolean isEven(BigInteger a) {
    return !a.testBit(0);
  }

  public static boolean isOdd(BigInteger a) {
    return a.testBit(0);
  }

  public static boolean hasIntValue(BigInteger value) {
    // This is simlar to what is checked in BigInteger.intValueExact()
    return value.bitLength() <= 31;
  }

  public static boolean hasLongValue(BigInteger value) {
    // This is similar to what is checked in BigInteger.longValueExact()
    return value.bitLength() <= 63;
  }

  /**
   * Converts this number to <code>int</code>; unlike {@link #intValue} this method raises
   * {@link ArithmeticException} if this integer cannot be represented by an <code>int</code> type.
   *
   * @return the numeric value represented by this number after conversion to type <code>int</code>.
   * @throws ArithmeticException if conversion to <code>int</code> is not possible.
   */
  public static int toInt(double d) throws ArithmeticException {
    // roundToInt() throws ArithmeticException if rounding not possible
    return DoubleMath.roundToInt(d, RoundingMode.UNNECESSARY);
  }

  /**
   * Converts this number to <code>long</code>; unlike {@link #longValue} this method raises
   * {@link ArithmeticException} if this integer cannot be represented by an <code>long</code> type.
   *
   * @return the numeric value represented by this number after conversion to type <code>long</code>
   *         .
   * @throws ArithmeticException if conversion to <code>long</code> is not possible.
   */
  public static long toLong(double d) throws ArithmeticException {
    // roundToLong() throws ArithmeticException if rounding not possible
    return DoubleMath.roundToLong(d, RoundingMode.UNNECESSARY);
  }

  @Deprecated
  public static boolean isNegative(BigFraction a) {
    return a.signum() < 0;
  }

  @Deprecated
  public static boolean isPositive(BigFraction a) {
    return a.signum() > 0;
  }

  /**
   * Floor, round towards negative infinity.
   *
   * <p>
   * Possible loss of precision.
   */
  public static BigInteger floor(BigFraction f) {
    // [rounding step, possible loss of precision step]
    return round(f, RoundingMode.FLOOR);
  }

  /**
   * Ceiling, round towards positive infinity.
   *
   * <p>
   * Possible loss of precision.
   */
  public static BigInteger ceiling(BigFraction f) {
    // [rounding step, possible loss of precision step]
    return round(f, RoundingMode.CEILING);
  }

  /**
   * Truncate, round towards zero.
   *
   * <p>
   * Possible loss of precision.
   */
  public static BigInteger trunc(BigFraction f) {
    // [rounding step, possible loss of precision step]
    return round(f, RoundingMode.DOWN);
  }

  /**
   * Integer part.
   *
   * <p>
   * Possible loss of precision.
   */
  public static BigInteger integerPart(BigFraction f) {
    // [rounding step, possible loss of precision step]
    return round(f, RoundingMode.DOWN);
  }

  /**
   * Fractional part.
   *
   * <p>
   * Possible loss of precision.
   */
  public static BigFraction fractionalPart(BigFraction f) {
    return f.subtract(new BigFraction(integerPart(f), BigInteger.ONE));
  }

  /**
   * Round.
   *
   * <p>
   * Round mode is one of { <CODE>UP, DOWN, CEILING, FLOOR, HALF_UP, HALF_DOWN, HALF_EVEN</CODE>
   * } of {@link RoundingMode}.
   *
   * <p>
   * If rounding isn't necessary, i.e. this BigRational is an integer, [as an optimization] this
   * BigRational is returned.
   *
   * <p>
   * Possible loss of precision.
   */
  // @PrecisionLoss
  public static BigInteger round(BigFraction f, RoundingMode roundMode) {
    // [rounding step, possible loss of precision step]
    return roundToBigInteger(f, roundMode);
  }

  /**
   * Round to BigInteger helper function. Internally used.
   *
   * <p>
   * Possible loss of precision.
   */
  // @PrecisionLoss
  private static BigInteger roundToBigInteger(BigFraction f, RoundingMode roundMode) {
    // note: remainder and its duplicate are calculated for all cases.

    BigInteger n = f.getNumerator();
    final BigInteger q = f.getDenominator();

    final int sgn = n.signum();

    // optimization
    if (sgn == 0) {
      // [typically not reached due to earlier test for integers]
      return BigInteger.ZERO;
    }

    // keep info on the sign
    final boolean pos = (sgn > 0);

    // operate on positive values
    if (!pos) {
      n = n.negate();
    }

    final BigInteger[] divrem = n.divideAndRemainder(q);
    BigInteger dv = divrem[0];
    final BigInteger r = divrem[1];

    // return if we don't need to round, independent of rounding mode
    if (r.signum() == 0) {
      // [typically not reached since remainder is not zero
      // with normalized that are not integerp]
      if (!pos) {
        dv = dv.negate();
      }

      return dv;
    }

    boolean up = false;
    final int comp = r.multiply(BigInteger.valueOf(2L)).compareTo(q);

    switch (roundMode) {

      // Rounding mode to round away from zero.
      case UP:
        up = true;
        break;

      // Rounding mode to round towards zero.
      case DOWN:
        up = false;
        break;

      // Rounding mode to round towards positive infinity.
      case CEILING:
        up = pos;
        break;

      // Rounding mode to round towards negative infinity.
      case FLOOR:
        up = !pos;
        break;

      // Rounding mode to round towards "nearest neighbor" unless both
      // neighbors are equidistant, in which case round up.
      case HALF_UP:
        up = (comp >= 0);
        break;

      // Rounding mode to round towards "nearest neighbor" unless both
      // neighbors are equidistant, in which case round down.
      case HALF_DOWN:
        up = (comp > 0);
        break;

      // case BigDecimal.ROUND_HALF_CEILING:
      // up = (comp != 0 ? comp > 0 : pos);
      // break;
      //
      // case BigDecimal.ROUND_HALF_FLOOR:
      // up = (comp != 0 ? comp > 0 : !pos);
      // break;

      // Rounding mode to round towards the "nearest neighbor" unless both
      // neighbors are equidistant, in which case, round towards the even
      // neighbor.
      case HALF_EVEN:
        up = (comp != 0 ? comp > 0 : dv.remainder(BigInteger.valueOf(2L)).signum() != 0);
        break;

      // case BigDecimal.ROUND_HALF_ODD:
      // up = (comp != 0 ? comp > 0 :
      // bigIntegerIsZero(dv.remainder(BIG_INTEGER_TWO)));
      // break;

      // Rounding mode to assert that the requested operation has an exact
      // result, hence no rounding is necessary. If this rounding mode is
      // specified on an operation that yields an inexact result, an
      // ArithmeticException is thrown.
      // case ROUND_UNNECESSARY:
      // if (!r.isZero()) {
      // throw new ArithmeticException("rounding necessary");
      // }
      // // [typically not reached due to earlier test for integerp]
      // up = false;
      // break;

      default:
        throw new IllegalArgumentException("unsupported rounding mode");
    }

    if (up) {
      dv = dv.add(BigInteger.ONE);
    }

    if (!pos) {
      dv = dv.negate();
    }

    // [rounding step, possible loss of precision step]
    return dv;
  }

  /**
   * Test if the value is a perfect square (i.e. its square root is another integer). See <a href=
   * "http://stackoverflow.com/questions/295579/fastest-way-to-determine-if-an-integers-square-root-is-an-integer">
   * Stackoverflow.com - Fastest way to determine if an integer's square root is an integer</a>
   *
   * @param bi
   * @return <code>true</code> if the number is a perfect square.
   */
  public static final boolean isPerfectSquare(BigInteger bi) {
    if (hasLongValue(bi)) {
      // Android doesn't know method longValueExact
      return isPerfectSquare(bi.longValue());
    }
    return false; // number out of range exception
  }

  /**
   * Test if the fraction value is a perfect square (i.e. its numerator's and denominator's square
   * root are integers). See <a href=
   * "http://stackoverflow.com/questions/295579/fastest-way-to-determine-if-an-integers-square-root-is-an-integer">
   * Stackoverflow.com - Fastest way to determine if an integer's square root is an integer</a>
   *
   * @param bf
   * @return <code>true</code> if the number is a perfect square.
   */
  public static final boolean isPerfectSquare(BigFraction bf) {
    BigInteger num = bf.getNumerator();
    BigInteger den = bf.getDenominator();
    if (hasLongValue(num) && hasLongValue(den)) {
      // Android doesn't know method longValueExact
      return isPerfectSquare(den.longValue()) && isPerfectSquare(num.longValue());
    }
    return false; // number out of range exception
  }

  /**
   * Test if the fraction value is a perfect square (i.e. its numerator's and denominator's square
   * root are integers). See <a href=
   * "http://stackoverflow.com/questions/295579/fastest-way-to-determine-if-an-integers-square-root-is-an-integer">
   * Stackoverflow.com - Fastest way to determine if an integer's square root is an integer</a>
   *
   * @param bf
   * @return <code>true</code> if the number is a perfect square.
   */
  public static final boolean isPerfectSquare(IRational bf) {
    BigInteger num = bf.toBigNumerator();
    BigInteger den = bf.toBigDenominator();
    if (hasLongValue(num) && hasLongValue(den)) {
      // Android doesn't know method longValueExact
      return isPerfectSquare(den.longValue()) && isPerfectSquare(num.longValue());
    }
    return false; // number out of range exception
  }

  /**
   * Test if a long value is a perfect square (i.e. its square root is another integer). See
   * <a href=
   * "http://stackoverflow.com/questions/295579/fastest-way-to-determine-if-an-integers-square-root-is-an-integer">
   * Stackoverflow.com - Fastest way to determine if an integer's square root is an integer</a>
   *
   * @param n
   * @return <code>true</code> if the number is a perfect square.
   */
  public static final boolean isPerfectSquare(long n) {
    // Quickfail
    if (n < 0 || ((n & 2) != 0) || ((n & 7) == 5) || ((n & 11) == 8))
      return false;
    if (n == 0)
      return true;

    // Check mod 255 = 3 * 5 * 17, for fun
    long y = n;
    y = (y & 0xffffffffL) + (y >> 32);
    y = (y & 0xffffL) + (y >> 16);
    y = (y & 0xffL) + ((y >> 8) & 0xffL) + (y >> 16);
    if (bad255[(int) y])
      return false;

    // Divide out powers of 4 using binary search
    if ((n & 0xffffffffL) == 0)
      n >>= 32;
    if ((n & 0xffffL) == 0)
      n >>= 16;
    if ((n & 0xffL) == 0)
      n >>= 8;
    if ((n & 0xfL) == 0)
      n >>= 4;
    if ((n & 0x3L) == 0)
      n >>= 2;

    if ((n & 0x7L) != 1)
      return false;

    // Compute sqrt using something like Hensel's lemma
    long r, t, z;
    r = start[(int) ((n >> 3) & 0x3ffL)];
    do {
      z = n - r * r;
      if (z == 0)
        return true;
      if (z < 0)
        return false;
      t = z & (-z);
      r += (z & t) >> 1;
      if (r > (t >> 1))
        r = t - r;
    } while (t <= (1L << 33));
    return false;
  }

  /**
   * Convert a <code>double</code> number into a reduced ratio of two BigIntegers that
   * mathematically represents exactly the same value.
   *
   * <p>
   * See: <a href="http://stackoverflow.com/questions/27259162">http://
   * stackoverflow.com/questions/27259162</a>
   *
   * @param value
   * @return
   */
  public static BigInteger[] convertToFraction(double value) {
    int exponent = Math.getExponent(value);
    if (exponent > Double.MAX_EXPONENT) {
      // The value is infinite or NaN.
      throw new IllegalArgumentException("Illegal parameter 'value': " + value);
    }
    long positiveSignificand;
    if (exponent < Double.MIN_EXPONENT) {
      // The value is subnormal.
      exponent++;
      positiveSignificand = Double.doubleToLongBits(value) & 0x000fffffffffffffL;
    } else {
      positiveSignificand =
          (Double.doubleToLongBits(value) & 0x000fffffffffffffL) | 0x0010000000000000L;
    }
    BigInteger significand =
        BigInteger.valueOf(value < 0 ? -positiveSignificand : positiveSignificand);
    exponent -= 52; // Adjust the exponent for an integral significand.
    BigInteger coefficient = BigInteger.ONE.shiftLeft(Math.abs(exponent));
    if (exponent >= 0) {
      return new BigInteger[] {significand.multiply(coefficient), BigInteger.ONE};
    } else {
      BigInteger gcd = significand.gcd(coefficient);
      return new BigInteger[] {significand.divide(gcd), coefficient.divide(gcd)};
    }
  }

  public static int checkPositive(String role, int x) {
    if (x <= 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be > 0");
    }
    return x;
  }

  public static long checkPositive(String role, long x) {
    if (x <= 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be > 0");
    }
    return x;
  }

  public static BigInteger checkPositive(String role, BigInteger x) {
    if (x.signum() <= 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be > 0");
    }
    return x;
  }

  public static int checkNonNegative(String role, int x) {
    if (x < 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be >= 0");
    }
    return x;
  }

  public static long checkNonNegative(String role, long x) {
    if (x < 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be >= 0");
    }
    return x;
  }

  public static BigInteger checkNonNegative(String role, BigInteger x) {
    if (x.signum() < 0) {
      throw new IllegalArgumentException(role + " (" + x + ") must be >= 0");
    }
    return x;
  }

  public static double checkNonNegative(String role, double x) {
    if (!(x >= 0)) { // not x < 0, to work with NaN.
      throw new IllegalArgumentException(role + " (" + x + ") must be >= 0");
    }
    return x;
  }


  public static int intValueExact(BigInteger bigInteger) {
    if (bigInteger.bitLength() <= 31) {
      return bigInteger.intValue();
    }
    throw new java.lang.ArithmeticException("BigInteger out of int range");
  }

  public static long longValueExact(BigInteger bigInteger) {
    if (bigInteger.bitLength() <= 63) {
      return bigInteger.longValue();
    }
    throw new ArithmeticException("BigInteger out of long range");
  }

  /**
   * This method calculate approximately size of {@link BigInteger} object that is based on the
   * formula: sizeof(mag) + sizeof(signum) + sizeof(bitCount) + sizeof(bitLength) +
   * sizeof(lowestSetBit) + sizeof(firstNonzeroIntNum) = mag.length * 4 + 20
   * <p>
   * Note: C is class size
   */
  public static int calculateApproximatelySizeOf(BigInteger number) {
    return number.bitLength() * 4 + 20 + 32/* Class size */;
  }

  public static long calculateApproximatelySizeOf(IInteger number) {
    return number.bitLength() * 4 + 20 + 32/* Class size */;
  }

  public static int calculateApproximatelyDigitCount(BigInteger number) {
    // log(10, 2^n) = n * log(10, 2)
    if (number == null) {
      return 0;
    }
    // double factor = Math.log(2) / Math.log(10); = 0.30102999566398114
    return (int) (/* factor */ 0.30102999566398114 * number.bitLength() + 1);
  }

  public static boolean isMachineDouble(double v) {
    return !Double.isNaN(v) && !Double.isInfinite(v) && Double.isFinite(v);
  }

  /**
   * A machine double as the binary number it is, rounded to <code>digits</code> digits behind the
   * decimal point, and to <code>digits</code> digits for a number below 1.
   *
   * <p>
   * <code>new Apfloat(double)</code> has 16 digits and what it holds behind them isn't the number:
   * <code>7.7*10^17</code> is <code>770000000000000016</code> with more digits. A routine which
   * adds digits to its arguments - the guard digits of an oscillating function of a large argument
   * - takes that for the argument, and with it another phase.
   *
   * @param value the machine double to convert
   * @param digits the number of digits, at least 1
   * @return the value with at least <code>digits</code> digits; zero has no precision
   */
  public static Apfloat apfloatOf(final double value, final long digits) {
    checkFinite(value);
    if (value == 0.0) {
      return Apfloat.ZERO;
    }
    BigDecimal exact = new BigDecimal(value);
    final long precision = digits + Math.max(0, exact.precision() - exact.scale());
    if (exact.precision() > precision) {
      exact = exact.round(new MathContext((int) precision, RoundingMode.HALF_EVEN));
    }
    return new Apfloat(exact).precision(precision);
  }

  /**
   * A double as an {@link Apfloat}, declining the ones it has no representation for.
   *
   * <p>
   * {@code new Apfloat(Double.POSITIVE_INFINITY)} answers a {@code NumberFormatException} saying
   * "Infinity is not a valid number", which escaped from whichever special function or arithmetic
   * operation was being evaluated - {@code HankelH2(2, Infinity)} and {@code BesselJ(2, Infinity)}
   * among them. Raised as a Symja exception instead, {@code EvalEngine.evalASTBuiltinFunction}
   * catches it and the expression comes back unevaluated with a message.
   *
   * @param value the argument to convert
   * @return the value as an {@link Apfloat}
   */
  public static Apfloat apfloatOf(final double value) {
    checkFinite(value);
    return new Apfloat(value);
  }

  private static void checkFinite(final double value) {
    if (!Double.isFinite(value)) {
      throw new SymjaMathException(
          "cannot convert " + value + " into an arbitrary precision number");
    }
  }
}
