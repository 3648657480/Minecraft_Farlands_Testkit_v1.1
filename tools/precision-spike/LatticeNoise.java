import java.math.BigInteger;

final class LatticeNoise {
    private static final BigInteger MASK = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE);
    private static final BigInteger GAMMA = new BigInteger("9e3779b97f4a7c15", 16);
    private static final BigInteger MIX_1 = new BigInteger("bf58476d1ce4e5b9", 16);
    private static final BigInteger MIX_2 = new BigInteger("94d049bb133111eb", 16);
    private static final BigInteger COARSE_SIZE = BigInteger.valueOf(32);
    private static final BigInteger FINE_SIZE = BigInteger.valueOf(16);

    double sample(BigInteger x, BigInteger y, BigInteger z, int seed) {
        return 6.0 * octave(x, y, z, seed, COARSE_SIZE)
                + octave(x, y, z, seed + 1, FINE_SIZE);
    }

    private static double octave(BigInteger x, BigInteger y, BigInteger z, int seed, BigInteger cellSize) {
        Axis ax = split(x, cellSize);
        Axis ay = split(y, cellSize);
        Axis az = split(z, cellSize);
        BigInteger x1 = ax.cell.add(BigInteger.ONE);
        BigInteger y1 = ay.cell.add(BigInteger.ONE);
        BigInteger z1 = az.cell.add(BigInteger.ONE);

        double z0y0 = lerp(value(ax.cell, ay.cell, az.cell, seed), value(x1, ay.cell, az.cell, seed), ax.weight);
        double z0y1 = lerp(value(ax.cell, y1, az.cell, seed), value(x1, y1, az.cell, seed), ax.weight);
        double z1y0 = lerp(value(ax.cell, ay.cell, z1, seed), value(x1, ay.cell, z1, seed), ax.weight);
        double z1y1 = lerp(value(ax.cell, y1, z1, seed), value(x1, y1, z1, seed), ax.weight);
        return lerp(lerp(z0y0, z0y1, ay.weight), lerp(z1y0, z1y1, ay.weight), az.weight);
    }

    private static Axis split(BigInteger coordinate, BigInteger cellSize) {
        BigInteger[] parts = coordinate.divideAndRemainder(cellSize);
        BigInteger cell = parts[0];
        BigInteger frac = parts[1];
        // Adjust truncating division so frac = coordinate - cell * cellSize is nonnegative.
        if (frac.signum() < 0) {
            cell = cell.subtract(BigInteger.ONE);
            frac = frac.add(cellSize);
        }
        double u = frac.doubleValue() / cellSize.doubleValue();
        return new Axis(cell, u * u * (3.0 - 2.0 * u));
    }

    static BigInteger hash(BigInteger x, BigInteger y, BigInteger z, int seed) {
        BigInteger state = mix(BigInteger.valueOf(seed).and(MASK));
        state = fold(state, x, GAMMA);
        state = fold(state, y, MIX_1);
        return fold(state, z, MIX_2);
    }

    private static BigInteger fold(BigInteger state, BigInteger coordinate, BigInteger axisTag) {
        // Mix the sign, every 64-bit word, and a final axis boundary.
        boolean negative = coordinate.signum() < 0;
        state = mix(negative ? state.xor(MASK) : state);
        BigInteger remaining = negative ? coordinate.not() : coordinate;
        while (remaining.signum() != 0) {
            state = mix(state.xor(remaining.and(MASK)));
            remaining = remaining.shiftRight(64);
        }
        return mix(state.xor(axisTag));
    }

    private static BigInteger mix(BigInteger bits) {
        bits = bits.add(GAMMA).and(MASK);
        bits = bits.xor(bits.shiftRight(30)).multiply(MIX_1).and(MASK);
        bits = bits.xor(bits.shiftRight(27)).multiply(MIX_2).and(MASK);
        return bits.xor(bits.shiftRight(31));
    }

    private static double value(BigInteger x, BigInteger y, BigInteger z, int seed) {
        return hash(x, y, z, seed).shiftRight(11).doubleValue() * 0x1.0p-52 - 1.0;
    }

    private static double lerp(double a, double b, double weight) {
        return a + (b - a) * weight;
    }

    private record Axis(BigInteger cell, double weight) {}
}
