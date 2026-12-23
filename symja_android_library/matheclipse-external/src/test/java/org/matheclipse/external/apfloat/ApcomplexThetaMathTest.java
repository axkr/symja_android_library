package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests of {@link ApcomplexThetaMath}. The expected values were calculated with mpmath.
 */
public class ApcomplexThetaMathTest
{
    private static final long PRECISION = 30;

    private static void assertClose(String message, Apcomplex expected, Apcomplex actual, long digits)
    {
        Apcomplex difference = expected.subtract(actual);
        if (difference.real().signum() == 0 && difference.imag().signum() == 0)
        {
            return;
        }
        long scale = Math.max(expected.scale(), actual.scale());
        assertTrue(difference.scale() <= scale - digits, message + ": expected " + expected + " but was " + actual);
    }

    private static Apfloat q(long p, long q)
    {
        return new Aprational(new Apint(p), new Apint(q)).precision(PRECISION);
    }

    @Test
    public void testEllipticTheta()
    {
        // the alternating series cancels for a nome next to 1
        assertClose("theta4(0, 9/10)", new Apfloat("0.0000000007373526938473068047969135475469319468124"),
                    ApcomplexThetaMath.ellipticTheta(4, Apcomplex.ZERO, q(9, 10)), PRECISION - 2);
        assertClose("theta3(1/3, 99/100)", new Apfloat("0.0002793561852476686905651185654569480429789"),
                    ApcomplexThetaMath.ellipticTheta(3, q(1, 3), q(99, 100)), PRECISION - 2);
        assertClose("theta1(1/2+i, 1/4+i/3)", new Apcomplex(new Apfloat("2.44923162174696548747422228797909146587"), new Apfloat("-1.070272652775854642179840042127857021676")),
                    ApcomplexThetaMath.ellipticTheta(1, new Apcomplex(q(1, 2), q(1, 1)), new Apcomplex(q(1, 4), q(1, 3))), PRECISION - 2);
        assertTrue(ApcomplexThetaMath.ellipticTheta(1, Apcomplex.ZERO, q(1, 3)).isZero());
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.ellipticTheta(3, q(1, 3), q(3, 2)));
        assertThrows(IllegalArgumentException.class, () -> ApcomplexThetaMath.ellipticTheta(5, q(1, 3), q(1, 2)));
    }

    @Test
    public void testJacobi()
    {
        Apcomplex[] functions = ApcomplexThetaMath.jacobi(q(2, 1), q(9, 10));
        assertClose("sn(2 | 9/10)", new Apfloat("0.9816158695184937992547326258910294172047"), functions[0], PRECISION - 2);
        // a parameter above 1
        functions = ApcomplexThetaMath.jacobi(q(2, 1), q(3, 1));
        assertClose("cn(2 | 3)", new Apfloat("0.9999976785143824864541558849729383510131"), functions[1], PRECISION - 2);
        functions = ApcomplexThetaMath.jacobi(new Apcomplex(q(1, 2), q(1, 1)), new Apcomplex(q(1, 4), q(1, 3)));
        assertClose("dn(1/2+i | 1/4+i/3)", new Apcomplex(new Apfloat("1.336887441894234154669824476727513789413"), new Apfloat("-0.1346510506036005092213235707540123745258")),
                    functions[2], PRECISION - 2);
    }

    @Test
    public void testInverseJacobi()
    {
        Apfloat third = q(1, 3);
        assertClose("arcsn(1/3, 9/10)", new Apfloat("0.34586687152379939419467492265030821786142063"),
                    ApcomplexThetaMath.inverseJacobi('s', 'n', third, q(9, 10)), PRECISION - 2);
        // the functions without the letter s are continued to negative values with the period
        assertClose("arccn(-1/2, 1/3)", new Apfloat("2.36206180970438163423301112904355276178525228"),
                    ApcomplexThetaMath.inverseJacobi('c', 'n', q(-1, 2), third), PRECISION - 2);
        assertClose("arcdn(97/100, 1/3)", new Apfloat("0.439139078841977456184593033345921310932560083"),
                    ApcomplexThetaMath.inverseJacobi('d', 'n', q(97, 100), third), PRECISION - 2);
        assertClose("arcdc(3, 1/3)", new Apfloat("1.39191281182950228476880955195848407119726125"),
                    ApcomplexThetaMath.inverseJacobi('d', 'c', q(3, 1), third), PRECISION - 2);
        assertClose("arcns(3, 1/3)", new Apfloat("0.342004073428432740316112773710196306423534432"),
                    ApcomplexThetaMath.inverseJacobi('n', 's', q(3, 1), third), PRECISION - 2);
        // the inverse of the function
        Apcomplex u = new Apcomplex(q(1, 2), q(1, 3)),
                  m = new Apcomplex(q(1, 4), q(1, 3));
        assertClose("sc(arcsc)", u, ApcomplexThetaMath.inverseJacobi('s', 'c', ratio(ApcomplexThetaMath.jacobi(u, m), 0, 1), m), PRECISION - 4);
        assertTrue(ApcomplexThetaMath.inverseJacobi('c', 'n', q(1, 1), third).isZero());
        assertThrows(IllegalArgumentException.class, () -> ApcomplexThetaMath.inverseJacobi('s', 's', third, third));
    }

    @Test
    public void testInverseJacobiOfReciprocalFunctions()
    {
        Apfloat third = q(1, 3);
        // the inverse of the function with the letters exchanged, at 1/x
        assertClose("arccs(2, 1/3)", new Apfloat("0.469119487327158746673308497325119188691481568"),
                    ApcomplexThetaMath.inverseJacobi('c', 's', q(2, 1), third), PRECISION - 2);
        assertClose("arcds(2, 1/3)", new Apfloat("0.507985306007726029062028998933105706379312031"),
                    ApcomplexThetaMath.inverseJacobi('d', 's', q(2, 1), third), PRECISION - 2);
        // odd, as the functions with the letter s are
        assertClose("arccs(-2, 1/3)", new Apfloat("-0.469119487327158746673308497325119188691481568"),
                    ApcomplexThetaMath.inverseJacobi('c', 's', q(-2, 1), third), PRECISION - 2);
        Apcomplex x = new Apcomplex(q(-6, 5), q(7, 10)),
                  m = new Apcomplex(q(3, 10), q(2, 5));
        for (String function : new String[] { "ns", "nc", "nd", "cs", "ds", "dc" })
        {
            Apcomplex u = ApcomplexThetaMath.inverseJacobi(function.charAt(0), function.charAt(1), x, m);
            assertClose(function + "(arc" + function + ")", x, ratio(ApcomplexThetaMath.jacobi(u, m), index(function.charAt(0)), index(function.charAt(1))), PRECISION - 4);
        }
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.inverseJacobi('n', 's', Apcomplex.ZERO, third));
    }

    // sn, cn, dn and 1
    private static Apcomplex ratio(Apcomplex[] functions, int numerator, int denominator)
    {
        Apcomplex one = new Apfloat(1, PRECISION + 10);
        return (numerator < 3 ? functions[numerator] : one).divide(denominator < 3 ? functions[denominator] : one);
    }

    private static int index(char letter)
    {
        return "scdn".indexOf(letter);
    }

    @Test
    public void testInverseJacobiInTheLeftHalfPlane()
    {
        Apfloat m = q(3, 10);
        // dn is negative on a line which is 2 i K' away from the real axis
        assertClose("arcdn(-9/10, 3/10)", new Apcomplex(new Apfloat("0.956625600683233198301078937888821090787534276"), new Apfloat("4.15072627058493828770688111176483161147531136")),
                    ApcomplexThetaMath.inverseJacobi('d', 'n', q(-9, 10), m), PRECISION - 2);
        Apcomplex[] arguments = { new Apcomplex(q(-6, 5), q(7, 10)), new Apcomplex(q(-6, 5), q(-7, 10)), new Apcomplex(q(-2, 5)), new Apcomplex(q(-5, 2)),
                                  new Apcomplex(Apfloat.ZERO, q(-2, 1)), new Apcomplex(Apfloat.ZERO, q(-1, 2)) };
        for (Apcomplex x : arguments)
        {
            for (String function : new String[] { "cn", "cd", "dn" })
            {
                Apcomplex u = ApcomplexThetaMath.inverseJacobi(function.charAt(0), function.charAt(1), x, m);
                assertClose(function + "(arc" + function + "(" + x + "))", x, ratio(ApcomplexThetaMath.jacobi(u, m), index(function.charAt(0)), index(function.charAt(1))), PRECISION - 4);
            }
        }
        // on the lower imaginary axis the mirror image of the value on the upper one
        Apcomplex upper = ApcomplexThetaMath.inverseJacobi('c', 'n', new Apcomplex(Apfloat.ZERO, q(2, 1)), m),
                  lower = ApcomplexThetaMath.inverseJacobi('c', 'n', new Apcomplex(Apfloat.ZERO, q(-2, 1)), m);
        assertClose("arccn(-2i)", upper.conj(), lower, PRECISION - 2);
    }

    @Test
    public void testInverseJacobiOnBranchCuts()
    {
        // above 1 the limit from above: for a parameter next to 0 the mirror image of the inverse sine and cosine
        Apfloat small = new Apfloat("1e-40", PRECISION),
                x = q(5, 2);
        assertClose("arcsn(5/2, 0)", new Apcomplex(new Apfloat("1.5707963267948966192313216916397514420985847"), new Apfloat("1.56679923697241107866405686258048349386208235")),
                    ApcomplexThetaMath.inverseJacobi('s', 'n', x, small), PRECISION - 4);
        assertClose("arcsn(-5/2, 0)", new Apcomplex(new Apfloat("-1.5707963267948966192313216916397514420985847"), new Apfloat("-1.56679923697241107866405686258048349386208235")),
                    ApcomplexThetaMath.inverseJacobi('s', 'n', x.negate(), small), PRECISION - 4);
        assertClose("arccn(5/2, 0)", new Apcomplex(Apfloat.ZERO, new Apfloat("-1.56679923697241107866405686258048349386208235")),
                    ApcomplexThetaMath.inverseJacobi('c', 'n', x, small), PRECISION - 4);
        // Mathematica: InverseJacobiSN[2.5, 0.3] = 0.8447480298725263 + 2.0753631352924686 I
        assertClose("arcsn(5/2, 3/10)", new Apcomplex(new Apfloat("0.8447480298725263"), new Apfloat("2.0753631352924686")),
                    ApcomplexThetaMath.inverseJacobi('s', 'n', x, q(3, 10)), 14);
    }

    @Test
    public void testJacobiAmplitude()
    {
        // 40 is beyond six quarter periods
        assertClose("am(40, 9/10)", new Apfloat("24.0967706752357467381611460164339393760210725"),
                    ApcomplexThetaMath.jacobiAmplitude(q(40, 1), q(9, 10)), PRECISION - 2);
        assertClose("am(-40, 9/10)", new Apfloat("-24.0967706752357467381611460164339393760210725"),
                    ApcomplexThetaMath.jacobiAmplitude(q(-40, 1), q(9, 10)), PRECISION - 2);
        // above m = 1 the principal angle in [0, 2 pi), plus 2 pi per real period of sn
        assertClose("am(1/3, 3/2)", new Apfloat("0.324346003500013737921157996296397048965435323"),
                    ApcomplexThetaMath.jacobiAmplitude(q(1, 3), q(3, 2)), PRECISION - 2);
        assertClose("am(-10, 3/2)", new Apfloat("-12.5062540445831109622384493052438949692350008"),
                    ApcomplexThetaMath.jacobiAmplitude(q(-10, 1), q(3, 2)), PRECISION - 2);
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.jacobiAmplitude(q(1, 3), q(1, 1)));
    }

    @Test
    @Tag("slow")
    public void testJacobiAmplitudeComplex()
    {
        // Re(m) > 1 keeps the branch of the real parameter: about 2 pi - 1
        assertClose("am(3 | 2+i)", new Apcomplex(new Apfloat("5.236918853419916611504085735"), new Apfloat("-0.44963100821940962832265041")),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(3, 1)), new Apcomplex(q(2, 1), q(1, 1))), PRECISION - 5);
        // the sine and the cosine of the amplitude are sn and cn
        // 1+5i and 2-7i lie beyond the imaginary periods of the real parameters, where sn and cn may both change sign
        Apcomplex[] arguments = { new Apcomplex(q(-15, 2)), new Apcomplex(q(4, 1)), new Apcomplex(q(2, 1), q(1, 2)), new Apcomplex(q(1, 1), q(5, 1)), new Apcomplex(q(2, 1), q(-7, 1)) };
        Apcomplex[] parameters = { new Apcomplex(q(16, 5), q(1, 5)), new Apcomplex(q(3, 10), q(-1, 5)), new Apcomplex(q(3, 2), q(-7, 10)), new Apcomplex(q(-3, 2)), new Apcomplex(q(1, 2)) };
        for (Apcomplex u : arguments)
        {
            for (Apcomplex m : parameters)
            {
                Apcomplex amplitude = ApcomplexThetaMath.jacobiAmplitude(u, m);
                Apcomplex[] functions = ApcomplexThetaMath.jacobi(u, m);
                assertClose("sin(am(" + u + " | " + m + "))", functions[0], org.apfloat.ApcomplexMath.sin(amplitude), PRECISION - 5);
                assertClose("cos(am(" + u + " | " + m + "))", functions[1], org.apfloat.ApcomplexMath.cos(amplitude), PRECISION - 5);
            }
        }
        // odd in u
        Apcomplex m = new Apcomplex(q(5, 1), q(4, 1));
        assertClose("am(-8 | 5+4i)", ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(8, 1)), m).negate(),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(-8, 1)), m), PRECISION - 5);
        // m < 0: the branch nearest to pi times the coordinate of u along 2K in the period lattice
        assertClose("am(2-7i | -3/2)", new Apcomplex(new Apfloat("9.894639076959373610077561"), new Apfloat("0.2914199781222508030452584")),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(2, 1), q(-7, 1)), new Apcomplex(q(-3, 2))), 20);
        // a parameter next to one with a real part of exactly one
        Apcomplex besideOne = new Apcomplex(new Apfloat(1, 30), new Apfloat("1e-60", 30));
        assertClose("am(3/2 | 1 + 1e-60 i)", new Apfloat("1.13172834525050909374296939069"),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(new Apfloat("1.5", 30)), besideOne), 25);
        // a parameter closer to one than the working digits allow
        Apcomplex tooClose = new Apcomplex(new Apfloat(1, 30), new Apfloat("1e-2000", 30));
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(new Apfloat("1.5", 30)), tooClose));
        // odd in u on the imaginary axis past iK', where pi and -pi are equally near
        Apcomplex upper = ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(Apfloat.ZERO, new Apfloat(4, PRECISION)), new Apcomplex(q(1, 2))),
                  lower = ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(Apfloat.ZERO, new Apfloat(-4, PRECISION)), new Apcomplex(q(1, 2)));
        assertClose("am(-4i | 1/2)", upper.negate(), lower, PRECISION - 5);
        // a parameter above one by less than the precision of the argument keeps its distance from one:
        // near u = 0 the Gudermannian, past half the real period of sn (about 236) near 2 pi
        Apcomplex nearOne = new Apcomplex(new Apfloat("1.00000000000000000000000000000000000000000000000001", 60), new Apfloat("1e-60", 60));
        assertClose("am(3/2 | 1 + 1e-50)", new Apfloat("1.13172834525050909374296939069564412383"),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(3, 2)), nearOne), PRECISION - 5);
        Apcomplex far = ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(150, 1)), nearOne);
        assertTrue(far.real().doubleValue() > 3 * Math.PI / 2 && far.real().doubleValue() < 2 * Math.PI, "am(150 | 1 + 1e-50) = " + far);
        // the amplitude at the quarter period keeps all of its digits
        Apfloat quarter = org.apfloat.ApcomplexMath.ellipticK(q(1, 2)).real();
        assertClose("am(K(1/2) | 1/2)", org.apfloat.ApfloatMath.pi(PRECISION).divide(new Apfloat(2)),
                    ApcomplexThetaMath.jacobiAmplitude(quarter, q(1, 2)), PRECISION - 2);
        assertClose("am(K(1/2) | 1/2 + 0 i)", org.apfloat.ApfloatMath.pi(PRECISION).divide(new Apfloat(2)),
                    ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(quarter, new Apfloat("1e-40", PRECISION)), new Apcomplex(q(1, 2), new Apfloat("1e-40", PRECISION))), PRECISION - 2);
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.jacobiAmplitude(new Apcomplex(q(1, 3)), new Apcomplex(q(1, 1))));
    }

    @Test
    public void testQPochhammer()
    {
        assertClose("(1/3; -7/10)", new Apfloat("0.726644937151787578197510179986395160117997604"),
                    ApcomplexThetaMath.qPochhammer(q(1, 3), q(-7, 10)), PRECISION - 2);
        assertClose("(5/2; 1/4+i/3)", new Apcomplex(new Apfloat("-0.175111929248196943555815195513378333534099071"), new Apfloat("2.01116459517160317036600272186261120244707307")),
                    ApcomplexThetaMath.qPochhammer(q(5, 2), new Apcomplex(q(1, 4), q(1, 3))), PRECISION - 2);
        // a factor 1 - a q^k which is zero
        assertTrue(ApcomplexThetaMath.qPochhammer(q(4, 1), q(1, 2)).isZero());
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.qPochhammer(q(1, 3), q(3, 2)));
    }

    @Test
    public void testModularFunctions()
    {
        Apcomplex tau = new Apcomplex(q(1, 3), q(1, 1));
        assertClose("lambda(1/3+i)", new Apcomplex(new Apfloat("0.414405480384997491318429003209241320614919794"), new Apfloat("0.399584938884196014642324960988448530010006652")),
                    ApcomplexThetaMath.modularLambda(tau), PRECISION - 2);
        assertClose("eta(1/3+i)", new Apcomplex(new Apfloat("0.767562142473995134656213562591362022071039979"), new Apfloat("0.0659058210877420180182611147164826658853319479")),
                    ApcomplexThetaMath.dedekindEta(tau), PRECISION - 2);
        assertClose("eta(i)", new Apfloat("0.768225422326056659002594179576180644517866914"),
                    ApcomplexThetaMath.dedekindEta(new Apcomplex(Apfloat.ZERO, q(1, 1))), PRECISION - 2);
        assertClose("q(1/3)", new Apfloat("0.0253199133662851868666269711106802025040489877"), ApcomplexThetaMath.ellipticNomeQ(q(1, 3)), PRECISION - 2);
        assertClose("q(-2)", new Apfloat("-0.0682378277453383330883815168277460604619053795"), ApcomplexThetaMath.ellipticNomeQ(q(-2, 1)), PRECISION - 2);
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.modularLambda(q(1, 3)));
        assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.dedekindEta(new Apcomplex(q(1, 3), q(-1, 1))));
    }

    private static Apfloat number(String value)
    {
        return new Apfloat(value, PRECISION);
    }

    @Test
    public void testThetaOfANomeNextToTheUnitCircle()
    {
        assertClose("theta3(1/2, 999/1000)", new Apfloat("1.69489072937010717173265036495283299291640599e-107"),
                    ApcomplexThetaMath.ellipticTheta(3, q(1, 2), q(999, 1000)), PRECISION - 2);
        Apcomplex z = new Apcomplex(q(7, 10), q(1, 5)),
                  nome = new Apcomplex(q(-7, 10), q(3, 5));
        assertClose("theta2 of a complex nome", new Apcomplex(new Apfloat("3.18807445625752464368762212782015121674918261"), new Apfloat("-1.91060000436511965220566940025973946141705851")),
                    ApcomplexThetaMath.ellipticTheta(2, z, nome), PRECISION - 2);
        assertClose("theta3 of a complex nome", new Apcomplex(new Apfloat("1.62747861367031659355221830217314067997787574"), new Apfloat("1.14530918372903534144068706735373749081387242")),
                    ApcomplexThetaMath.ellipticTheta(3, z, nome), PRECISION - 2);
    }

    @Test
    public void testThetaAndJacobiOfASmallArgument()
    {
        assertClose("theta1(10^-25, 3/10)", new Apfloat("1.08591059232313369450699264892795604559440153e-25"),
                    ApcomplexThetaMath.ellipticTheta(1, number("1e-25"), q(3, 10)), PRECISION - 2);
        assertClose("sn(10^-30 | 7/10)", number("1e-30"), ApcomplexThetaMath.jacobi(number("1e-30"), q(7, 10))[0], PRECISION - 2);
    }

    @Test
    public void testJacobiOfASmallParameter()
    {
        // 1 - m has not the digits of m
        Apcomplex[] functions = ApcomplexThetaMath.jacobi(q(1, 2), number("1e-60"));
        assertClose("sn(1/2 | 10^-60)", new Apfloat("0.479425538604203000273287935215571388081803368"), functions[0], PRECISION - 2);
        assertClose("cn(1/2 | 10^-60)", new Apfloat("0.877582561890372716116281582603829651991645197"), functions[1], PRECISION - 2);
        assertClose("dn(1/2 | 10^-60)", new Apfloat(1, PRECISION), functions[2], PRECISION - 2);
        assertClose("q(10^-60)", new Apfloat("6.25e-62", PRECISION), ApcomplexThetaMath.ellipticNomeQ(number("1e-60")), PRECISION - 2);
        assertClose("arcdn(-1/2, 10^-60)", new Apcomplex(new Apfloat("1.570796326794896619231321691639751442099"), new Apfloat("71.0131532952753159850718305019085422165")),
                    ApcomplexThetaMath.inverseJacobi('d', 'n', q(-1, 2), number("1e-60")), PRECISION - 2);
    }

    @Test
    public void testJacobiOfLargeArguments()
    {
        Apcomplex[] functions = ApcomplexThetaMath.jacobi(number("1e40"), q(3, 10));
        assertClose("sn(10^40 | 3/10)", new Apfloat("0.999998176406121091770896118953708584477135113"), functions[0], PRECISION - 2);
        assertClose("cn(10^40 | 3/10)", new Apfloat("0.00190976030755742303342636705087634156038075307"), functions[1], PRECISION - 2);
        assertClose("dn(10^40 | 3/10)", new Apfloat("0.836660680416696585032099761378004579560098839"), functions[2], PRECISION - 2);
        functions = ApcomplexThetaMath.jacobi(q(1, 1), number("-1e200"));
        assertClose("sn(1 | -10^200)", new Apfloat("-2.06311313499456918074752719144396846749013629e-35"), functions[0], PRECISION - 2);
        assertClose("dn(1 | -10^200)", new Apfloat("2.06311313499456918074752719144396846749013629e65"), functions[2], PRECISION - 2);
    }

    @Test
    public void testDedekindEtaNextToTheRealAxis()
    {
        assertClose("eta(1/2 + i/10^6)", new Apcomplex(new Apfloat("2.1796254153556059371806421933113217094164501e-28422"), new Apfloat("2.86953129736530595678893183197892012386614824e-28423")),
                    ApcomplexThetaMath.dedekindEta(new Apcomplex(q(1, 2), number("1e-6"))), PRECISION - 2);
    }

    @Test
    public void testNomeNextToTheUnitCircle()
    {
        // exp(i pi n / 7) rounded to the precision is on either side of the circle, where the functions do not exist
        for (long precision : new long[] { 16, 17, 30, 50 })
        {
            for (int n = 1; n < 7; n++)
            {
                Apfloat angle = ApfloatMath.pi(precision + 10).multiply(new Apfloat(n)).divide(new Apfloat(7));
                Apcomplex q = new Apcomplex(ApfloatMath.cos(angle).precision(precision), ApfloatMath.sin(angle).precision(precision));
                for (int k = 1; k <= 4; k++)
                {
                    int function = k;
                    assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.ellipticTheta(function, new Apfloat("0.4", precision), q));
                    assertThrows(ArithmeticException.class, () -> ApcomplexThetaMath.ellipticThetaPrime(function, new Apfloat("0.4", precision), q));
                }
            }
        }
        // theta3(0, q) is Sqrt(pi / -log(q)) up to exp(pi^2 / log(q))
        Apfloat q = new Apfloat("0.99999999999999", 30);
        Apfloat expected = ApfloatMath.sqrt(ApfloatMath.pi(40).divide(ApfloatMath.log(q.precision(60)).negate())).precision(28);
        assertClose("theta3(0, 1 - 10^-14)", expected, ApcomplexThetaMath.ellipticTheta(3, Apcomplex.ZERO, q), 26);
    }
}
